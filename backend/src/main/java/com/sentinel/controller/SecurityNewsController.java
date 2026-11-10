package com.sentinel.controller;

import com.sentinel.model.dto.ArticleContent;
import com.sentinel.model.dto.ExploitPoC;
import com.sentinel.model.dto.PaginatedResponse;
import com.sentinel.model.dto.SecurityNewsArticle;

import com.sentinel.service.ExploitDiscoveryService;
import com.sentinel.service.SecurityNewsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/news")
public class SecurityNewsController {

    private static final Logger log = LoggerFactory.getLogger(SecurityNewsController.class);

    /** Maximum allowed page size to prevent excessive queries. */
    private static final int MAX_PAGE_SIZE = 100;
    private static final int DEFAULT_PAGE_SIZE = 20;
    /** Maximum allowed length for query and source parameters. */
    private static final int MAX_QUERY_LENGTH = 200;
    /** Maximum allowed length for article ID. */
    private static final int MAX_ID_LENGTH = 200;

    private final SecurityNewsService newsService;
    private final ExploitDiscoveryService exploitService;

    public SecurityNewsController(SecurityNewsService newsService,
                                  ExploitDiscoveryService exploitService) {
        this.newsService = newsService;
        this.exploitService = exploitService;
    }

    @GetMapping
    public ResponseEntity<PaginatedResponse<SecurityNewsArticle>> getNews(
            @RequestParam(required = false) String source,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {

        if (source != null && source.length() > MAX_QUERY_LENGTH) {
            throw new IllegalArgumentException("Source filter must not exceed " + MAX_QUERY_LENGTH + " characters");
        }
        if (page < 1) {
            throw new IllegalArgumentException("Page number must be at least 1");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }

        log.debug("Getting news: source={}, page={}, size={}", source, page, size);
        PaginatedResponse<SecurityNewsArticle> result = newsService.getLatestNews(source, page, size);
        return ResponseEntity.ok()
            .header("X-Data-Source", "live")
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(result);
    }

    @GetMapping("/sources")
    public ResponseEntity<List<String>> getSources() {
        log.debug("Getting available sources");
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(newsService.getAvailableSources());
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getStatus() {
        log.debug("Getting news status");
        Instant lastRefresh = newsService.getLastRefreshAt();
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(Map.of(
                "totalArticles", newsService.getTotalArticles(),
                "lastRefreshAt", lastRefresh != null ? lastRefresh.toString() : "never",
                "sources", newsService.getAvailableSources()
            ));
    }

    @GetMapping("/search")
    public ResponseEntity<PaginatedResponse<SecurityNewsArticle>> searchNews(
            @RequestParam String q,
            @RequestParam(required = false) String source,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {

        if (q == null || q.isBlank()) {
            throw new IllegalArgumentException("Search query 'q' must not be blank");
        }
        if (q.length() > MAX_QUERY_LENGTH) {
            throw new IllegalArgumentException("Search query must not exceed " + MAX_QUERY_LENGTH + " characters");
        }
        if (source != null && source.length() > MAX_QUERY_LENGTH) {
            throw new IllegalArgumentException("Source filter must not exceed " + MAX_QUERY_LENGTH + " characters");
        }
        if (page < 1) {
            throw new IllegalArgumentException("Page number must be at least 1");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }

        log.debug("Searching news: q='{}', source={}, page={}, size={}", q, source, page, size);
        PaginatedResponse<SecurityNewsArticle> result = newsService.searchArticles(q, source, page, size);
        return ResponseEntity.ok()
            .header("X-Data-Source", "live")
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(result);
    }

    @GetMapping("/{id}")
    public ResponseEntity<SecurityNewsArticle> getArticle(@PathVariable String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Article ID must not be blank");
        }
        if (id.length() > MAX_ID_LENGTH) {
            throw new IllegalArgumentException("Article ID must not exceed " + MAX_ID_LENGTH + " characters");
        }

        return newsService.getArticleById(id)
            .map(article -> ResponseEntity.ok()
                .header("Cache-Control", "no-store, no-cache, must-revalidate")
                .body(article))
            .orElseThrow(() -> new IllegalArgumentException("Article not found: " + id));
    }

    @GetMapping("/{id}/content")
    public ResponseEntity<ArticleContent> getArticleContent(@PathVariable String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Article ID must not be blank");
        }
        if (id.length() > MAX_ID_LENGTH) {
            throw new IllegalArgumentException("Article ID must not exceed " + MAX_ID_LENGTH + " characters");
        }

        log.info("Fetching full content for article {}", id);
        ArticleContent content = newsService.fetchArticleContent(id);

        return ResponseEntity.ok()
            .header("X-Data-Source", "live")
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(content);
    }

    @PostMapping("/refresh")
    public ResponseEntity<Map<String, Object>> triggerRefresh() {
        log.info("Manual news feed refresh triggered");
        newsService.triggerManualRefresh();
        return ResponseEntity.ok(Map.of(
            "status", "completed",
            "totalArticles", newsService.getTotalArticles(),
            "lastRefreshAt", newsService.getLastRefreshAt() != null
                ? newsService.getLastRefreshAt().toString() : "never"
        ));
    }

    @GetMapping("/{id}/exploits")
    public ResponseEntity<List<ExploitPoC>> getExploits(@PathVariable String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Article ID must not be blank");
        }
        if (id.length() > MAX_ID_LENGTH) {
            throw new IllegalArgumentException("Article ID must not exceed " + MAX_ID_LENGTH + " characters");
        }

        log.debug("Fetching exploits for article {}", id);
        List<ExploitPoC> exploits = exploitService.getExploitsForArticle(id);
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(exploits);
    }
}