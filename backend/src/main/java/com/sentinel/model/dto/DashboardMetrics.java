package com.sentinel.model.dto;

public record DashboardMetrics(
    int totalArticles,
    int totalSources,
    int articlesToday,
    int articlesThisWeek
) {}