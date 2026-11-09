package com.sentinel.model.dto;

import java.util.List;
import java.util.Map;

public record DashboardOverview(
    DashboardMetrics metrics,
    List<SecurityNewsArticle> recentArticles,
    Map<String, Integer> articlesBySource,
    int pocsThisWeek
) {}