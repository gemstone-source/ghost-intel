package com.sentinel.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * CVE detail: the CVE data plus linked articles and PoC links (URLs only —
 * never PoC code itself, per the link-only PoC handling rule).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CveDetailDto(
    String id,
    Double cvssScore,
    String cvssSeverity,
    Double epssScore,
    Double epssPercentile,
    boolean kevFlag,
    Instant kevDateAdded,
    Instant kevDueDate,
    String description,
    Instant published,
    Instant lastEnriched,
    Instant firstSeen,
    List<LinkedArticleDto> linkedArticles,
    List<PocLinkDto> pocLinks
) {
    public record LinkedArticleDto(
        String id,
        String title,
        String link,
        String source,
        Instant publishedAt
    ) {}

    public record PocLinkDto(
        String id,
        String title,
        String url,
        String source,
        String type,
        Boolean verified,
        java.time.Instant firstSeen
    ) {}
}