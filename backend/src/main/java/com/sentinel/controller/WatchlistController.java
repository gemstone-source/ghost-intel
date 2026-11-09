package com.sentinel.controller;

import com.sentinel.model.dto.WatchlistEntryDto;
import com.sentinel.service.WatchlistService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * REST API for the Watchlist — CRUD entries and batch-match articles/CVEs.
 * All endpoints sit under {@code /api/watchlist} and require API-key auth.
 */
@RestController
@RequestMapping("/api/watchlist")
public class WatchlistController {

    private static final Logger log = LoggerFactory.getLogger(WatchlistController.class);
    private static final int MAX_BATCH_IDS = 100;

    private final WatchlistService watchlistService;

    public WatchlistController(WatchlistService watchlistService) {
        this.watchlistService = watchlistService;
    }

    @GetMapping
    public ResponseEntity<List<WatchlistEntryDto>> listEntries() {
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(watchlistService.getAllEntries());
    }

    @PostMapping
    public ResponseEntity<WatchlistEntryDto> addEntry(@RequestBody Map<String, Object> body) {
        String keyword = (String) body.get("keyword");
        if (keyword == null || keyword.isBlank()) {
            throw new IllegalArgumentException("keyword is required");
        }
        @SuppressWarnings("unchecked")
        List<String> aliases = (List<String>) body.get("aliases");
        log.info("Adding watchlist entry: {}", keyword);
        return ResponseEntity.ok(watchlistService.addEntry(keyword, aliases));
    }

    @PutMapping("/{id}")
    public ResponseEntity<WatchlistEntryDto> updateEntry(
            @PathVariable String id, @RequestBody Map<String, Object> body) {
        String keyword = (String) body.get("keyword");
        @SuppressWarnings("unchecked")
        List<String> aliases = (List<String>) body.get("aliases");
        log.info("Updating watchlist entry: {}", id);
        return ResponseEntity.ok(watchlistService.updateEntry(id, keyword, aliases));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteEntry(@PathVariable String id) {
        log.info("Deleting watchlist entry: {}", id);
        watchlistService.deleteEntry(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/match-articles")
    public ResponseEntity<Map<String, String>> matchArticles(@RequestParam String ids) {
        if (ids == null || ids.isBlank()) {
            return ResponseEntity.ok(Map.of());
        }
        List<String> articleIds = Arrays.stream(ids.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .limit(MAX_BATCH_IDS)
            .collect(Collectors.toList());
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(watchlistService.matchArticles(articleIds));
    }

    @GetMapping("/match-cves")
    public ResponseEntity<Map<String, String>> matchCves(@RequestParam String ids) {
        if (ids == null || ids.isBlank()) {
            return ResponseEntity.ok(Map.of());
        }
        List<String> cveIds = Arrays.stream(ids.split(","))
            .map(String::trim)
            .map(String::toUpperCase)
            .filter(s -> !s.isEmpty())
            .limit(MAX_BATCH_IDS)
            .collect(Collectors.toList());
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(watchlistService.matchCves(cveIds));
    }
}