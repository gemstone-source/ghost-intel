package com.sentinel.service;

import com.sentinel.model.dto.DashboardMetrics;
import com.sentinel.model.dto.DashboardOverview;
import com.sentinel.model.dto.SecurityNewsArticle;
import com.sentinel.repository.PoCRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private static final Logger log = LoggerFactory.getLogger(DashboardService.class);

    private final SecurityNewsService newsService;
    private final PoCRepository pocRepository;

    public DashboardService(SecurityNewsService newsService, PoCRepository pocRepository) {
        this.newsService = newsService;
        this.pocRepository = pocRepository;
    }

    public DashboardOverview getOverview() {
        List<SecurityNewsArticle> allArticles = newsService.getAllArticles();
        if (allArticles == null) {
            log.warn("News service returned null article list, using empty list");
            allArticles = List.of();
        }

        int totalArticles = allArticles.size();
        int totalSources = newsService.getAvailableSources().size();

        Instant now = Instant.now();
        Instant startOfToday = now.atZone(ZoneId.systemDefault())
            .toLocalDate()
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant();
        Instant weekAgo = now.minus(7, ChronoUnit.DAYS);

        int articlesToday = (int) allArticles.stream()
            .filter(a -> a.publishedAt() != null && a.publishedAt().isAfter(startOfToday))
            .count();

        int articlesThisWeek = (int) allArticles.stream()
            .filter(a -> a.publishedAt() != null && a.publishedAt().isAfter(weekAgo))
            .count();

        DashboardMetrics metrics = new DashboardMetrics(totalArticles, totalSources, articlesToday, articlesThisWeek);

        List<SecurityNewsArticle> recentArticles = allArticles.stream()
            .sorted(Comparator.comparing(SecurityNewsArticle::publishedAt,
                Comparator.nullsLast(Comparator.reverseOrder())))
            .limit(10)
            .toList();

        Map<String, Integer> articlesBySource = allArticles.stream()
            .collect(Collectors.groupingBy(
                a -> a.source() != null ? a.source() : "Unknown",
                Collectors.summingInt(a -> 1)
            ));

        int pocsThisWeek = 0;
        try {
            pocsThisWeek = (int) pocRepository.countByFirstSeenAfter(weekAgo);
        } catch (Exception e) {
            log.debug("Failed to count PoCs this week: {}", e.getMessage());
        }

        log.debug("Dashboard overview: {} total articles, {} sources, {} today, {} this week, {} PoCs this week",
            totalArticles, totalSources, articlesToday, articlesThisWeek, pocsThisWeek);

        return new DashboardOverview(metrics, recentArticles, articlesBySource, pocsThisWeek);
    }
}