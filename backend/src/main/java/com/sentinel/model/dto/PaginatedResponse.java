package com.sentinel.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Generic paginated response wrapper that includes items and pagination metadata.
 *
 * @param items       the page of results
 * @param totalCount  total number of matching items across all pages
 * @param page        current page number (1-based)
 * @param size        requested page size
 * @param totalPages  total number of pages available
 * @param hasNext     true if a next page exists
 * @param hasPrevious true if a previous page exists
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PaginatedResponse<T>(
    List<T> items,
    int totalCount,
    int page,
    int size,
    int totalPages,
    boolean hasNext,
    boolean hasPrevious
) {

    /**
     * Convenience factory that computes pagination metadata from the raw values.
     *
     * @param items      the items for the current page
     * @param totalCount total matching items
     * @param page       current page (1-based)
     * @param size       page size (must be > 0)
     */
    public static <T> PaginatedResponse<T> of(List<T> items, int totalCount, int page, int size) {
        int safeSize = Math.max(size, 1);
        int totalPages = totalCount > 0 ? (int) Math.ceil((double) totalCount / safeSize) : 0;
        boolean hasNext = page < totalPages;
        boolean hasPrevious = page > 1;
        return new PaginatedResponse<>(items, totalCount, page, safeSize, totalPages, hasNext, hasPrevious);
    }
}