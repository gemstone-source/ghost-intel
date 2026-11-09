package com.sentinel.model.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "news_articles", indexes = {
    @Index(name = "idx_news_source", columnList = "source"),
    @Index(name = "idx_news_published_at", columnList = "published_at"),
    @Index(name = "idx_news_fetched_at", columnList = "fetched_at")
})
public class NewsArticleEntity {

    @Id
    @Column(length = 36, nullable = false)
    private String id;

    @Column(nullable = false, length = 500)
    private String title;

    @Column(nullable = false, length = 2000)
    private String link;

    @Column(length = 4000)
    private String description;

    @Column(nullable = false, length = 100)
    private String source;

    @Column(length = 200)
    private String author;

    @Column(name = "published_at", nullable = false)
    private Instant publishedAt;

    @Column(name = "categories", length = 4000)
    private String categoriesCsv;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    protected NewsArticleEntity() {}

    public NewsArticleEntity(String id, String title, String link, String description,
                             String source, String author, Instant publishedAt,
                             String categoriesCsv, Instant fetchedAt) {
        this.id = id;
        this.title = title;
        this.link = link;
        this.description = description;
        this.source = source;
        this.author = author;
        this.publishedAt = publishedAt;
        this.categoriesCsv = categoriesCsv;
        this.fetchedAt = fetchedAt;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getLink() { return link; }
    public String getDescription() { return description; }
    public String getSource() { return source; }
    public String getAuthor() { return author; }
    public Instant getPublishedAt() { return publishedAt; }
    public String getCategoriesCsv() { return categoriesCsv; }
    public Instant getFetchedAt() { return fetchedAt; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof NewsArticleEntity that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}