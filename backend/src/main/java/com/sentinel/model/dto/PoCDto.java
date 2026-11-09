package com.sentinel.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/**
 * PoC row for the PoC Feed page and CVE detail PoC links.
 * Link-only: contains URL + metadata, never PoC code.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PoCDto(
    String id,
    String cveId,
    String source,
    String url,
    String title,
    Instant firstSeen,
    boolean verified
) {}