package com.sentinel.controller;

import com.sentinel.model.dto.CveDetailDto;
import com.sentinel.model.dto.CveDto;
import com.sentinel.model.dto.CveSummaryDto;
import com.sentinel.model.dto.PaginatedResponse;
import com.sentinel.service.CveService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * REST API for the CVE Tracker — list, detail, batch summaries, and manual
 * enrichment triggers. All endpoints sit under {@code /api/cves} and require
 * the standard API-key auth.
 */
@RestController
@RequestMapping("/api/cves")
public class CveController {

    private static final Logger log = LoggerFactory.getLogger(CveController.class);
    private static final int MAX_BATCH_IDS = 100;

    private final CveService cveService;

    public CveController(CveService cveService) {
        this.cveService = cveService;
    }

    @GetMapping
    public ResponseEntity<PaginatedResponse<CveDto>> listCves(
            @RequestParam(required = false) String severity,
            @RequestParam(defaultValue = "false") boolean kevOnly,
            @RequestParam(defaultValue = "false") boolean hasPocOnly,
            @RequestParam(defaultValue = "cvss") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "25") int size) {

        if (page < 1) throw new IllegalArgumentException("Page must be >= 1");
        if (size < 1 || size > 100) throw new IllegalArgumentException("Size must be 1-100");

        log.debug("Listing CVEs: severity={}, kevOnly={}, hasPocOnly={}, sort={}", severity, kevOnly, hasPocOnly, sort);
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(cveService.listCves(severity, kevOnly, hasPocOnly, sort, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CveDetailDto> getCveDetail(@PathVariable String id) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("CVE ID must not be blank");

        String cveId = id.toUpperCase();
        log.debug("Fetching CVE detail for {}", cveId);

        cveService.enrichOnDemand(cveId);

        CveDetailDto detail = cveService.getCveDetail(cveId);
        if (detail == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(detail);
    }

    @GetMapping("/for-articles")
    public ResponseEntity<Map<String, List<CveSummaryDto>>> getCvesForArticles(
            @RequestParam String ids) {

        if (ids == null || ids.isBlank()) {
            return ResponseEntity.ok(Map.of());
        }
        List<String> articleIds = Arrays.stream(ids.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .limit(MAX_BATCH_IDS)
            .toList();

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(cveService.getCveSummariesForArticles(articleIds));
    }

    @PostMapping("/enrich")
    public ResponseEntity<Map<String, Object>> triggerEnrich(
            @RequestParam(defaultValue = "20") int limit) {
        if (limit < 1 || limit > 200) throw new IllegalArgumentException("Limit must be 1-200");
        log.info("Manual NVD enrichment triggered (limit={})", limit);
        int enriched = cveService.triggerNvdEnrich(limit);
        return ResponseEntity.ok(Map.of("status", "completed", "enriched", enriched));
    }

    @PostMapping("/refresh-epss")
    public ResponseEntity<Map<String, Object>> triggerEpssRefresh() {
        log.info("Manual EPSS refresh triggered");
        int updated = cveService.triggerEpssRefresh();
        return ResponseEntity.ok(Map.of("status", "completed", "updated", updated));
    }

    @PostMapping("/refresh-kev")
    public ResponseEntity<Map<String, Object>> triggerKevRefresh() {
        log.info("Manual KEV refresh triggered");
        int flagged = cveService.triggerKevRefresh();
        return ResponseEntity.ok(Map.of("status", "completed", "flagged", flagged));
    }
}