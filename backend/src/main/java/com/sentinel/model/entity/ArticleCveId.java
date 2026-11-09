package com.sentinel.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

/**
 * Composite primary key for the {@code article_cves} join table.
 */
@Embeddable
public class ArticleCveId implements Serializable {

    @Column(name = "article_id", length = 36, nullable = false)
    private String articleId;

    @Column(name = "cve_id", length = 30, nullable = false)
    private String cveId;

    public ArticleCveId() {}

    public ArticleCveId(String articleId, String cveId) {
        this.articleId = articleId;
        this.cveId = cveId;
    }

    public String getArticleId() { return articleId; }
    public void setArticleId(String articleId) { this.articleId = articleId; }
    public String getCveId() { return cveId; }
    public void setCveId(String cveId) { this.cveId = cveId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ArticleCveId that)) return false;
        return Objects.equals(articleId, that.articleId) && Objects.equals(cveId, that.cveId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(articleId, cveId);
    }
}