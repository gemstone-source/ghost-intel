package com.sentinel.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * Watchlist entry for the Watchlist page — keyword + aliases for
 * case-insensitive matching against article titles/descriptions.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record WatchlistEntryDto(
    String id,
    String keyword,
    List<String> aliases,
    Instant createdAt,
    Instant updatedAt
) {}