package com.sentinel.model.dto;

import java.time.Instant;

/**
 * Full article content extracted from the origin page, returned to the
 * in-app news reader so the user never leaves SENTINEL to read the story.
 *
 * @param id          article id (matches SecurityNewsArticle.id)
 * @param title       article title
 * @param link        origin URL (kept for an optional "read on origin" fallback)
 * @param source      source name
 * @param author      author (may be empty)
 * @param publishedAt publish instant
 * @param contentHtml sanitized article body HTML (safe to render)
 * @param contentText plain-text rendering of the body
 * @param excerpt     the RSS description blurb (fallback when full fetch fails)
 * @param fetchedAt   instant the origin page was fetched
 * @param ok          true when full content was extracted successfully
 * @param error       human-readable error when ok == false (empty otherwise)
 */
public record ArticleContent(
        String id,
        String title,
        String link,
        String source,
        String author,
        Instant publishedAt,
        String contentHtml,
        String contentText,
        String excerpt,
        Instant fetchedAt,
        boolean ok,
        String error
) {}