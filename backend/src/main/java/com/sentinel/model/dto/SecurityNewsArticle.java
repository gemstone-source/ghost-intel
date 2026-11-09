package com.sentinel.model.dto;

import java.time.Instant;
import java.util.List;

public record SecurityNewsArticle(
    String id,
    String title,
    String link,
    String description,
    String source,
    String author,
    Instant publishedAt,
    List<String> categories
) {}