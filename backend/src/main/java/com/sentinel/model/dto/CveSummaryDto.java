package com.sentinel.model.dto;

/**
 * Lightweight CVE summary used for article-card badges and batch lookups.
 */
public record CveSummaryDto(
    String cveId,
    String cvssSeverity,
    Double cvssScore,
    Double epssPercentile,
    boolean kevFlag,
    boolean hasPoc,
    int pocCount
) {}