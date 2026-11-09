package com.sentinel.smoke;

import com.sentinel.model.entity.ArticleCveEntity;
import com.sentinel.model.entity.ArticleCveId;
import com.sentinel.model.entity.CveEntity;
import com.sentinel.model.entity.NewsArticleEntity;
import com.sentinel.model.entity.PoCEntity;
import com.sentinel.repository.*;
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
 * Smoke tests for the PoC Feed endpoints (/api/pocs/**).
 * Seeds the in-memory H2 with PoC + CVE + article-link data and verifies
 * the list, for-cves, for-articles, and discover contracts.
 */
@DisplayName("PoC smoke tests")
class PoCSmokeTest extends SmokeTestBase {

    @Autowired
    private PoCRepository pocRepository;

    @Autowired
    private CveRepository cveRepository;

    @Autowired
    private ArticleCveRepository articleCveRepository;

    @Autowired
    private NewsArticleRepository newsArticleRepository;

    @BeforeEach
    void seedPocData() {
        stubNewsService();
        pocRepository.deleteAll();
        articleCveRepository.deleteAll();
        cveRepository.deleteAll();
        newsArticleRepository.deleteAll();

        Instant now = Instant.now();

        NewsArticleEntity article = new NewsArticleEntity(
            "art-poc-1", "Critical RCE — CVE-2026-9999",
            "https://example.com/poc-article", "Description for PoC article",
            "BleepingComputer", "author1", now, "vuln", now
        );
        newsArticleRepository.save(article);

        CveEntity cve = new CveEntity("CVE-2026-9999");
        cve.setCvssScore(9.8);
        cve.setCvssSeverity("CRITICAL");
        cveRepository.save(cve);

        articleCveRepository.save(new ArticleCveEntity(
            new ArticleCveId("art-poc-1", "CVE-2026-9999"), now));

        pocRepository.save(new PoCEntity(
            "poc-1", "CVE-2026-9999", "GITHUB",
            "https://github.com/example/cve-2026-9999",
            "example/cve-2026-9999 — PoC exploit",
            42, "Python", now, false
        ));

        pocRepository.save(new PoCEntity(
            "poc-2", "CVE-2026-9999", "EXPLOIT_DB",
            "https://www.exploit-db.com/exploits/12345",
            "Exploit-DB EDB-12345",
            0, null, now, false
        ));
    }

    @Nested
    @DisplayName("GET /api/pocs — list")
    class ListPocs {

        @Test
        @DisplayName("returns 200 with paginated PoC list")
        void returnsPocList() throws Exception {
            String body = mockMvc.perform(get("/api/pocs")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.get("items").isArray() : "items not array";
            assert root.get("totalCount").asInt() == 2 : "totalCount";
        }

        @Test
        @DisplayName("filters by source")
        void filtersBySource() throws Exception {
            String body = mockMvc.perform(get("/api/pocs").param("source", "GITHUB")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.get("totalCount").asInt() == 1 : "expected 1 GITHUB";
            assert "GITHUB".equals(root.get("items").get(0).get("source").asText());
        }

        @Test
        @DisplayName("filters by cveId")
        void filtersByCveId() throws Exception {
            String body = mockMvc.perform(get("/api/pocs").param("cveId", "CVE-2026-9999")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            assert parseJson(body).get("totalCount").asInt() == 2 : "expected 2 for CVE";
        }

        @Test
        @DisplayName("returns 401 without API key")
        void rejectsMissingApiKey() throws Exception {
            mockMvc.perform(get("/api/pocs"))
                .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("GET /api/pocs/for-cves — batch PoC info")
    class ForCves {

        @Test
        @DisplayName("returns PoC info keyed by CVE ID")
        void returnsPocInfo() throws Exception {
            String body = mockMvc.perform(get("/api/pocs/for-cves")
                    .param("ids", "CVE-2026-9999")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.has("CVE-2026-9999") : "missing CVE key";
            var info = root.get("CVE-2026-9999");
            assert info.get("count").asLong() == 2 : "count";
            assert info.get("sources").isArray() : "sources array";
        }

        @Test
        @DisplayName("returns empty map for CVEs with no PoCs")
        void returnsEmptyForNoPocs() throws Exception {
            String body = mockMvc.perform(get("/api/pocs/for-cves")
                    .param("ids", "CVE-9999-0000")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            assert parseJson(body).isObject() && parseJson(body).size() == 0 : "should be empty";
        }
    }

    @Nested
    @DisplayName("GET /api/pocs/for-articles — batch PoC counts")
    class ForArticles {

        @Test
        @DisplayName("returns PoC count keyed by article ID")
        void returnsPocCount() throws Exception {
            String body = mockMvc.perform(get("/api/pocs/for-articles")
                    .param("ids", "art-poc-1")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.has("art-poc-1") : "missing article key";
            assert root.get("art-poc-1").asInt() == 2 : "should have 2 PoCs";
        }

        @Test
        @DisplayName("returns empty map for articles with no PoCs")
        void returnsEmptyForNoPocs() throws Exception {
            String body = mockMvc.perform(get("/api/pocs/for-articles")
                    .param("ids", "no-poc-article")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            assert parseJson(body).isObject() && parseJson(body).size() == 0 : "should be empty";
        }
    }

    @Nested
    @DisplayName("POST /api/pocs/discover")
    class Discover {

        @Test
        @DisplayName("returns 200 with discovered count")
        void discoverReturnsOk() throws Exception {
            mockMvc.perform(post("/api/pocs/discover")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("completed"));
        }
    }
}