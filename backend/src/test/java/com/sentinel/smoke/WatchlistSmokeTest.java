package com.sentinel.smoke;

import com.sentinel.model.entity.CveEntity;
import com.sentinel.model.entity.NewsArticleEntity;
import com.sentinel.model.entity.WatchlistEntryEntity;
import com.sentinel.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Smoke tests for the Watchlist endpoints (/api/watchlist/**).
 * Seeds the in-memory H2 with a watchlist entry, a matching article,
 * and a matching CVE, then verifies CRUD and match contracts.
 */
@DisplayName("Watchlist smoke tests")
class WatchlistSmokeTest extends SmokeTestBase {

    @Autowired
    private WatchlistEntryRepository watchlistRepository;

    @Autowired
    private NewsArticleRepository newsArticleRepository;

    @Autowired
    private CveRepository cveRepository;

    private static final String MATCHING_ARTICLE_ID = "art-watch-1";
    private static final String NON_MATCHING_ARTICLE_ID = "art-watch-2";
    private static final String MATCHING_CVE_ID = "CVE-2026-7777";

    @BeforeEach
    void seedWatchlistData() {
        stubNewsService();
        watchlistRepository.deleteAll();
        newsArticleRepository.deleteAll();
        cveRepository.deleteAll();

        Instant now = Instant.now();

        newsArticleRepository.save(new NewsArticleEntity(
            MATCHING_ARTICLE_ID, "Critical OpenSSH vulnerability discovered",
            "https://example.com/openssh-vuln", "RCE in OpenSSH sshd daemon",
            "BleepingComputer", "author1", now, "vuln", now
        ));

        newsArticleRepository.save(new NewsArticleEntity(
            NON_MATCHING_ARTICLE_ID, "General security news roundup",
            "https://example.com/general-news", "Weekly security summary",
            "The Hacker News", "author2", now, "news", now
        ));

        CveEntity cve = new CveEntity(MATCHING_CVE_ID);
        cve.setDescription("OpenSSH remote code execution flaw");
        cve.setCvssScore(9.8);
        cve.setCvssSeverity("CRITICAL");
        cveRepository.save(cve);
    }

    @Nested
    @DisplayName("GET /api/watchlist — list")
    class ListEntries {

        @Test
        @DisplayName("returns 200 with empty list initially")
        void returnsEmptyList() throws Exception {
            String body = mockMvc.perform(get("/api/watchlist")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            assert parseJson(body).isArray() : "should be array";
        }

        @Test
        @DisplayName("returns 401 without API key")
        void rejectsMissingApiKey() throws Exception {
            mockMvc.perform(get("/api/watchlist"))
                .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("POST /api/watchlist — add")
    class AddEntry {

        @Test
        @DisplayName("creates a new watchlist entry")
        void createsEntry() throws Exception {
            String body = mockMvc.perform(post("/api/watchlist")
                    .header(API_KEY_HEADER, API_KEY)
                    .contentType("application/json")
                    .content("{\"keyword\":\"OpenSSH\",\"aliases\":[\"sshd\",\"opensshd\"]}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert "OpenSSH".equals(root.get("keyword").asText()) : "keyword";
            assert root.get("aliases").isArray() : "aliases array";
            assert root.get("aliases").size() == 2 : "2 aliases";
        }

        @Test
        @DisplayName("rejects empty keyword")
        void rejectsEmptyKeyword() throws Exception {
            mockMvc.perform(post("/api/watchlist")
                    .header(API_KEY_HEADER, API_KEY)
                    .contentType("application/json")
                    .content("{\"keyword\":\"\"}"))
                .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("PUT /api/watchlist/{id} — update")
    class UpdateEntry {

        @Test
        @DisplayName("updates an existing entry")
        void updatesEntry() throws Exception {
            String createBody = mockMvc.perform(post("/api/watchlist")
                    .header(API_KEY_HEADER, API_KEY)
                    .contentType("application/json")
                    .content("{\"keyword\":\"OpenSSH\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            String id = parseJson(createBody).get("id").asText();

            mockMvc.perform(put("/api/watchlist/" + id)
                    .header(API_KEY_HEADER, API_KEY)
                    .contentType("application/json")
                    .content("{\"keyword\":\"OpenSSH\",\"aliases\":[\"sshd\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyword").value("OpenSSH"))
                .andExpect(jsonPath("$.aliases[0]").value("sshd"));
        }
    }

    @Nested
    @DisplayName("DELETE /api/watchlist/{id} — delete")
    class DeleteEntry {

        @Test
        @DisplayName("deletes an existing entry")
        void deletesEntry() throws Exception {
            String createBody = mockMvc.perform(post("/api/watchlist")
                    .header(API_KEY_HEADER, API_KEY)
                    .contentType("application/json")
                    .content("{\"keyword\":\"GitLab\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            String id = parseJson(createBody).get("id").asText();

            mockMvc.perform(delete("/api/watchlist/" + id)
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isNoContent());

            assert watchlistRepository.count() == 0 : "entry should be deleted";
        }
    }

    @Nested
    @DisplayName("GET /api/watchlist/match-articles — batch match")
    class MatchArticles {

        @Test
        @DisplayName("returns matching article IDs keyed to keyword")
        void returnsMatches() throws Exception {
            mockMvc.perform(post("/api/watchlist")
                    .header(API_KEY_HEADER, API_KEY)
                    .contentType("application/json")
                    .content("{\"keyword\":\"OpenSSH\"}"))
                .andExpect(status().isOk());

            String body = mockMvc.perform(get("/api/watchlist/match-articles")
                    .param("ids", MATCHING_ARTICLE_ID + "," + NON_MATCHING_ARTICLE_ID)
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.has(MATCHING_ARTICLE_ID) : "matching article should be present";
            assert "OpenSSH".equals(root.get(MATCHING_ARTICLE_ID).asText()) : "keyword match";
            assert !root.has(NON_MATCHING_ARTICLE_ID) : "non-matching article should be absent";
        }

        @Test
        @DisplayName("returns empty map for no matches")
        void returnsEmptyForNoMatches() throws Exception {
            String body = mockMvc.perform(get("/api/watchlist/match-articles")
                    .param("ids", NON_MATCHING_ARTICLE_ID)
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            assert parseJson(body).isObject() && parseJson(body).size() == 0 : "should be empty";
        }

        @Test
        @DisplayName("matches via alias")
        void matchesViaAlias() throws Exception {
            mockMvc.perform(post("/api/watchlist")
                    .header(API_KEY_HEADER, API_KEY)
                    .contentType("application/json")
                    .content("{\"keyword\":\"SSH Daemon\",\"aliases\":[\"sshd\"]}"))
                .andExpect(status().isOk());

            String body = mockMvc.perform(get("/api/watchlist/match-articles")
                    .param("ids", MATCHING_ARTICLE_ID)
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.has(MATCHING_ARTICLE_ID) : "should match via alias";
        }
    }

    @Nested
    @DisplayName("GET /api/watchlist/match-cves — batch match")
    class MatchCves {

        @Test
        @DisplayName("returns matching CVE IDs keyed to keyword")
        void returnsMatches() throws Exception {
            mockMvc.perform(post("/api/watchlist")
                    .header(API_KEY_HEADER, API_KEY)
                    .contentType("application/json")
                    .content("{\"keyword\":\"OpenSSH\"}"))
                .andExpect(status().isOk());

            String body = mockMvc.perform(get("/api/watchlist/match-cves")
                    .param("ids", MATCHING_CVE_ID)
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.has(MATCHING_CVE_ID) : "matching CVE should be present";
            assert "OpenSSH".equals(root.get(MATCHING_CVE_ID).asText()) : "keyword match";
        }

        @Test
        @DisplayName("returns empty map for non-matching CVE")
        void returnsEmptyForNoMatch() throws Exception {
            String body = mockMvc.perform(get("/api/watchlist/match-cves")
                    .param("ids", "CVE-9999-0000")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            assert parseJson(body).isObject() && parseJson(body).size() == 0 : "should be empty";
        }
    }
}