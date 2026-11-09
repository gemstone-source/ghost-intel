package com.sentinel.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/**
 * PoC row for CVE detail PoC links and dashboard widgets.
 * Link-only: contains URL + metadata, never PoC code.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PoCDto(
    String id,
    String cveId,
    String source,
    String url,
    String title,
    int stars,
    String language,
    Instant firstSeen,
    boolean verified
) {}