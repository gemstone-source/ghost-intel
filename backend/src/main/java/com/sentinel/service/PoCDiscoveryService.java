package com.sentinel.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sentinel.config.PoCFeatureProperties;
import com.sentinel.model.entity.PoCEntity;
import com.sentinel.repository.*;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Discovers PoC references (link-only — never downloads or stores PoC code)
 * from five sources and persists them in the {@code pocs} table:
 *
 * <ol>
 *   <li><b>Exploit-DB</b> — exploits already ingested in {@code article_exploits},
 *       linked to CVEs via {@code article_cves}. Backfills stars + language
 *       from the existing exploit metadata.</li>
 *   <li><b>NVD references</b> — NVD API 2.0 reference tags containing "Exploit".</li>
 *   <li><b>GitHub</b> — repository search by CVE ID (metadata + URL only).</li>
 *   <li><b>Nuclei</b> — GitHub code search in the nuclei-templates repo.</li>
 *   <li><b>Metasploit</b> — GitHub code search in the metasploit-framework repo.</li>
 * </ol>
 *
 * <p>All discovery is behind {@code sentinel.features.poc.*} flags and wrapped
 * in try/catch so failures never crash the app or block article ingestion.
 * GitHub API rate limits (403/429) are handled by backing off and logging a
 * warning — discovery resumes on the next scheduled cycle.
 */
@Service
public class PoCDiscoveryService {

    private static final Logger log = LoggerFactory.getLogger(PoCDiscoveryService.class);

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final PoCRepository pocRepository;
    private final CveRepository cveRepository;
    private final ArticleCveRepository articleCveRepository;
    private final ArticleExploitRepository exploitRepository;
    private final PoCFeatureProperties props;

    private volatile Instant githubRateLimitedUntil = Instant.MIN;

    public PoCDiscoveryService(WebClient.Builder webClientBuilder,
                               ObjectMapper objectMapper,
                               PoCRepository pocRepository,
                               CveRepository cveRepository,
                               ArticleCveRepository articleCveRepository,
                               ArticleExploitRepository exploitRepository,
                               PoCFeatureProperties props) {
        this.webClient = webClientBuilder
            .codecs(c -> c.defaultCodecs().maxInMemorySize(4 * 1024 * 1024))
            .build();
        this.objectMapper = objectMapper;
        this.pocRepository = pocRepository;
        this.cveRepository = cveRepository;
        this.articleCveRepository = articleCveRepository;
        this.exploitRepository = exploitRepository;
        this.props = props;
    }

    private boolean isEnabled() {
        return props.isEnabled() && props.getDiscovery().isEnabled();
    }

    private boolean isGithubRateLimited() {
        return Instant.now().isBefore(githubRateLimitedUntil);
    }

    private void handleGithubRateLimit(Exception e) {
        if (e instanceof WebClientResponseException wce) {
            HttpStatusCode status = wce.getStatusCode();
            if (status.value() == 403 || status.value() == 429) {
                githubRateLimitedUntil = Instant.now().plus(Duration.ofMinutes(5));
                log.warn("GitHub API rate limited ({}). Backing off until {}.", status.value(), githubRateLimitedUntil);
            }
        }
    }

