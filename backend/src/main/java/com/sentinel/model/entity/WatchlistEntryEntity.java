package com.sentinel.model.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;

/**
 * JPA entity for the {@code watchlist_entries} table — one row per watched
 * keyword or product (e.g. "OpenSSH", "GitLab"). Aliases are stored as a
 * comma-separated string for case-insensitive substring matching.
 *
 * <p>Additive table created by Hibernate {@code ddl-auto: update}.
 */
@Entity
@Table(name = "watchlist_entries", indexes = {
    @Index(name = "idx_watchlist_keyword", columnList = "keyword")
})
public class WatchlistEntryEntity {

    @Id
    @Column(length = 36, nullable = false)
    private String id;

    @Column(nullable = false, length = 200)
    private String keyword;

    @Column(length = 1000)
    private String aliases;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WatchlistEntryEntity() {}

    public WatchlistEntryEntity(String id, String keyword, String aliases,
                                Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.keyword = keyword;
        this.aliases = aliases;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String getId() { return id; }
    public String getKeyword() { return keyword; }
    public String getAliases() { return aliases; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setKeyword(String keyword) { this.keyword = keyword; }
    public void setAliases(String aliases) { this.aliases = aliases; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WatchlistEntryEntity that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}