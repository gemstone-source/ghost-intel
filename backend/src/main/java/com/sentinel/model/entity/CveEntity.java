package com.sentinel.model.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;

/**
 * JPA entity for the {@code cves} table — one row per unique CVE identifier
 * enriched with CVSS, EPSS, and CISA KEV data.
 *
 * <p>Additive table created by Hibernate {@code ddl-auto: update}; never
 * touches existing {@code news_articles} or {@code article_exploits} data.
 */
@Entity
@Table(name = "cves", indexes = {
    @Index(name = "idx_cves_severity", columnList = "cvss_severity"),
    @Index(name = "idx_cves_kev", columnList = "kev_flag"),
    @Index(name = "idx_cves_published", columnList = "published")
})
public class CveEntity {

    @Id
    @Column(length = 30, nullable = false)
    private String id;

    @Column(name = "cvss_score")
    private Double cvssScore;

    @Column(name = "cvss_severity", length = 10)
    private String cvssSeverity;

    @Column(name = "epss_score")
    private Double epssScore;

    @Column(name = "epss_percentile")
    private Double epssPercentile;

    @Column(name = "kev_flag", nullable = false)
    private boolean kevFlag = false;

    @Column(name = "kev_date_added")
    private Instant kevDateAdded;

    @Column(name = "kev_due_date")
    private Instant kevDueDate;

    @Column(length = 4000)
    private String description;

    @Column
    private Instant published;

    @Column(name = "last_enriched")
    private Instant lastEnriched;

    protected CveEntity() {}

    public CveEntity(String id) {
        this.id = id;
    }

    public String getId() { return id; }
    public Double getCvssScore() { return cvssScore; }
    public void setCvssScore(Double cvssScore) { this.cvssScore = cvssScore; }
    public String getCvssSeverity() { return cvssSeverity; }
    public void setCvssSeverity(String cvssSeverity) { this.cvssSeverity = cvssSeverity; }
    public Double getEpssScore() { return epssScore; }
    public void setEpssScore(Double epssScore) { this.epssScore = epssScore; }
    public Double getEpssPercentile() { return epssPercentile; }
    public void setEpssPercentile(Double epssPercentile) { this.epssPercentile = epssPercentile; }
    public boolean isKevFlag() { return kevFlag; }
    public void setKevFlag(boolean kevFlag) { this.kevFlag = kevFlag; }
    public Instant getKevDateAdded() { return kevDateAdded; }
    public void setKevDateAdded(Instant kevDateAdded) { this.kevDateAdded = kevDateAdded; }
    public Instant getKevDueDate() { return kevDueDate; }
    public void setKevDueDate(Instant kevDueDate) { this.kevDueDate = kevDueDate; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Instant getPublished() { return published; }
    public void setPublished(Instant published) { this.published = published; }
    public Instant getLastEnriched() { return lastEnriched; }
    public void setLastEnriched(Instant lastEnriched) { this.lastEnriched = lastEnriched; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CveEntity that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}