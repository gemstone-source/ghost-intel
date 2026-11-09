package com.sentinel.smoke;

import com.sentinel.model.entity.ArticleCveEntity;
import com.sentinel.model.entity.ArticleCveId;
import com.sentinel.model.entity.CveEntity;
import com.sentinel.model.entity.NewsArticleEntity;
import com.sentinel.repository.ArticleCveRepository;
import com.sentinel.repository.CveRepository;
import com.sentinel.repository.NewsArticleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Smoke tests for the CVE Tracker endpoints (/api/cves/**).
 * Seeds the in-memory H2 with CVE + article-link data and verifies the
 * list, detail, and batch-summary contracts.
 */
@DisplayName("CVE smoke tests")
class CveSmokeTest extends SmokeTestBase {

    @Autowired
    private CveRepository cveRepository;

    @Autowired
    private ArticleCveRepository articleCveRepository;

    @Autowired
    private NewsArticleRepository newsArticleRepository;

    @BeforeEach
    void seedCveData() {
        stubNewsService();
        articleCveRepository.deleteAll();
        cveRepository.deleteAll();
        newsArticleRepository.deleteAll();

        Instant now = Instant.now();

        NewsArticleEntity article = new NewsArticleEntity(
            "art-cve-1", "Critical RCE in product X — CVE-2026-1234",
            "https://example.com/article1", "Description mentioning CVE-2026-1234",
            "BleepingComputer", "author1", now, "vuln", now
        );
        newsArticleRepository.save(article);

        CveEntity cve1 = new CveEntity("CVE-2026-1234");
        cve1.setCvssScore(9.8);
        cve1.setCvssSeverity("CRITICAL");
        cve1.setEpssScore(0.97);
        cve1.setEpssPercentile(0.99);
        cve1.setKevFlag(true);
        cve1.setKevDateAdded(now);
        cve1.setPublished(now);
        cve1.setLastEnriched(now);
        cveRepository.save(cve1);

        CveEntity cve2 = new CveEntity("CVE-2026-5678");
        cve2.setCvssScore(5.5);
        cve2.setCvssSeverity("MEDIUM");
        cveRepository.save(cve2);

        articleCveRepository.save(new ArticleCveEntity(
            new ArticleCveId("art-cve-1", "CVE-2026-1234"), now));
    }

    @Nested
    @DisplayName("GET /api/cves — list")
    class ListCves {

        @Test
        @DisplayName("returns 200 with paginated CVE list")
        void returnsCveList() throws Exception {
            String body = mockMvc.perform(get("/api/cves")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.get("items").isArray() : "items not array";
            assert root.get("totalCount").asInt() == 2 : "totalCount";
        }

        @Test
        @DisplayName("filters by severity")
        void filtersBySeverity() throws Exception {
            String body = mockMvc.perform(get("/api/cves").param("severity", "CRITICAL")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.get("totalCount").asInt() == 1 : "expected 1 CRITICAL";
            assert "CVE-2026-1234".equals(root.get("items").get(0).get("id").asText());
        }

        @Test
        @DisplayName("filters by kevOnly")
        void filtersByKevOnly() throws Exception {
            String body = mockMvc.perform(get("/api/cves").param("kevOnly", "true")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            assert parseJson(body).get("totalCount").asInt() == 1 : "expected 1 KEV";
        }

        @Test
        @DisplayName("returns 401 without API key")
        void rejectsMissingApiKey() throws Exception {
            mockMvc.perform(get("/api/cves"))
                .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("GET /api/cves/{id} — detail")
    class CveDetail {

        @Test
        @DisplayName("returns 200 with linked articles")
        void returnsDetailWithArticles() throws Exception {
            String body = mockMvc.perform(get("/api/cves/CVE-2026-1234")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert "CVE-2026-1234".equals(root.get("id").asText()) : "id";
            assert root.get("cvssScore").asDouble() == 9.8 : "cvssScore";
            assert root.get("kevFlag").asBoolean() : "kevFlag";
            assert root.get("linkedArticles").isArray() : "linkedArticles";
            assert root.get("linkedArticles").size() == 1 : "should have 1 linked article";
        }

        @Test
        @DisplayName("returns 404 for unknown CVE")
        void returns404ForUnknown() throws Exception {
            mockMvc.perform(get("/api/cves/CVE-9999-9999")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("GET /api/cves/for-articles — batch summaries")
    class ForArticles {

        @Test
        @DisplayName("returns CVE summaries keyed by article ID")
        void returnsSummaries() throws Exception {
            String body = mockMvc.perform(get("/api/cves/for-articles")
                    .param("ids", "art-cve-1")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.has("art-cve-1") : "missing article key";
            var summaries = root.get("art-cve-1");
            assert summaries.isArray() && summaries.size() == 1 : "1 CVE summary";
            assert "CRITICAL".equals(summaries.get(0).get("cvssSeverity").asText()) : "severity";
        }

        @Test
        @DisplayName("returns empty map for articles with no CVEs")
        void returnsEmptyForNoCves() throws Exception {
            String body = mockMvc.perform(get("/api/cves/for-articles")
                    .param("ids", "no-cves-article")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            assert parseJson(body).isObject() && parseJson(body).size() == 0 : "should be empty";
        }
    }

    @Nested
    @DisplayName("POST /api/cves/enrich")
    class Enrich {

        @Test
        @DisplayName("returns 200 with enriched count")
        void enrichReturnsOk() throws Exception {
            mockMvc.perform(post("/api/cves/enrich")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("completed"));
        }
    }
}