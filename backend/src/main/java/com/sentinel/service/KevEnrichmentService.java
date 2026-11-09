package com.sentinel.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Refreshes CISA Known Exploited Vulnerabilities (KEV) data.
 *
 * <p>Downloads the KEV JSON catalog daily, parses it, and updates
 * {@code kev_flag}, {@code kev_date_added}, {@code kev_due_date} for every
 * CVE we track. Fail-soft — KEV outages never crash the app.
 */
@Service
public class KevEnrichmentService {

    private static final Logger log = LoggerFactory.getLogger(KevEnrichmentService.class);

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final CveRepository cveRepository;
    private final CveFeatureProperties props;

    public KevEnrichmentService(WebClient.Builder webClientBuilder,
                                ObjectMapper objectMapper,
                                CveRepository cveRepository,
                                CveFeatureProperties props) {
        this.webClient = webClientBuilder
            .codecs(c -> c.defaultCodecs().maxInMemorySize(20 * 1024 * 1024))
            .build();
        this.objectMapper = objectMapper;
        this.cveRepository = cveRepository;
        this.props = props;
    }

    private boolean isEnabled() {
        return props.isEnabled() && props.getKev().isEnabled();
    }

    @Scheduled(cron = "${sentinel.features.cve.kev.refresh-cron:0 30 6 * * ?}")
    public void scheduledRefresh() {
        if (!isEnabled()) return;
        try {
            refreshKev();
        } catch (Exception e) {
            log.warn("Scheduled KEV refresh failed: {}", e.getMessage());
        }
    }

    /**
     * Manually triggered refresh (via the API). Returns the number of CVEs
     * flagged as KEV.
     */
    @Transactional
    public int refreshKev() {
        if (!isEnabled()) return 0;
        String json = downloadKevJson();
        if (json == null || json.isBlank()) return 0;

        Map<String, KevEntry> kevMap;
        try {
            kevMap = parseKevJson(json);
        } catch (Exception e) {
            log.warn("Failed to parse KEV JSON: {}", e.getMessage());
            return 0;
        }
        if (kevMap.isEmpty()) return 0;

        List<CveEntity> ourCves = cveRepository.findAll();
        int flagged = 0;
        for (CveEntity cve : ourCves) {
            KevEntry entry = kevMap.get(cve.getId());
            if (entry != null) {
                cve.setKevFlag(true);
                cve.setKevDateAdded(entry.dateAdded());
                cve.setKevDueDate(entry.dueDate());
                flagged++;
            } else {
                cve.setKevFlag(false);
                cve.setKevDateAdded(null);
                cve.setKevDueDate(null);
            }
            cveRepository.save(cve);
        }
        log.info("KEV refresh: {} of {} tracked CVEs are in KEV", flagged, ourCves.size());
        return flagged;
    }

    private String downloadKevJson() {
        try {
            return webClient.get()
                .uri(props.getKev().getUrl())
                .header("Accept", "application/json")
                .header("User-Agent", "Sentinel-CTI/1.0")
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(30))
                .block();
        } catch (Exception e) {
            log.warn("Failed to download KEV catalog: {}", e.getMessage());
            return null;
        }
    }

    private Map<String, KevEntry> parseKevJson(String json) throws Exception {
        Map<String, KevEntry> map = new HashMap<>();
        JsonNode root = objectMapper.readTree(json);
        JsonNode vulns = root.path("vulnerabilities");
        if (!vulns.isArray()) return map;
        for (JsonNode v : vulns) {
            String cveId = v.path("cveID").asText("").toUpperCase();
            if (cveId.isBlank()) continue;
            Instant dateAdded = parseDate(v.path("dateAdded").asText(null));
            Instant dueDate = parseDate(v.path("dueDate").asText(null));
            map.put(cveId, new KevEntry(dateAdded, dueDate));
        }
        return map;
    }

    private Instant parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return Instant.parse(s + "T00:00:00Z");
        } catch (Exception e) {
            try { return Instant.parse(s); } catch (Exception ignored) { return null; }
        }
    }

    private record KevEntry(Instant dateAdded, Instant dueDate) {}
}