    /**
     * Initial backfill shortly after startup.
     */
    @PostConstruct
    public void init() {
        if (!isEnabled()) {
            log.info("PoC discovery is disabled — skipping backfill");
            return;
        }
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(15000);
                runDiscoveryBatch();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                log.warn("PoC backfill failed: {}", e.getMessage());
            }
        }, "poc-backfill");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Scheduled discovery — processes CVEs in batches.
     */
    @Scheduled(fixedDelayString = "${sentinel.features.poc.discovery.interval-ms:1800000}",
               initialDelayString = "${sentinel.features.poc.discovery.interval-ms:1800000}")
    public void scheduledDiscovery() {
        if (!isEnabled()) return;
        try {
            runDiscoveryBatch();
        } catch (Exception e) {
            log.warn("Scheduled PoC discovery failed: {}", e.getMessage());
        }
    }

    /**
     * Manually triggered batch discovery (via the API).
     */
    public int triggerDiscovery(int limit) {
        if (!isEnabled()) return 0;
        return runDiscoveryBatch(limit);
    }

    @Transactional
    protected int runDiscoveryBatch() {
        return runDiscoveryBatch(props.getDiscovery().getBatchSize());
    }

    @Transactional
    protected int runDiscoveryBatch(int limit) {
        List<String> allCveIds = cveRepository.findAll().stream()
            .map(c -> c.getId())
            .toList();
        if (allCveIds.isEmpty()) return 0;

        int processed = 0;
        int discovered = 0;
        Instant now = Instant.now();

        for (String cveId : allCveIds) {
            if (processed >= limit) break;
            try {
                discovered += discoverForCve(cveId, now);
            } catch (Exception e) {
                log.debug("PoC discovery failed for {}: {}", cveId, e.getMessage());
            }
            processed++;
        }

        if (discovered > 0) {
            log.info("PoC discovery: processed {} CVEs, found {} new PoCs", processed, discovered);
        }
        return discovered;
    }

    /**
     * Discover PoCs for a single CVE from all enabled sources.
     */
    @Transactional
    public int discoverForCve(String cveId, Instant now) {
        int found = 0;
        if (props.getExploitDb().isEnabled()) {
            found += discoverFromExploitDb(cveId, now);
        }
        if (props.getNvd().isEnabled()) {
            found += discoverFromNvd(cveId, now);
        }
        if (props.getGithub().isEnabled() && !isGithubRateLimited()) {
            found += discoverFromGitHub(cveId, now);
        }
        if (props.getNuclei().isEnabled() && !isGithubRateLimited()) {
            found += discoverFromNuclei(cveId, now);
        }
        if (props.getMetasploit().isEnabled() && !isGithubRateLimited()) {
            found += discoverFromMetasploit(cveId, now);
        }
        return found;
    }

    // --- Source 1: Exploit-DB (from article_exploits — backfill stars + language) ---

    private int discoverFromExploitDb(String cveId, Instant now) {
        try {
            List<String> articleIds = articleCveRepository.findArticleIdsByCveId(cveId);
            if (articleIds.isEmpty()) return 0;

            int found = 0;
            for (String articleId : articleIds) {
                var exploits = exploitRepository.findByArticleIdOrderByRatingDesc(articleId);
                for (var exploit : exploits) {
                    String url = exploit.getExploitUrl();
                    if (url == null || url.isBlank()) continue;
                    String id = deterministicId("EXPLOIT_DB", url);
                    if (pocRepository.existsById(id)) continue;

                    pocRepository.save(new PoCEntity(
                        id, cveId, "EXPLOIT_DB", url,
                        truncate(exploit.getExploitTitle(), 500),
                        exploit.getRating(),
                        exploit.getLanguage(),
                        now, false
                    ));
                    found++;
                }
            }
            return found;
        } catch (Exception e) {
            log.debug("Exploit-DB PoC discovery failed for {}: {}", cveId, e.getMessage());
            return 0;
        }
    }

    // --- Source 2: NVD references tagged "Exploit" ---

    private int discoverFromNvd(String cveId, Instant now) {
        try {
            String json = fetchNvd(cveId);
            if (json == null) return 0;

            JsonNode root = objectMapper.readTree(json);
            JsonNode vulns = root.path("vulnerabilities");
            if (!vulns.isArray() || vulns.isEmpty()) return 0;

            JsonNode refs = vulns.get(0).path("cve").path("references");
            if (!refs.isArray()) return 0;

            int found = 0;
            for (JsonNode ref : refs) {
                JsonNode tags = ref.path("tags");
                boolean isExploit = false;
                if (tags.isArray()) {
                    for (JsonNode tag : tags) {
                        if ("Exploit".equalsIgnoreCase(tag.asText())) {
                            isExploit = true;
                            break;
                        }
                    }
                }
                if (!isExploit) continue;

                String url = ref.path("url").asText("");
                if (url.isEmpty()) continue;

                String id = deterministicId("NVD", url);
                if (pocRepository.existsById(id)) continue;

                String source = url.contains("github.com") ? "NVD_GITHUB" : "NVD";
                pocRepository.save(new PoCEntity(
                    id, cveId, source, url,
                    truncate(ref.path("source").asText(""), 500),
                    0, null,
                    now, false
                ));
                found++;
            }
            return found;
        } catch (Exception e) {
            log.debug("NVD PoC discovery failed for {}: {}", cveId, e.getMessage());
            return 0;
        }
    }

    // --- Source 3: GitHub repo search by CVE ID ---

    private int discoverFromGitHub(String cveId, Instant now) {
        try {
            String query = cveId + " exploit OR poc";
            String json = webClient.get()
                .uri("https://api.github.com/search/repositories?q={q}&sort=stars&order=desc&per_page={n}",
                     query, props.getGithub().getMaxResults())
                .header("Accept", "application/vnd.github.v3+json")
                .header("User-Agent", "Sentinel-CTI/1.0")
                .headers(h -> {
                    String token = props.getGithub().getToken();
                    if (token != null && !token.isBlank()) {
                        h.set("Authorization", "Bearer " + token);
                    }
                })
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(10))
                .block();

            if (json == null || json.isBlank()) return 0;

            JsonNode root = objectMapper.readTree(json);
            JsonNode items = root.path("items");
            if (!items.isArray()) return 0;

            int found = 0;
            for (JsonNode item : items) {
                int stars = item.path("stargazers_count").asInt(0);
                if (stars < props.getGithub().getMinStars()) continue;

                String url = item.path("html_url").asText("");
                String name = item.path("full_name").asText("");
                if (url.isEmpty() || name.isEmpty()) continue;

                String id = deterministicId("GITHUB", url);
                if (pocRepository.existsById(id)) continue;

                String desc = item.path("description").asText("");
                String lang = item.path("language").asText(null);
                pocRepository.save(new PoCEntity(
                    id, cveId, "GITHUB", url,
                    truncate(name + (desc.isEmpty() ? "" : " — " + desc), 500),
                    stars, lang,
                    now, false
                ));
                found++;
            }
            return found;
        } catch (Exception e) {
            handleGithubRateLimit(e);
            log.debug("GitHub PoC discovery failed for {}: {}", cveId, e.getMessage());
            return 0;
        }
    }

    // --- Source 4: Nuclei templates repo (GitHub code search) ---

    private int discoverFromNuclei(String cveId, Instant now) {
        return discoverFromGitHubCodeSearch(cveId, "NUCLEI",
            props.getNuclei().getRepo(), now);
    }

    // --- Source 5: Metasploit modules (GitHub code search) ---

    private int discoverFromMetasploit(String cveId, Instant now) {
        return discoverFromGitHubCodeSearch(cveId, "METASPLOIT",
            props.getMetasploit().getRepo(), now);
    }

    /**
     * Shared GitHub code-search logic for Nuclei and Metasploit.
     * Requires a GitHub token (code search API needs auth). Fail-soft if no token.
     */
    private int discoverFromGitHubCodeSearch(String cveId, String sourceLabel,
                                             String repo, Instant now) {
        String token = props.getGithub().getToken();
        if (token == null || token.isBlank()) {
            log.debug("Skipping {} PoC discovery for {}: no GitHub token", sourceLabel, cveId);
            return 0;
        }
        try {
            String query = cveId + " repo:" + repo;
            String json = webClient.get()
                .uri("https://api.github.com/search/code?q={q}&per_page=5", query)
                .header("Accept", "application/vnd.github.v3+json")
                .header("Authorization", "Bearer " + token)
                .header("User-Agent", "Sentinel-CTI/1.0")
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(10))
                .block();

            if (json == null || json.isBlank()) return 0;

            JsonNode root = objectMapper.readTree(json);
            JsonNode items = root.path("items");
            if (!items.isArray()) return 0;

            int found = 0;
            for (JsonNode item : items) {
                String path = item.path("path").asText("");
                String htmlUrl = item.path("html_url").asText("");
                if (htmlUrl.isEmpty()) continue;

                String id = deterministicId(sourceLabel, htmlUrl);
                if (pocRepository.existsById(id)) continue;

                String lang = inferLanguageFromPath(path);
                pocRepository.save(new PoCEntity(
                    id, cveId, sourceLabel, htmlUrl,
                    truncate(repo + "/" + path, 500),
                    0, lang,
                    now, false
                ));
                found++;
            }
            return found;
        } catch (Exception e) {
            handleGithubRateLimit(e);
            log.debug("{} PoC discovery failed for {}: {}", sourceLabel, cveId, e.getMessage());
            return 0;
        }
    }

    // --- helpers ---

    private String fetchNvd(String cveId) {
        try {
            var req = webClient.get()
                .uri(props.getNvd().getBaseUrl() + "?cveId={id}", cveId)
                .header("Accept", "application/json")
                .header("User-Agent", "Sentinel-CTI/1.0");
            String apiKey = props.getNvd().getApiKey();
            if (apiKey != null && !apiKey.isBlank()) {
                req = req.header("apiKey", apiKey);
            }
            return req.retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(15))
                .block();
        } catch (Exception e) {
            log.debug("NVD fetch failed for PoC discovery {}: {}", cveId, e.getMessage());
            return null;
        }
    }

    static String inferLanguageFromPath(String path) {
        if (path == null || path.isEmpty()) return null;
        if (path.endsWith(".py")) return "Python";
        if (path.endsWith(".rb")) return "Ruby";
        if (path.endsWith(".go")) return "Go";
        if (path.endsWith(".rs")) return "Rust";
        if (path.endsWith(".c") || path.endsWith(".h")) return "C";
        if (path.endsWith(".cpp") || path.endsWith(".cc")) return "C++";
        if (path.endsWith(".java")) return "Java";
        if (path.endsWith(".js") || path.endsWith(".mjs")) return "JavaScript";
        if (path.endsWith(".ts")) return "TypeScript";
        if (path.endsWith(".sh") || path.endsWith(".bash")) return "Shell";
        if (path.endsWith(".yml") || path.endsWith(".yaml")) return "YAML";
        if (path.endsWith(".php")) return "PHP";
        return null;
    }

    static String deterministicId(String source, String url) {
        return UUID.nameUUIDFromBytes((source + ":" + url).getBytes()).toString();
    }

    static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() > max ? s.substring(0, max) : s;
    }
}