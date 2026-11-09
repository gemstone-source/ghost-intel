package com.sentinel.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/**
 * CVE row for the tracker table and detail view.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CveDto(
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
    int articleCount,
    boolean hasPoc,
    int pocCount
) {}