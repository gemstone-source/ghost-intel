package com.sentinel.service;

import com.sentinel.config.WatchlistFeatureProperties;
import com.sentinel.model.dto.WatchlistEntryDto;
import com.sentinel.model.entity.WatchlistEntryEntity;
import com.sentinel.repository.*;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Manages watchlist entries (keywords/products to watch) and provides
 * case-insensitive matching against article titles/descriptions and CVE
 * descriptions. All work is behind {@code sentinel.features.watchlist.*} flags.
 *
 * <p>Matching is case-insensitive substring matching: an article is "relevant"
 * if its title or description contains any watchlist keyword or alias
 * (case-insensitive).
 */
@Service
public class WatchlistService {

    private static final Logger log = LoggerFactory.getLogger(WatchlistService.class);

    private final WatchlistEntryRepository watchlistRepository;
    private final NewsArticleRepository newsArticleRepository;
    private final CveRepository cveRepository;
    private final ArticleCveRepository articleCveRepository;
    private final WatchlistFeatureProperties props;

    private volatile List<WatchlistEntryEntity> entryCache = List.of();

    public WatchlistService(WatchlistEntryRepository watchlistRepository,
                            NewsArticleRepository newsArticleRepository,
                            CveRepository cveRepository,
                            ArticleCveRepository articleCveRepository,
                            WatchlistFeatureProperties props) {
        this.watchlistRepository = watchlistRepository;
        this.newsArticleRepository = newsArticleRepository;
        this.cveRepository = cveRepository;
        this.articleCveRepository = articleCveRepository;
        this.props = props;
    }

    @PostConstruct
    public void init() {
        if (!props.isEnabled()) {
            log.info("Watchlist is disabled");
            return;
        }
        seedDefaults();
        refreshCache();
    }

    private void seedDefaults() {
        try {
            if (watchlistRepository.count() == 0) {
                Instant now = Instant.now();
                for (String keyword : props.getDefaultEntries()) {
                    String id = UUID.nameUUIDFromBytes(("watchlist:" + keyword).getBytes()).toString();
                    if (!watchlistRepository.existsById(id)) {
                        watchlistRepository.save(new WatchlistEntryEntity(
                            id, keyword, null, now, now));
                    }
                }
                log.info("Seeded {} default watchlist entries", props.getDefaultEntries().length);
            }
        } catch (Exception e) {
            log.warn("Failed to seed default watchlist entries: {}", e.getMessage());
        }
    }

    private void refreshCache() {
        try {
            entryCache = watchlistRepository.findAllByOrderByCreatedAtAsc();
        } catch (Exception e) {
            log.warn("Failed to load watchlist cache: {}", e.getMessage());
            entryCache = List.of();
        }
    }

    public boolean isFeatureEnabled() {
        return props.isEnabled();
    }

    // --- CRUD ---

    @Transactional
    public WatchlistEntryDto addEntry(String keyword, List<String> aliases) {
        if (!props.isEnabled()) throw new IllegalStateException("Watchlist is disabled");
        Instant now = Instant.now();
        String id = UUID.nameUUIDFromBytes(("watchlist:" + keyword.toLowerCase()).getBytes()).toString();
        String aliasStr = aliasesToCsv(aliases);
        WatchlistEntryEntity entity = new WatchlistEntryEntity(id, keyword, aliasStr, now, now);
        watchlistRepository.save(entity);
        refreshCache();
        log.info("Added watchlist entry: {}", keyword);
        return toDto(entity);
    }

    @Transactional
    public WatchlistEntryDto updateEntry(String id, String keyword, List<String> aliases) {
        if (!props.isEnabled()) throw new IllegalStateException("Watchlist is disabled");
        WatchlistEntryEntity entity = watchlistRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Watchlist entry not found: " + id));
        if (keyword != null && !keyword.isBlank()) entity.setKeyword(keyword);
        entity.setAliases(aliasesToCsv(aliases));
        entity.setUpdatedAt(Instant.now());
        watchlistRepository.save(entity);
        refreshCache();
        log.info("Updated watchlist entry: {}", entity.getKeyword());
        return toDto(entity);
    }

