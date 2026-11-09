package com.sentinel.model.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;

/**
 * JPA entity for the {@code pocs} table — one row per discovered PoC reference
 * (link-only: stores URL + metadata, never PoC code itself).
 *
 * <p>Additive table created by Hibernate {@code ddl-auto: update}; never
 * touches existing tables.
 */
@Entity
@Table(name = "pocs", indexes = {
    @Index(name = "idx_pocs_cve_id", columnList = "cve_id"),
    @Index(name = "idx_pocs_source", columnList = "source"),
    @Index(name = "idx_pocs_first_seen", columnList = "first_seen")
})
public class PoCEntity {

    @Id
    @Column(length = 36, nullable = false)
    private String id;

    @Column(name = "cve_id", nullable = false, length = 30)
    private String cveId;

    @Column(nullable = false, length = 50)
    private String source;

    @Column(nullable = false, length = 2000)
    private String url;

    @Column(length = 500)
    private String title;

    @Column(name = "first_seen", nullable = false)
    private Instant firstSeen;

    @Column(nullable = false)
    private boolean verified = false;

    protected PoCEntity() {}

    public PoCEntity(String id, String cveId, String source, String url,
                     String title, Instant firstSeen, boolean verified) {
        this.id = id;
        this.cveId = cveId;
        this.source = source;
        this.url = url;
        this.title = title;
        this.firstSeen = firstSeen;
        this.verified = verified;
    }

    public String getId() { return id; }
    public String getCveId() { return cveId; }
    public String getSource() { return source; }
    public String getUrl() { return url; }
    public String getTitle() { return title; }
    public Instant getFirstSeen() { return firstSeen; }
    public boolean isVerified() { return verified; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PoCEntity that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}