package com.sentinel.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sentinel.config.CveFeatureProperties;
import com.sentinel.model.entity.CveEntity;
import com.sentinel.repository.CveRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Enriches CVE rows with CVSS score + severity from the NVD API 2.0.
 *
 * <p>On-demand single-CVE enrichment (when a detail is viewed) plus a gentle
 * scheduled batch for unenriched CVEs. Respects NVD rate limits with a
 * configurable delay between requests (6 s without an API key, override via
 * {@code sentinel.features.cve.nvd.request-delay-ms}). Results are cached in
 * the {@code cves} table ({@code last_enriched}) with a TTL so we don't
 * re-query freshly enriched CVEs.
 *
 * <p>Fail-soft: any NVD error is logged and swallowed — never crashes the app.
 */
@Service
public class NvdEnrichmentService {

    private static final Logger log = LoggerFactory.getLogger(NvdEnrichmentService.class);

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final CveRepository cveRepository;
    private final CveFeatureProperties props;

    public NvdEnrichmentService(WebClient.Builder webClientBuilder,
                                ObjectMapper objectMapper,
                                CveRepository cveRepository,
                                CveFeatureProperties props) {
        this.webClient = webClientBuilder
            .codecs(c -> c.defaultCodecs().maxInMemorySize(4 * 1024 * 1024))
            .build();
        this.objectMapper = objectMapper;
        this.cveRepository = cveRepository;
        this.props = props;
    }

    private boolean isEnabled() {
        return props.isEnabled() && props.getNvd().isEnabled();
    }

    /**
     * Enrich a single CVE on demand. Skips if already enriched within the TTL.
     */
    @Transactional
    public void enrichCve(String cveId) {
        if (!isEnabled()) return;
        try {
            CveEntity cve = cveRepository.findById(cveId).orElse(null);
            if (cve == null) return;
            if (isFresh(cve)) return;

            NvdResult result = fetchFromNvd(cveId);
            if (result == null) return;

            applyResult(cve, result);
            cveRepository.save(cve);
            log.debug("Enriched {} from NVD: score={}, severity={}", cveId, result.score(), result.severity());
        } catch (Exception e) {
            log.debug("NVD enrichment failed for {}: {}", cveId, e.getMessage());
        }
    }

    /**
     * Scheduled batch enrichment of stale/unenriched CVEs. Runs every 30 min,
     * processes a small batch with rate-limit delays.
     */
    @Scheduled(fixedDelay = 1800000, initialDelay = 120000)
    public void scheduledBatchEnrich() {
        if (!isEnabled()) return;
        try {
            batchEnrich(props.getNvd().getBatchSize());
        } catch (Exception e) {
            log.warn("Scheduled NVD batch enrichment failed: {}", e.getMessage());
        }
    }

    /**
     * Manually triggered batch enrichment (via the API).
     */
    public int batchEnrich(int limit) {
        if (!isEnabled()) return 0;
        int ttlHours = props.getNvd().getCacheTtlHours();
        Instant cutoff = Instant.now().minus(Duration.ofHours(ttlHours));
        List<CveEntity> stale = cveRepository.findStaleCves(cutoff, PageRequest.of(0, limit));
        if (stale.isEmpty()) return 0;

        long delayMs = props.getNvd().getRequestDelayMs();
        int enriched = 0;
        for (CveEntity cve : stale) {
            try {
                NvdResult result = fetchFromNvd(cve.getId());
                if (result != null) {
                    applyResult(cve, result);
                    cveRepository.save(cve);
                    enriched++;
                }
            } catch (Exception e) {
                log.debug("NVD batch enrich failed for {}: {}", cve.getId(), e.getMessage());
            }
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        if (enriched > 0) {
            log.info("NVD batch enriched {} CVEs (of {} attempted)", enriched, stale.size());
        }
        return enriched;
    }

    private boolean isFresh(CveEntity cve) {
        if (cve.getLastEnriched() == null) return false;
        int ttl = props.getNvd().getCacheTtlHours();
        return cve.getLastEnriched().isAfter(Instant.now().minus(Duration.ofHours(ttl)));
    }

    private NvdResult fetchFromNvd(String cveId) {
        try {
            String apiKey = props.getNvd().getApiKey();
            var req = webClient.get()
                .uri(props.getNvd().getBaseUrl() + "?cveId={id}", cveId)
                .header("Accept", "application/json")
                .header("User-Agent", "Sentinel-CTI/1.0");
            if (apiKey != null && !apiKey.isBlank()) {
                req = req.header("apiKey", apiKey);
            }
            String json = req.retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(15))
                .block();
            if (json == null || json.isBlank()) return null;
            return parseNvdResponse(json);
        } catch (Exception e) {
            log.debug("NVD fetch failed for {}: {}", cveId, e.getMessage());
            return null;
        }
    }

    private NvdResult parseNvdResponse(String json) throws Exception {
        JsonNode root = objectMapper.readTree(json);
        JsonNode vulns = root.path("vulnerabilities");
        if (!vulns.isArray() || vulns.isEmpty()) return null;
        JsonNode cve = vulns.get(0).path("cve");

        Double score = null;
        String severity = null;

        JsonNode metrics = cve.path("metrics");
        for (String key : new String[]{"cvssMetricV31", "cvssMetricV30", "cvssMetricV2"}) {
            JsonNode arr = metrics.path(key);
            if (arr.isArray() && !arr.isEmpty()) {
                JsonNode cvssData = arr.get(0).path("cvssData");
                score = cvssData.path("baseScore").asDouble(0);
                if (score > 0) {
                    severity = cvssData.path("baseSeverity").asText(null);
                    if (severity == null) severity = arr.get(0).path("baseSeverity").asText(null);
                    break;
                }
            }
        }

        String description = null;
        JsonNode descs = cve.path("descriptions");
        if (descs.isArray()) {
            for (JsonNode d : descs) {
                if ("en".equals(d.path("lang").asText())) {
                    description = d.path("value").asText(null);
                    break;
                }
            }
        }

        String published = cve.path("published").asText(null);

        return new NvdResult(score, severity != null ? severity.toUpperCase() : null,
                             description, published);
    }

    private void applyResult(CveEntity cve, NvdResult result) {
        if (result.score() != null && result.score() > 0) {
            cve.setCvssScore(result.score());
            cve.setCvssSeverity(result.severity());
        }
        if (result.description() != null) {
            String desc = result.description();
            if (desc.length() > 3900) desc = desc.substring(0, 3900);
            cve.setDescription(desc);
        }
        if (result.published() != null && cve.getPublished() == null) {
            try {
                cve.setPublished(Instant.parse(result.published()));
            } catch (Exception ignored) {}
        }
        cve.setLastEnriched(Instant.now());
    }

    private record NvdResult(Double score, String severity, String description, String published) {}
}