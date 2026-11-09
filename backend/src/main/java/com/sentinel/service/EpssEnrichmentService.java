package com.sentinel.service;

import com.sentinel.config.CveFeatureProperties;
import com.sentinel.model.entity.CveEntity;
import com.sentinel.repository.CveRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Refreshes EPSS (Exploit Prediction Scoring System) scores from FIRST.org.
 *
 * <p>Downloads the bulk EPSS CSV ({@code /api/v1/all}) daily, parses it, and
 * updates {@code epss_score} + {@code epss_percentile} for every CVE we
 * track. Fail-soft — EPSS outages never crash the app.
 */
@Service
public class EpssEnrichmentService {

    private static final Logger log = LoggerFactory.getLogger(EpssEnrichmentService.class);

    private final WebClient webClient;
    private final CveRepository cveRepository;
    private final CveFeatureProperties props;

    public EpssEnrichmentService(WebClient.Builder webClientBuilder,
                                 CveRepository cveRepository,
                                 CveFeatureProperties props) {
        this.webClient = webClientBuilder
            .codecs(c -> c.defaultCodecs().maxInMemorySize(50 * 1024 * 1024))
            .build();
        this.cveRepository = cveRepository;
        this.props = props;
    }

    private boolean isEnabled() {
        return props.isEnabled() && props.getEpss().isEnabled();
    }

    @Scheduled(cron = "${sentinel.features.cve.epss.refresh-cron:0 0 6 * * ?}")
    public void scheduledRefresh() {
        if (!isEnabled()) return;
        try {
            refreshAll();
        } catch (Exception e) {
            log.warn("Scheduled EPSS refresh failed: {}", e.getMessage());
        }
    }

    /**
     * Manually triggered refresh (via the API). Returns the number of CVEs
     * updated.
     */
    @Transactional
    public int refreshAll() {
        if (!isEnabled()) return 0;
        String csv = downloadEpssAll();
        if (csv == null || csv.isBlank()) return 0;

        Map<String, double[]> epssMap = parseEpssCsv(csv);
        if (epssMap.isEmpty()) return 0;

        List<CveEntity> ourCves = cveRepository.findAll();
        int updated = 0;
        for (CveEntity cve : ourCves) {
            double[] scores = epssMap.get(cve.getId());
            if (scores == null) continue;
            cve.setEpssScore(scores[0]);
            cve.setEpssPercentile(scores[1]);
            cveRepository.save(cve);
            updated++;
        }
        log.info("EPSS refresh: updated {} of {} tracked CVEs", updated, ourCves.size());
        return updated;
    }

    /**
     * On-demand single-CVE EPSS lookup via the per-CVE endpoint.
     */
    @Transactional
    public void enrichSingle(String cveId) {
        if (!isEnabled()) return;
        try {
            String json = webClient.get()
                .uri(props.getEpss().getSingleUrl() + "?cve={id}", cveId)
                .header("Accept", "application/json")
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(10))
                .block();
            if (json == null) return;

            CveEntity cve = cveRepository.findById(cveId).orElse(null);
            if (cve == null) return;

            var root = new com.fasterxml.jackson.databind.ObjectMapper().readTree(json);
            var data = root.path("data");
            if (data.isArray() && !data.isEmpty()) {
                double prob = data.get(0).path("epss").asDouble(0);
                double pct = data.get(0).path("percentile").asDouble(0);
                cve.setEpssScore(prob);
                cve.setEpssPercentile(pct);
                cveRepository.save(cve);
            }
        } catch (Exception e) {
            log.debug("EPSS single lookup failed for {}: {}", cveId, e.getMessage());
        }
    }

    private String downloadEpssAll() {
        try {
            return webClient.get()
                .uri(props.getEpss().getAllUrl())
                .header("Accept", "text/csv")
                .header("User-Agent", "Sentinel-CTI/1.0")
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(60))
                .block();
        } catch (Exception e) {
            log.warn("Failed to download EPSS data: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Parse the EPSS CSV. Lines starting with {@code #} are comments; the
     * header line is {@code cve,probability,percentile}.
     */
    static Map<String, double[]> parseEpssCsv(String csv) {
        Map<String, double[]> map = new HashMap<>();
        String[] lines = csv.split("\n");
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] parts = line.split(",");
            if (parts.length < 3) continue;
            String cveId = parts[0].trim().toUpperCase();
            if (!cveId.startsWith("CVE-")) continue;
            try {
                double prob = Double.parseDouble(parts[1].trim());
                double pct = Double.parseDouble(parts[2].trim());
                map.put(cveId, new double[]{prob, pct});
            } catch (NumberFormatException ignored) {}
        }
        return map;
    }
}