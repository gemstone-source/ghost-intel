package com.sentinel.smoke;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Smoke tests for the Security News endpoints (/api/news/**).
 * Guards the news list, search, source filter, sources, status and refresh
 * contracts against regressions.
 */
@DisplayName("Security News smoke tests")
class SecurityNewsSmokeTest extends SmokeTestBase {

    @BeforeEach
    void setUp() {
        stubNewsService();
    }

    @Nested
    @DisplayName("GET /api/news — list")
    class NewsList {

        @Test
        @DisplayName("returns 200 with paginated shape")
        void returnsPaginatedShape() throws Exception {
            String body = mockMvc.perform(get("/api/news")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.get("items").isArray() : "items not array";
            assert root.has("totalCount") : "missing totalCount";
            assert root.has("page") : "missing page";
            assert root.has("size") : "missing size";
            assert root.has("totalPages") : "missing totalPages";
            assert root.get("totalCount").asInt() == 36 : "totalCount";
            assert root.get("page").asInt() == 1 : "page";
        }

        @Test
        @DisplayName("items have id, title, link, source, publishedAt")
        void itemShape() throws Exception {
            String body = mockMvc.perform(get("/api/news")
                    .header(API_KEY_HEADER, API_KEY))
                .andReturn().getResponse().getContentAsString();

            var items = parseJson(body).get("items");
            assert items.size() > 0 : "no items";
            var first = items.get(0);
            for (String f : new String[]{"id", "title", "link", "source", "publishedAt"}) {
                assert first.has(f) : "item missing " + f;
            }
        }

        @Test
        @DisplayName("returns 401 without API key")
        void rejectsMissingApiKey() throws Exception {
            mockMvc.perform(get("/api/news"))
                .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("GET /api/news?source= — source filter")
    class SourceFilter {

        @Test
        @DisplayName("accepts a source parameter and returns 200")
        void filtersBySource() throws Exception {
            mockMvc.perform(get("/api/news").param("source", "BleepingComputer")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
        }

        @Test
        @DisplayName("rejects page size > 100 with 400")
        void rejectsOversizePage() throws Exception {
            mockMvc.perform(get("/api/news").param("size", "101")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("GET /api/news/search — search")
    class Search {

        @Test
        @DisplayName("returns 200 with results for a query")
        void searchReturnsResults() throws Exception {
            mockMvc.perform(get("/api/news/search").param("q", "vulnerability")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.totalCount").exists());
        }

        @Test
        @DisplayName("rejects blank query with 400")
        void rejectsBlankQuery() throws Exception {
            mockMvc.perform(get("/api/news/search").param("q", "")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("rejects missing q parameter with 400")
        void rejectsMissingQuery() throws Exception {
            mockMvc.perform(get("/api/news/search")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("GET /api/news/sources")
    class Sources {

        @Test
        @DisplayName("returns 200 with all 12 source names")
        void returnsAllSources() throws Exception {
            String body = mockMvc.perform(get("/api/news/sources")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var arr = parseJson(body);
            assert arr.isArray() : "sources not array";
            assert arr.size() == 12 : "expected 12 sources, got " + arr.size();
        }
    }

    @Nested
    @DisplayName("GET /api/news/status")
    class Status {

        @Test
        @DisplayName("returns 200 with totalArticles, lastRefreshAt, sources")
        void returnsStatusShape() throws Exception {
            String body = mockMvc.perform(get("/api/news/status")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.has("totalArticles") : "missing totalArticles";
            assert root.has("lastRefreshAt") : "missing lastRefreshAt";
            assert root.has("sources") : "missing sources";
        }
    }

    @Nested
    @DisplayName("POST /api/news/refresh — Refresh Feeds")
    class Refresh {

        @Test
        @DisplayName("returns 200 with status and totalArticles")
        void refreshReturnsOk() throws Exception {
            String body = mockMvc.perform(post("/api/news/refresh")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert "completed".equals(root.get("status").asText()) : "status";
            assert root.has("totalArticles") : "missing totalArticles";
            assert root.has("lastRefreshAt") : "missing lastRefreshAt";
        }

        @Test
        @DisplayName("returns 401 without API key")
        void rejectsMissingApiKey() throws Exception {
            mockMvc.perform(post("/api/news/refresh"))
                .andExpect(status().isUnauthorized());
        }
    }
}