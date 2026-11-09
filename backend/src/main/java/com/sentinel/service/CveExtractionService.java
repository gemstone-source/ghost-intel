package com.sentinel.service;

import com.sentinel.config.CveFeatureProperties;
import com.sentinel.model.dto.SecurityNewsArticle;
import com.sentinel.model.entity.ArticleCveEntity;
import com.sentinel.model.entity.ArticleCveId;
import com.sentinel.model.entity.CveEntity;
import com.sentinel.repository.ArticleCveRepository;
import com.sentinel.repository.CveRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts CVE IDs from article title + description (+ content when fetched)
 * and maintains the {@code article_cves} / {@code cves} tables.
 *
 * <p>Fully decoupled from {@link SecurityNewsService}: a scheduled job polls
 * the article cache for articles that have no CVE links yet and processes
 * them. This handles both new articles and the one-time backfill of existing
 * cached articles in a single idempotent mechanism — no modification to the
 * existing news service is required.
 *
 * <p>All work is behind the {@code sentinel.features.cve.extraction.enabled}
 * flag and wrapped in try/catch so failures never crash the app or block
 * article ingestion.
 */
@Service
public class CveExtractionService {

    private static final Logger log = LoggerFactory.getLogger(CveExtractionService.class);
    static final Pattern CVE_PATTERN = Pattern.compile("CVE-\\d{4}-\\d{4,}", Pattern.CASE_INSENSITIVE);

    private final SecurityNewsService newsService;
    private final CveRepository cveRepository;
    private final ArticleCveRepository articleCveRepository;
    private final CveFeatureProperties props;

    public CveExtractionService(SecurityNewsService newsService,
                                CveRepository cveRepository,
                                ArticleCveRepository articleCveRepository,
                                CveFeatureProperties props) {
        this.newsService = newsService;
        this.cveRepository = cveRepository;
        this.articleCveRepository = articleCveRepository;
        this.props = props;
    }

    /**
     * Extract normalized CVE IDs from arbitrary text.
     */
    public static Set<String> extractCveIds(String... texts) {
        Set<String> ids = new LinkedHashSet<>();
        for (String text : texts) {
            if (text == null || text.isBlank()) continue;
            Matcher m = CVE_PATTERN.matcher(text);
            while (m.find()) {
                ids.add(m.group().toUpperCase());
            }
        }
        return ids;
    }

    /**
     * Run an initial backfill shortly after startup so existing cached
     * articles get CVE links without waiting for the first scheduled tick.
     */
    @PostConstruct
    public void init() {
        if (!isFeatureEnabled()) {
            log.info("CVE extraction is disabled — skipping backfill");
            return;
        }
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(8000);
                runExtractionBatch();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                log.warn("CVE backfill failed: {}", e.getMessage());
            }
        }, "cve-backfill");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Scheduled extraction — processes articles that have no CVE links yet.
     * Fixed delay (default 5 min) keeps it gentle.
     */
    @Scheduled(fixedDelayString = "${sentinel.features.cve.extraction.interval-ms:300000}",
               initialDelayString = "${sentinel.features.cve.extraction.interval-ms:300000}")
    public void scheduledExtraction() {
        if (!isFeatureEnabled()) return;
        try {
            runExtractionBatch();
        } catch (Exception e) {
            log.warn("Scheduled CVE extraction failed: {}", e.getMessage());
        }
    }

    private boolean isFeatureEnabled() {
        return props.isEnabled() && props.getExtraction().isEnabled();
    }

    @Transactional
    protected void runExtractionBatch() {
        int batchSize = props.getExtraction().getBatchSize();
        List<SecurityNewsArticle> allArticles = newsService.getAllArticles();
        if (allArticles == null || allArticles.isEmpty()) return;

        int processed = 0;
        int linked = 0;
        Instant now = Instant.now();

        for (SecurityNewsArticle article : allArticles) {
            if (processed >= batchSize) break;
            if (articleCveRepository.existsByIdArticleId(article.id())) continue;

            Set<String> cveIds = extractCveIds(article.title(), article.description());
            if (cveIds.isEmpty()) {
                processed++;
                continue;
            }

            for (String cveId : cveIds) {
                if (!cveRepository.existsById(cveId)) {
                    CveEntity cve = new CveEntity(cveId);
                    cve.setPublished(article.publishedAt());
                    cveRepository.save(cve);
                }
                ArticleCveId linkId = new ArticleCveId(article.id(), cveId);
                if (!articleCveRepository.existsById(linkId)) {
                    articleCveRepository.save(new ArticleCveEntity(linkId, now));
                    linked++;
                }
            }
            processed++;
        }

        if (linked > 0) {
            log.info("CVE extraction: processed {} articles, linked {} CVEs", processed, linked);
        }
    }

    /**
     * Extract CVE IDs from fetched full-content text and link any new ones
     * to the article. Called after {@link SecurityNewsService#fetchArticleContent}
     * succeeds. Fail-soft — never throws.
     */
    @Transactional
    public void extractFromContent(String articleId, String contentText) {
        if (!isFeatureEnabled() || contentText == null || contentText.isBlank()) return;
        try {
            Set<String> cveIds = extractCveIds(contentText);
            if (cveIds.isEmpty()) return;

            Instant now = Instant.now();
            for (String cveId : cveIds) {
                ArticleCveId linkId = new ArticleCveId(articleId, cveId);
                if (articleCveRepository.existsById(linkId)) continue;

                if (!cveRepository.existsById(cveId)) {
                    cveRepository.save(new CveEntity(cveId));
                }
                articleCveRepository.save(new ArticleCveEntity(linkId, now));
            }
            log.debug("Extracted {} CVEs from content of article {}", cveIds.size(), articleId);
        } catch (Exception e) {
            log.debug("Content CVE extraction failed for {}: {}", articleId, e.getMessage());
        }
    }
}