package com.sentinel.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/**
 * Alert row for the Alerts history page.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AlertDto(
    String id,
    String type,
    String title,
    String message,
    String entityType,
    String entityId,
    Instant createdAt,
    boolean acknowledged,
    String channelsSent
) {}