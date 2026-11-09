package com.sentinel.model.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Join table linking news articles to the CVE IDs they mention.
 * Additive — created by {@code ddl-auto: update}, never touches existing tables.
 */
@Entity
@Table(name = "article_cves", indexes = {
    @Index(name = "idx_article_cves_cve", columnList = "cve_id"),
    @Index(name = "idx_article_cves_first_seen", columnList = "first_seen")
})
public class ArticleCveEntity {

    @EmbeddedId
    private ArticleCveId id;

    @Column(name = "first_seen", nullable = false)
    private Instant firstSeen;

    protected ArticleCveEntity() {}

    public ArticleCveEntity(ArticleCveId id, Instant firstSeen) {
        this.id = id;
        this.firstSeen = firstSeen;
    }

    public ArticleCveId getId() { return id; }
    public Instant getFirstSeen() { return firstSeen; }
}