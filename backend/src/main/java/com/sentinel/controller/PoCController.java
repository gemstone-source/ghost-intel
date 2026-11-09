package com.sentinel.controller;

import com.sentinel.model.dto.PaginatedResponse;
import com.sentinel.model.dto.PoCDto;
import com.sentinel.service.PoCDiscoveryService;
import com.sentinel.repository.PoCRepository;
import com.sentinel.repository.ArticleCveRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * REST API for the PoC Feed — list PoC references (link-only), batch
 * summaries for CVE/article badges, and manual discovery trigger.
 * All endpoints sit under {@code /api/pocs} and require API-key auth.
 */
@RestController
@RequestMapping("/api/pocs")
public class PoCController {

    private static final Logger log = LoggerFactory.getLogger(PoCController.class);
    private static final int MAX_BATCH_IDS = 100;

    private final PoCDiscoveryService pocDiscoveryService;
    private final PoCRepository pocRepository;
    private final ArticleCveRepository articleCveRepository;

    public PoCController(PoCDiscoveryService pocDiscoveryService,
                         PoCRepository pocRepository,
                         ArticleCveRepository articleCveRepository) {
        this.pocDiscoveryService = pocDiscoveryService;
        this.pocRepository = pocRepository;
        this.articleCveRepository = articleCveRepository;
    }

    @GetMapping
    public ResponseEntity<PaginatedResponse<PoCDto>> listPocs(
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String cveId,
            @RequestParam(defaultValue = "false") boolean verifiedOnly,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "25") int size) {

        if (page < 1) throw new IllegalArgumentException("Page must be >= 1");
        if (size < 1 || size > 100) throw new IllegalArgumentException("Size must be 1-100");

        log.debug("Listing PoCs: source={}, cveId={}, verifiedOnly={}", source, cveId, verifiedOnly);

        List<PoCDto> all = getAllPocs(source, cveId, verifiedOnly);

        int total = all.size();
        int safePage = Math.max(page, 1);
        int safeSize = Math.max(Math.min(size, 100), 1);
        int from = Math.min((safePage - 1) * safeSize, total);
        int to = Math.min(from + safeSize, total);
        List<PoCDto> pageItems = total > 0 ? all.subList(from, to) : List.of();

        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(PaginatedResponse.of(pageItems, total, safePage, safeSize));
    }

    @GetMapping("/for-cves")
    public ResponseEntity<Map<String, PoCInfo>> getPocsForCves(
            @RequestParam String ids) {

        if (ids == null || ids.isBlank()) {
            return ResponseEntity.ok(Map.of());
        }
        List<String> cveIds = Arrays.stream(ids.split(","))
            .map(String::trim)
            .map(String::toUpperCase)
            .filter(s -> !s.isEmpty())
            .limit(MAX_BATCH_IDS)
            .toList();

        Map<String, PoCInfo> result = new HashMap<>();
        for (String cveId : cveIds) {
            long count = pocRepository.countByCveId(cveId);
            if (count > 0) {
                List<String> sources = pocRepository.findByCveIdOrderByFirstSeenDesc(cveId).stream()
                    .map(e -> e.getSource())
                    .distinct()
                    .toList();
                result.put(cveId, new PoCInfo(count, sources));
            }
        }
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(result);
    }

    @GetMapping("/for-articles")
    public ResponseEntity<Map<String, Integer>> getPocsForArticles(
            @RequestParam String ids) {

        if (ids == null || ids.isBlank()) {
            return ResponseEntity.ok(Map.of());
        }
        List<String> articleIds = Arrays.stream(ids.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .limit(MAX_BATCH_IDS)
            .toList();

        Map<String, Integer> result = new HashMap<>();
        for (String articleId : articleIds) {
            List<String> cveIds = articleCveRepository.findCveIdsByArticleId(articleId);
            if (cveIds.isEmpty()) continue;
            int totalPocs = 0;
            for (String cveId : cveIds) {
                totalPocs += (int) pocRepository.countByCveId(cveId);
            }
            if (totalPocs > 0) {
                result.put(articleId, totalPocs);
            }
        }
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(result);
    }

    @PostMapping("/discover")
    public ResponseEntity<Map<String, Object>> triggerDiscovery(
            @RequestParam(defaultValue = "20") int limit) {
        if (limit < 1 || limit > 200) throw new IllegalArgumentException("Limit must be 1-200");
        log.info("Manual PoC discovery triggered (limit={})", limit);
        int discovered = pocDiscoveryService.triggerDiscovery(limit);
        return ResponseEntity.ok(Map.of("status", "completed", "discovered", discovered));
    }

    // --- helpers ---

    private List<PoCDto> getAllPocs(String source, String cveId, boolean verifiedOnly) {
        List<com.sentinel.model.entity.PoCEntity> entities;

        if (cveId != null && !cveId.isBlank()) {
            entities = pocRepository.findByCveIdOrderByFirstSeenDesc(cveId.toUpperCase());
        } else if (source != null && !source.isBlank()) {
            entities = pocRepository.findBySourceOrderByFirstSeenDesc(source.toUpperCase());
        } else {
            entities = pocRepository.findAllOrderByFirstSeenDesc();
        }

        return entities.stream()
            .filter(e -> !verifiedOnly || e.isVerified())
            .map(this::toDto)
            .collect(Collectors.toList());
    }

    private PoCDto toDto(com.sentinel.model.entity.PoCEntity e) {
        return new PoCDto(
            e.getId(), e.getCveId(), e.getSource(),
            e.getUrl(), e.getTitle(), e.getStars(), e.getLanguage(),
            e.getFirstSeen(), e.isVerified()
        );
    }

    public record PoCInfo(long count, List<String> sources) {}
}