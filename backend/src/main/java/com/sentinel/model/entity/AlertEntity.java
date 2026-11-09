package com.sentinel.model.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;

/**
 * JPA entity for the {@code alerts} table — one row per fired alert.
 * The {@code fingerprint} field is used for deduplication: before creating
 * an alert, the service checks if one with the same fingerprint already exists.
 *
 * <p>Alert types:
 * <ul>
 *   <li>{@code WATCHLIST_MATCH} — a new article matched a watchlist keyword</li>
 *   <li>{@code KEV_ADDITION} — a CVE was newly added to CISA KEV</li>
 *   <li>{@code POC_WATCHLIST} — a new PoC was found for a watchlist-relevant CVE</li>
 * </ul>
 *
 * <p>Additive table created by Hibernate {@code ddl-auto: update}.
 */
@Entity
@Table(name = "alerts", indexes = {
    @Index(name = "idx_alerts_type", columnList = "type"),
    @Index(name = "idx_alerts_fingerprint", columnList = "fingerprint"),
    @Index(name = "idx_alerts_created_at", columnList = "created_at")
})
public class AlertEntity {

    @Id
    @Column(length = 36, nullable = false)
    private String id;

    @Column(nullable = false, length = 50)
    private String type;

    @Column(nullable = false, length = 500)
    private String fingerprint;

    @Column(nullable = false, length = 500)
    private String title;

    @Column(length = 4000)
    private String message;

    @Column(name = "entity_type", length = 50)
    private String entityType;

    @Column(name = "entity_id", length = 200)
    private String entityId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private boolean acknowledged = false;

    @Column(name = "channels_sent", length = 200)
    private String channelsSent;

    protected AlertEntity() {}

    public AlertEntity(String id, String type, String fingerprint, String title,
                       String message, String entityType, String entityId,
                       Instant createdAt, boolean acknowledged, String channelsSent) {
        this.id = id;
        this.type = type;
        this.fingerprint = fingerprint;
        this.title = title;
        this.message = message;
        this.entityType = entityType;
        this.entityId = entityId;
        this.createdAt = createdAt;
        this.acknowledged = acknowledged;
        this.channelsSent = channelsSent;
    }

    public String getId() { return id; }
    public String getType() { return type; }
    public String getFingerprint() { return fingerprint; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getEntityType() { return entityType; }
    public String getEntityId() { return entityId; }
    public Instant getCreatedAt() { return createdAt; }
    public boolean isAcknowledged() { return acknowledged; }
    public String getChannelsSent() { return channelsSent; }

    public void setAcknowledged(boolean acknowledged) { this.acknowledged = acknowledged; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof AlertEntity that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}