    @Transactional
    public void deleteEntry(String id) {
        if (!props.isEnabled()) throw new IllegalStateException("Watchlist is disabled");
        watchlistRepository.deleteById(id);
        refreshCache();
        log.info("Deleted watchlist entry: {}", id);
    }

    public List<WatchlistEntryDto> getAllEntries() {
        if (!props.isEnabled()) return List.of();
        return entryCache.stream().map(this::toDto).toList();
    }

    // --- Matching ---

    /**
     * Check if the given text matches any watchlist entry (case-insensitive).
     * Returns the matching keyword, or null if no match.
     */
    public String matchText(String text) {
        if (!props.isEnabled() || text == null || text.isBlank()) return null;
        String lower = text.toLowerCase();
        for (WatchlistEntryEntity entry : entryCache) {
            if (entry.getKeyword() != null && lower.contains(entry.getKeyword().toLowerCase())) {
                return entry.getKeyword();
            }
            for (String alias : csvToList(entry.getAliases())) {
                if (!alias.isBlank() && lower.contains(alias.toLowerCase())) {
                    return entry.getKeyword();
                }
            }
        }
        return null;
    }

    /**
     * Batch check which articles match the watchlist.
     * Returns a map of articleId → matching keyword.
     */
    public Map<String, String> matchArticles(List<String> articleIds) {
        if (!props.isEnabled() || articleIds == null || articleIds.isEmpty()) return Map.of();
        Map<String, String> result = new HashMap<>();
        for (String articleId : articleIds) {
            try {
                var article = newsArticleRepository.findById(articleId);
                if (article.isEmpty()) continue;
                var a = article.get();
                String matched = matchText(a.getTitle());
                if (matched == null) matched = matchText(a.getDescription());
                if (matched != null) result.put(articleId, matched);
            } catch (Exception e) {
                log.debug("Failed to match article {}: {}", articleId, e.getMessage());
            }
        }
        return result;
    }

    /**
     * Batch check which CVEs match the watchlist (via description or linked article titles).
     * Returns a map of cveId → matching keyword.
     */
    public Map<String, String> matchCves(List<String> cveIds) {
        if (!props.isEnabled() || cveIds == null || cveIds.isEmpty()) return Map.of();
        Map<String, String> result = new HashMap<>();
        for (String cveId : cveIds) {
            try {
                var cve = cveRepository.findById(cveId);
                if (cve.isEmpty()) continue;
                String matched = matchText(cve.get().getDescription());
                if (matched == null) {
                    List<String> articleIds = articleCveRepository.findArticleIdsByCveId(cveId);
                    for (String articleId : articleIds) {
                        var article = newsArticleRepository.findById(articleId);
                        if (article.isEmpty()) continue;
                        matched = matchText(article.get().getTitle());
                        if (matched == null) matched = matchText(article.get().getDescription());
                        if (matched != null) break;
                    }
                }
                if (matched != null) result.put(cveId, matched);
            } catch (Exception e) {
                log.debug("Failed to match CVE {}: {}", cveId, e.getMessage());
            }
        }
        return result;
    }

    /**
     * Check if a CVE is relevant to the watchlist.
     */
    public boolean isCveRelevant(String cveId) {
        Map<String, String> matches = matchCves(List.of(cveId));
        return matches.containsKey(cveId);
    }

    // --- helpers ---

    private WatchlistEntryDto toDto(WatchlistEntryEntity e) {
        return new WatchlistEntryDto(
            e.getId(), e.getKeyword(), csvToList(e.getAliases()),
            e.getCreatedAt(), e.getUpdatedAt()
        );
    }

    static String aliasesToCsv(List<String> aliases) {
        if (aliases == null || aliases.isEmpty()) return null;
        return String.join(",", aliases);
    }

    static List<String> csvToList(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        return Arrays.stream(csv.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .collect(Collectors.toList());
    }
}