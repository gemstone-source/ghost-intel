package com.sentinel.service;

import com.sentinel.model.dto.ArticleContent;
import com.sentinel.model.dto.PaginatedResponse;
import com.sentinel.model.dto.SecurityNewsArticle;
import com.sentinel.model.entity.NewsArticleEntity;
import com.sentinel.repository.NewsArticleRepository;

import jakarta.annotation.PostConstruct;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.reactive.function.client.WebClient;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class SecurityNewsService {

    private static final Logger log = LoggerFactory.getLogger(SecurityNewsService.class);
    private static final int RETENTION_DAYS = 90;

    private final WebClient webClient;
    private final NewsArticleRepository articleRepository;
    private final TransactionTemplate transactionTemplate;
    private final DocumentBuilder documentBuilder;

    private final List<FeedSource> feedSources;
    private final CopyOnWriteArrayList<SecurityNewsArticle> articleCache = new CopyOnWriteArrayList<>();
    private volatile Instant lastRefreshAt;
    private final AtomicBoolean refreshing = new AtomicBoolean(false);

    public SecurityNewsService(WebClient.Builder webClientBuilder,
                                 NewsArticleRepository articleRepository,
                                 TransactionTemplate transactionTemplate) {
        this.articleRepository = articleRepository;
        this.transactionTemplate = transactionTemplate;
        this.webClient = webClientBuilder
            .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(10 * 1024 * 1024))
            .build();

        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setValidating(false);
            // XXE protections - disallow DOCTYPE declarations and external entities
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            this.documentBuilder = factory.newDocumentBuilder();
        } catch (Exception e) {
            throw new RuntimeException("Failed to create XML parser", e);
        }

        this.feedSources = List.of(
            new FeedSource("BleepingComputer", "https://www.bleepingcomputer.com/feed/"),
            new FeedSource("The Hacker News", "https://thehackernews.com/feeds/posts/default?max-results=500&start-index=1"),
            new FeedSource("Dark Reading", "https://www.darkreading.com/rss.xml"),
            new FeedSource("Krebs on Security", "https://krebsonsecurity.com/feed/"),
            new FeedSource("SecurityWeek", "https://www.securityweek.com/feed/"),
            new FeedSource("CISA Advisories", "https://www.cisa.gov/cybersecurity-advisories/all.xml"),
            new FeedSource("Exploit-DB", "https://www.exploit-db.com/rss.xml"),
            new FeedSource("CyberScoop", "https://www.cyberscoop.com/feed/"),
            new FeedSource("The Record", "https://therecord.media/feed"),
            new FeedSource("Schneier on Security", "https://www.schneier.com/feed/"),
            new FeedSource("Darknet", "https://www.darknet.org.uk/feed/"),
            new FeedSource("Graham Cluley", "https://grahamcluley.com/feed/"),
            new FeedSource("Snyk", "https://snyk.io/blog/feed/"),
            new FeedSource("Red Hat", "https://www.redhat.com/en/rss/blog")
        );
    }

    @PostConstruct
    public void loadFromDatabase() {
        try {
            List<NewsArticleEntity> entities = articleRepository.findAllByOrderByPublishedAtDesc();
            for (NewsArticleEntity e : entities) {
                List<String> cats = e.getCategoriesCsv() != null && !e.getCategoriesCsv().isBlank()
                    ? Arrays.asList(e.getCategoriesCsv().split(","))
                    : List.of();
                articleCache.add(new SecurityNewsArticle(
                    e.getId(), e.getTitle(), e.getLink(), e.getDescription(),
                    e.getSource(), e.getAuthor(), e.getPublishedAt(), cats
                ));
            }
            log.info("Loaded {} articles from database", articleCache.size());
        } catch (Exception e) {
            log.warn("Failed to load articles from database: {}", e.getMessage());
        }
    }

    @Scheduled(fixedDelay = 900000, initialDelay = 5000)
    public void refreshFeeds() {
        if (!refreshing.compareAndSet(false, true)) {
            log.debug("Feed refresh already in progress, skipping");
            return;
        }
        try {
            log.info("Refreshing security news feeds from {} sources", feedSources.size());

            List<SecurityNewsArticle> allNewArticles = new ArrayList<>();
            for (FeedSource source : feedSources) {
                try {
                    List<SecurityNewsArticle> articles = fetchAndParseFeed(source);
                    allNewArticles.addAll(articles);
                    log.info("Fetched {} articles from {}", articles.size(), source.name());
                } catch (Exception e) {
                    log.warn("Failed to fetch feed from {}: {}", source.name(), e.getMessage());
                }
            }

            if (!allNewArticles.isEmpty()) {
                Set<String> existingIds = articleCache.stream()
                    .map(SecurityNewsArticle::id)
                    .collect(Collectors.toSet());

                List<SecurityNewsArticle> newArticles = allNewArticles.stream()
                    .filter(a -> !existingIds.contains(a.id()))
                    .toList();

                articleCache.addAll(0, newArticles);

                saveToDatabase(newArticles);

                log.info("Added {} new articles (total cached: {})", newArticles.size(), articleCache.size());

            }

            purgeOldArticles();

            lastRefreshAt = Instant.now();
        } finally {
            refreshing.set(false);
        }
    }

    private void saveToDatabase(List<SecurityNewsArticle> articles) {
        try {
            Instant now = Instant.now();
            List<NewsArticleEntity> entities = articles.stream()
                .map(a -> {
                    String cats = a.categories() != null ? String.join(",", a.categories()) : "";
                    if (cats.length() > 3900) cats = cats.substring(0, 3900);
                    String desc = a.description();
                    if (desc != null && desc.length() > 3900) desc = desc.substring(0, 3900);
                    return new NewsArticleEntity(
                        a.id(),
                        a.title(),
                        a.link(),
                        desc,
                        a.source(),
                        a.author(),
                        a.publishedAt(),
                        cats,
                        now
                    );
                })
                .toList();
            articleRepository.saveAll(entities);
            articleRepository.flush();
        } catch (Exception e) {
            log.warn("Failed to save articles to database: {}", e.getMessage());
        }
    }


    private void purgeOldArticles() {
        try {
            Instant cutoff = Instant.now().minus(Duration.ofDays(RETENTION_DAYS));
            int deleted = transactionTemplate.execute(status -> articleRepository.deleteOlderThan(cutoff));
            if (deleted > 0) {
                log.info("Purged {} articles older than {} days", deleted, RETENTION_DAYS);
            }
            articleCache.removeIf(a -> a.publishedAt().isBefore(cutoff));
        } catch (Exception e) {
            log.warn("Failed to purge old articles: {}", e.getMessage());
        }
    }

    /**
     * Maximum allowed page size to prevent excessive memory usage.
     */
    private static final int MAX_PAGE_SIZE = 100;
    private static final int DEFAULT_PAGE_SIZE = 20;

    public PaginatedResponse<SecurityNewsArticle> getLatestNews(String source, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = clampPageSize(size);

        Stream<SecurityNewsArticle> stream = articleCache.stream();
        if (source != null && !source.isBlank()) {
            stream = stream.filter(a -> source.equalsIgnoreCase(a.source()));
        }

        List<SecurityNewsArticle> filtered = stream
            .sorted(Comparator.comparing(SecurityNewsArticle::publishedAt).reversed())
            .toList();

        int total = filtered.size();
        int from = Math.min((safePage - 1) * safeSize, total);
        int to = Math.min(from + safeSize, total);
        List<SecurityNewsArticle> pageItems = filtered.subList(from, to);

        return PaginatedResponse.of(pageItems, total, safePage, safeSize);
    }

    public PaginatedResponse<SecurityNewsArticle> searchArticles(String query, String source, int page, int size) {
        if (query == null || query.isBlank()) {
            return PaginatedResponse.of(List.of(), 0, 1, DEFAULT_PAGE_SIZE);
        }

        int safePage = Math.max(page, 1);
        int safeSize = clampPageSize(size);
        String q = query.toLowerCase().trim();

        Stream<SecurityNewsArticle> stream = articleCache.stream()
            .filter(a -> {
                if (a.title() != null && a.title().toLowerCase().contains(q)) return true;
                if (a.description() != null && a.description().toLowerCase().contains(q)) return true;
                if (a.source() != null && a.source().toLowerCase().contains(q)) return true;
                if (a.author() != null && a.author().toLowerCase().contains(q)) return true;
                if (a.categories() != null && a.categories().stream().anyMatch(c -> c.toLowerCase().contains(q))) return true;
                return false;
            });

        if (source != null && !source.isBlank()) {
            stream = stream.filter(a -> source.equalsIgnoreCase(a.source()));
        }

        List<SecurityNewsArticle> filtered = stream
            .sorted(Comparator.comparing(SecurityNewsArticle::publishedAt).reversed())
            .toList();

        int total = filtered.size();
        int from = Math.min((safePage - 1) * safeSize, total);
        int to = Math.min(from + safeSize, total);
        List<SecurityNewsArticle> pageItems = total > 0 ? filtered.subList(from, to) : List.of();

        return PaginatedResponse.of(pageItems, total, safePage, safeSize);
    }

    /**
     * Clamp the requested page size to a safe range [1, MAX_PAGE_SIZE].
     */
    private static int clampPageSize(int size) {
        if (size < 1) return DEFAULT_PAGE_SIZE;
        return Math.min(size, MAX_PAGE_SIZE);
    }

    public List<String> getAvailableSources() {
        return feedSources.stream().map(FeedSource::name).toList();
    }

    public Instant getLastRefreshAt() {
        return lastRefreshAt;
    }

    public int getTotalArticles() {
        return articleCache.size();
    }

    public void triggerManualRefresh() {
        refreshFeeds();
    }

    /**
     * Fetch the full article body from the origin page (server-side, bypassing
     * browser CORS), extract the main readable content with jsoup, sanitize it,
     * and return it for in-app rendering. Falls back to the RSS excerpt if the
     * origin fetch or extraction fails, so the reader never shows a dead end.
     */
    public ArticleContent fetchArticleContent(String articleId) {
        if (articleId == null || articleId.isBlank()) {
            throw new IllegalArgumentException("Article ID must not be blank");
        }

        SecurityNewsArticle article = articleCache.stream()
            .filter(a -> a.id().equals(articleId))
            .findFirst()
            .orElse(null);

        if (article == null) {
            log.debug("Article not found in cache: {}", articleId);
            throw new IllegalArgumentException("Article not found: " + articleId);
        }

        try {
            String html = fetchOriginHtml(article.link());

            if (html == null || html.isBlank()) {
                return fallbackContent(article, "Origin page returned empty content");
            }

            String contentHtml = extractAndSanitize(html, article.link());
            if (contentHtml.isBlank()) {
                return fallbackContent(article, "Could not extract article content from page");
            }

            String plainText = Jsoup.parse(contentHtml).text();
            if (plainText.length() < 80) {
                return fallbackContent(article, "Extracted content too short to be useful");
            }

            return new ArticleContent(
                article.id(), article.title(), article.link(), article.source(),
                article.author(), article.publishedAt(),
                contentHtml, plainText, article.description(),
                Instant.now(), true, ""
            );
        } catch (Exception e) {
            log.warn("Failed to fetch full content for {} ({}): {}", article.source(), article.link(), e.getMessage());
            return fallbackContent(article, "Failed to fetch origin page: " + e.getMessage());
        } catch (Throwable t) {
            log.error("Fatal error extracting article content for {} ({}) [{}]: {}",
                article.source(), article.link(), t.getClass().getSimpleName(), t.getMessage(), t);
            return fallbackContent(article, "Content extraction unavailable on the server");
        }
    }

    private static final String BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private String fetchOriginHtml(String url) {
        try {
            return webClient.get()
                .uri(url)
                .header("User-Agent", BROWSER_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")

                .header("Connection", "keep-alive")
                .header("Upgrade-Insecure-Requests", "1")
                .header("Sec-Fetch-Dest", "document")
                .header("Sec-Fetch-Mode", "navigate")
                .header("Sec-Fetch-Site", "none")
                .header("Sec-Fetch-User", "?1")
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(15))
                .block();
        } catch (Exception e) {
            log.debug("WebClient fetch failed for {}, trying jsoup.connect: {}", url, e.getMessage());
        }

        try {
            Document doc = Jsoup.connect(url)
                .userAgent(BROWSER_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Sec-Fetch-Dest", "document")
                .header("Sec-Fetch-Mode", "navigate")
                .header("Sec-Fetch-Site", "none")
                .header("Sec-Fetch-User", "?1")
                .header("Sec-Ch-Ua", "\"Google Chrome\";v=\"131\", \"Chromium\";v=\"131\", \"Not_A Brand\";v=\"24\"")
                .header("Sec-Ch-Ua-Mobile", "?0")
                .header("Sec-Ch-Ua-Platform", "\"Windows\"")
                .timeout(15000)
                .maxBodySize(10 * 1024 * 1024)
                .followRedirects(true)
                .get();
            return doc.html();
        } catch (Exception e) {
            log.debug("jsoup.connect fetch also failed for {}: {}", url, e.getMessage());
            throw new RuntimeException("Failed to fetch origin page: " + e.getMessage(), e);
        }
    }

    private ArticleContent fallbackContent(SecurityNewsArticle article, String error) {
        String excerpt = article.description() != null ? article.description() : "";
        String html = excerpt.isBlank() ? "" : "<p>" + escapeHtml(excerpt) + "</p>";
        return new ArticleContent(
            article.id(), article.title(), article.link(), article.source(),
            article.author(), article.publishedAt(),
            html, excerpt, excerpt, Instant.now(), false, error
        );
    }

    private String extractAndSanitize(String rawHtml, String baseUri) {
        Document doc = Jsoup.parse(rawHtml, baseUri);

        if (baseUri != null && baseUri.contains("exploit-db.com")) {
            String edbContent = extractExploitDbContent(doc, baseUri);
            if (!edbContent.isBlank()) return edbContent;
        }

        // Strip non-content noise everywhere first
        doc.select("script, style, noscript, iframe, form, nav, header, footer, aside, " +
                "svg, canvas, .ad, .ads, .advert, .advertisement, .social, .share, .sharing, " +
                ".related, .related-posts, .newsletter, .subscribe, .comments, .comment, " +
                ".sidebar, .paywall, .modal, .popup, .cookie, .consent").remove();

        // Try a sequence of likely main-content containers; pick the first with
        // substantial text.
        String[] selectors = {
            "article", "[role=main] article", "main article",
            ".article-content", ".article-body", ".article-text", ".article__body",
            ".article__content", ".entry-content", ".entry__content",
            ".post-content", ".post-body", ".post-text", ".post-entry",
            ".content-body", ".story-body", ".story-content", ".news-body",
            ".articlebody", ".articlebodytext", "#articlebody",
            ".read-content", ".read__content",
            ".exploit-info", ".exploit-detail", "#exploit-info",
            "article .content", "main .content", "[role=main] .content",
            "#article-body", "#content-body", "#story-body", "#post-entry",
            "main", "[role=main]", "#content", ".content"
        };

        Element best = null;
        int bestLen = 0;
        for (String sel : selectors) {
            Elements candidates = doc.select(sel);
            for (Element c : candidates) {
                int len = c.text().length();
                if (len > bestLen) {
                    bestLen = len;
                    best = c;
                }
            }
            if (best != null && bestLen > 600) break;
        }

        if (best == null || bestLen < 80) {
            best = doc.body();
        }
        if (best == null) return "";

        Safelist safelist = Safelist.relaxed()
            .addTags("figure", "figcaption", "pre", "code", "blockquote", "hr", "br",
                "h1", "h2", "h3", "h4", "h5", "h6", "table", "thead", "tbody", "tfoot",
                "tr", "td", "th", "caption", "dl", "dt", "dd", "img", "a", "p", "ul",
                "ol", "li", "strong", "em", "b", "i", "u", "span", "div", "mark")
            .addAttributes("a", "href", "title", "rel", "target")
            .addAttributes("img", "src", "alt", "width", "height", "loading")
            .addAttributes("div", "class")
            .addAttributes("span", "class")
            .addAttributes("table", "class")
            .addAttributes("td", "class", "colspan", "rowspan")
            .addAttributes("th", "class", "colspan", "rowspan")
            .addAttributes("tr", "class")
            .addAttributes("pre", "class")
            .addAttributes("code", "class")
            .addProtocols("a", "href", "http", "https", "mailto")
            .addProtocols("img", "src", "http", "https")
            .preserveRelativeLinks(false);

        String cleaned = Jsoup.clean(best.html(), baseUri, safelist);
        // Force safe link behavior on any surviving anchors
        cleaned = cleaned.replace("<a ", "<a rel=\"nofollow noopener noreferrer\" target=\"_blank\" ");
        return cleaned;
    }

    private String extractExploitDbContent(Document doc, String baseUri) {
        Elements titles = doc.select("h4.info-title");
        if (titles.isEmpty()) return "";

        StringBuilder table = new StringBuilder();
        table.append("<table class=\"exploit-metadata\"><tbody>");

        for (Element title : titles) {
            String label = title.text().trim().replace(":", "").trim();
            if (label.isEmpty()) continue;
            Element parent = title.parent();
            if (parent == null) continue;
            Element valueEl = parent.selectFirst("h6.stats-title");
            if (valueEl == null) continue;
            String valueText = valueEl.text().trim();
            if (valueText.isEmpty()) continue;
            table.append("<tr><td class=\"edb-label\"><strong>")
                .append(escapeHtml(label))
                .append("</strong></td><td class=\"edb-value\">")
                .append(escapeHtml(valueText))
                .append("</td></tr>");
        }

        Elements footers = doc.select("div.card-footer");
        for (Element footer : footers) {
            Element strong = footer.selectFirst("strong");
            if (strong == null) continue;
            String label = strong.text().trim().replace(":", "").trim();
            Element check = footer.selectFirst("i.mdi-check");
            if (label.equals("EDB Verified")) {
                String status = check != null ? "Verified" : "Not verified";
                table.append("<tr><td class=\"edb-label\"><strong>EDB Verified</strong></td><td class=\"edb-value\">")
                    .append(status).append("</td></tr>");
            } else if (label.equals("Vulnerable App")) {
                String appText = footer.text().replace("Vulnerable App:", "").trim();
                if (!appText.isEmpty()) {
                    table.append("<tr><td class=\"edb-label\"><strong>Vulnerable App</strong></td><td class=\"edb-value\">")
                        .append(escapeHtml(appText)).append("</td></tr>");
                }
            }
        }

        table.append("</tbody></table>");

        StringBuilder result = new StringBuilder();
        result.append(table);

        Element preCode = doc.selectFirst("pre code");
        if (preCode != null) {
            String codeClass = preCode.attr("class");
            result.append("<hr><pre><code");
            if (!codeClass.isEmpty()) result.append(" class=\"").append(escapeHtml(codeClass)).append("\"");
            result.append(">").append(preCode.html()).append("</code></pre>");
        }

        String html = result.toString();
        if (html.isBlank()) return "";

        Safelist safelist = Safelist.relaxed()
            .addTags("pre", "code", "table", "thead", "tbody", "tfoot", "tr", "td", "th",
                "hr", "br", "strong", "em", "b", "i", "a", "p", "span", "div")
            .addAttributes("a", "href", "title", "rel", "target")
            .addAttributes("table", "class")
            .addAttributes("td", "class")
            .addAttributes("th", "class")
            .addAttributes("tr", "class")
            .addAttributes("pre", "class")
            .addAttributes("code", "class")
            .addProtocols("a", "href", "http", "https")
            .preserveRelativeLinks(false);

        String cleaned = Jsoup.clean(html, baseUri, safelist);
        cleaned = cleaned.replace("<a ", "<a rel=\"nofollow noopener noreferrer\" target=\"_blank\" ");
        return cleaned;
    }

    private String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private List<SecurityNewsArticle> fetchAndParseFeed(FeedSource source) {
        String xml = null;
        try {
            xml = webClient.get()
                .uri(source.url())
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(15))
                .block();
        } catch (Exception e) {
            log.warn("WebClient failed for {}, trying jsoup fallback: {}", source.name(), e.getMessage());
        }

        if (xml == null || xml.isBlank() || xml.contains("Just a moment") || xml.contains("cf-browser-verification")) {
            try {
                xml = Jsoup.connect(source.url())
                    .userAgent("Sentinel-CTI/1.0 (+https://github.com/sentinel)")
                    .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, */*")
                    .timeout(15000)
                    .ignoreContentType(true)
                    .execute()
                    .body();
            } catch (Exception e2) {
                log.warn("jsoup fallback also failed for {}: {}", source.name(), e2.getMessage());
                return List.of();
            }
        }

        if (xml == null || xml.isBlank()) return List.of();

        xml = cleanXml(xml);
        return parseRssXml(xml, source);
    }

    private String cleanXml(String xml) {
        if (xml.startsWith("\uFEFF")) xml = xml.substring(1);
        xml = xml.trim();
        int xmlStart = xml.indexOf("<?xml");
        if (xmlStart > 0) xml = xml.substring(xmlStart);
        int rssEnd = xml.lastIndexOf("</rss>");
        int feedEnd = xml.lastIndexOf("</feed>");
        int rdfEnd = xml.lastIndexOf("</rdf:RDF>");
        if (rssEnd >= 0) {
            xml = xml.substring(0, rssEnd + 6);
        } else if (feedEnd >= 0) {
            xml = xml.substring(0, feedEnd + 7);
        } else if (rdfEnd >= 0) {
            xml = xml.substring(0, rdfEnd + 10);
        }
        return xml;
    }

    private List<SecurityNewsArticle> parseRssXml(String xml, FeedSource source) {
        try {
            var doc = documentBuilder.parse(new org.xml.sax.InputSource(new java.io.StringReader(xml)));
            var root = doc.getDocumentElement();
            String rootName = root.getTagName().toLowerCase();

            if (rootName.equals("rss")) {
                return parseRss2(root, source);
            } else if (rootName.equals("feed")) {
                return parseAtom(root, source);
            } else if (rootName.equals("rdf")) {
                return parseRdf(root, source);
            }
            return List.of();
        } catch (Exception e) {
            log.error("Failed to parse feed XML from {}: {}", source.name(), e.getMessage());
            return List.of();
        }
    }

    private List<SecurityNewsArticle> parseRss2(org.w3c.dom.Element root, FeedSource source) {
        List<SecurityNewsArticle> articles = new ArrayList<>();
        var items = root.getElementsByTagName("item");
        for (int i = 0; i < items.getLength(); i++) {
            var item = (org.w3c.dom.Element) items.item(i);
            String title = getChildText(item, "title");
            String link = getChildText(item, "link");
            String description = stripHtml(getChildText(item, "description"));
            String pubDate = getChildText(item, "pubDate");
            String author = getChildText(item, "author");
            if (author.isEmpty()) author = getChildText(item, "dc:creator");
            if (author.isEmpty()) author = getChildText(item, "creator");

            List<String> categories = new ArrayList<>();
            var cats = item.getElementsByTagName("category");
            for (int j = 0; j < cats.getLength(); j++) {
                String cat = cats.item(j).getTextContent().trim();
                if (!cat.isEmpty()) categories.add(cat);
            }

            if (!title.isEmpty() && !link.isEmpty()) {
                articles.add(createArticle(title, link, description, source.name(), author, pubDate, categories));
            }
        }
        return articles;
    }

    private List<SecurityNewsArticle> parseAtom(org.w3c.dom.Element root, FeedSource source) {
        List<SecurityNewsArticle> articles = new ArrayList<>();
        var entries = root.getElementsByTagName("entry");
        for (int i = 0; i < entries.getLength(); i++) {
            var entry = (org.w3c.dom.Element) entries.item(i);
            String title = getChildText(entry, "title");
            String link = "";
            var links = entry.getElementsByTagName("link");
            for (int j = 0; j < links.getLength(); j++) {
                var linkEl = (org.w3c.dom.Element) links.item(j);
                String rel = linkEl.getAttribute("rel");
                if (rel.isEmpty() || rel.equals("alternate")) {
                    link = linkEl.getAttribute("href");
                    break;
                }
            }
            String description = stripHtml(getChildText(entry, "summary"));
            if (description.isEmpty()) description = stripHtml(getChildText(entry, "content"));
            String pubDate = getChildText(entry, "published");
            if (pubDate.isEmpty()) pubDate = getChildText(entry, "updated");
            String author = "";
            var authors = entry.getElementsByTagName("author");
            if (authors.getLength() > 0) {
                author = getChildText((org.w3c.dom.Element) authors.item(0), "name");
            }

            List<String> categories = new ArrayList<>();
            var cats = entry.getElementsByTagName("category");
            for (int j = 0; j < cats.getLength(); j++) {
                var catEl = (org.w3c.dom.Element) cats.item(j);
                String term = catEl.getAttribute("term");
                if (!term.isEmpty()) categories.add(term);
            }

            if (!title.isEmpty() && !link.isEmpty()) {
                articles.add(createArticle(title, link, description, source.name(), author, pubDate, categories));
            }
        }
        return articles;
    }

    private List<SecurityNewsArticle> parseRdf(org.w3c.dom.Element root, FeedSource source) {
        List<SecurityNewsArticle> articles = new ArrayList<>();
        var items = root.getElementsByTagName("item");
        for (int i = 0; i < items.getLength(); i++) {
            var item = (org.w3c.dom.Element) items.item(i);
            String title = getChildText(item, "title");
            String link = getChildText(item, "link");
            String description = stripHtml(getChildText(item, "description"));
            String pubDate = getChildText(item, "dc:date");
            String author = getChildText(item, "dc:creator");

            List<String> categories = new ArrayList<>();
            var cats = item.getElementsByTagName("dc:subject");
            for (int j = 0; j < cats.getLength(); j++) {
                String cat = cats.item(j).getTextContent().trim();
                if (!cat.isEmpty()) categories.add(cat);
            }

            if (!title.isEmpty() && !link.isEmpty()) {
                articles.add(createArticle(title, link, description, source.name(), author, pubDate, categories));
            }
        }
        return articles;
    }

    private SecurityNewsArticle createArticle(String title, String link, String description,
                                               String source, String author, String pubDate,
                                               List<String> categories) {
        String id = UUID.nameUUIDFromBytes((source + ":" + link).getBytes()).toString();
        Instant publishedAt = parseDate(pubDate);
        return new SecurityNewsArticle(id, title, link, description, source, author, publishedAt, categories);
    }

    private Instant parseDate(String dateStr) {
        if (dateStr == null || dateStr.isEmpty()) {
            log.warn("Empty pubDate, defaulting to now");
            return Instant.now();
        }

        String trimmed = dateStr.trim();

        try {
            return Instant.parse(trimmed);
        } catch (Exception ignored) {}

        String[] patterns = {
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss XXX",
            "EEE, dd MMM yyyy HH:mm zzz",
            "EEE, dd MMM yyyy HH:mm Z",
            "EEE, dd MMM yy HH:mm:ss zzz",
            "EEE, dd MMM yy HH:mm:ss Z",
            "EEE, dd MMM yy HH:mm:ss XXX",
            "EEE, dd MMM yy HH:mm zzz",
            "EEE, dd MMM yy HH:mm Z",
            "dd MMM yyyy HH:mm:ss zzz",
            "dd MMM yyyy HH:mm:ss Z",
            "dd MMM yy HH:mm:ss zzz",
            "dd MMM yy HH:mm:ss Z",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSSZ",
            "yyyy-MM-dd'T'HH:mm:ss.nnnnnnnnnXXX",
            "yyyy-MM-dd'T'HH:mm:ss.nnnnnnnnn'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.nnnnnnnnnZ",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd"
        };

        for (String pattern : patterns) {
            try {
                return DateTimeFormatter.ofPattern(pattern)
                    .withLocale(Locale.ENGLISH)
                    .parse(trimmed, Instant::from);
            } catch (DateTimeParseException ignored) {}
        }

        try {
            return LocalDate.parse(trimmed, DateTimeFormatter.ofPattern("yyyy-MM-dd")
                .withLocale(Locale.ENGLISH))
                .atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (Exception ignored) {}

        log.warn("Failed to parse pubDate '{}', defaulting to now", trimmed);
        return Instant.now();
    }

    private String getChildText(org.w3c.dom.Element parent, String tagName) {
        var nodes = parent.getElementsByTagName(tagName);
        if (nodes.getLength() == 0) return "";
        return nodes.item(0).getTextContent().trim();
    }

    private String stripHtml(String html) {
        if (html == null || html.isEmpty()) return "";
        String text = html.replaceAll("<[^>]+>", " ");
        text = text.replaceAll("&amp;", "&").replaceAll("&lt;", "<").replaceAll("&gt;", ">")
            .replaceAll("&quot;", "\"").replaceAll("&#39;", "'").replaceAll("&nbsp;", " ");
        text = text.replaceAll("\\s+", " ").trim();
        if (text.length() > 500) text = text.substring(0, 500) + "...";
        return text;
    }

    public List<SecurityNewsArticle> getAllArticles() {
        return new ArrayList<>(articleCache);
    }

    public Optional<SecurityNewsArticle> getArticleById(String id) {
        return articleCache.stream()
            .filter(a -> a.id().equals(id))
            .findFirst();
    }

    private record FeedSource(String name, String url) {}
}