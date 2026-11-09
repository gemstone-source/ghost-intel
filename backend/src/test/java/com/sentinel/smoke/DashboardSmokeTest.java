package com.sentinel.smoke;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Smoke tests for the Dashboard endpoints (/api/dashboard/**).
 * Guards the dashboard stats contract against regressions.
 */
@DisplayName("Dashboard smoke tests")
class DashboardSmokeTest extends SmokeTestBase {

    @BeforeEach
    void setUp() {
        stubNewsService();
    }

    @Nested
    @DisplayName("GET /api/dashboard/overview")
    class Overview {

        @Test
        @DisplayName("returns 200 with metrics, recentArticles and articlesBySource")
        void returnsOverviewShape() throws Exception {
            String body = mockMvc.perform(get("/api/dashboard/overview")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.has("metrics") : "missing metrics";
            assert root.has("recentArticles") : "missing recentArticles";
            assert root.has("articlesBySource") : "missing articlesBySource";

            var metrics = root.get("metrics");
            assert metrics.get("totalArticles").asInt() == 36 : "totalArticles";
            assert metrics.get("totalSources").asInt() == 12 : "totalSources";
            assert metrics.has("articlesToday") : "missing articlesToday";
            assert metrics.has("articlesThisWeek") : "missing articlesThisWeek";

            assert root.get("recentArticles").isArray() : "recentArticles not array";
            assert root.get("articlesBySource").isObject() : "articlesBySource not object";
        }

        @Test
        @DisplayName("recentArticles are sorted newest-first and capped at 10")
        void recentArticlesCappedAndSorted() throws Exception {
            String body = mockMvc.perform(get("/api/dashboard/overview")
                    .header(API_KEY_HEADER, API_KEY))
                .andReturn().getResponse().getContentAsString();

            var recent = parseJson(body).get("recentArticles");
            assert recent.size() == 10 : "expected 10 recent articles, got " + recent.size();

            long prev = Long.MAX_VALUE;
            for (var a : recent) {
                long ts = a.get("publishedAt").asLong();
                assert ts <= prev : "recentArticles not sorted desc";
                prev = ts;
            }
        }

        @Test
        @DisplayName("articlesBySource has an entry per source")
        void articlesBySourcePerSource() throws Exception {
            String body = mockMvc.perform(get("/api/dashboard/overview")
                    .header(API_KEY_HEADER, API_KEY))
                .andReturn().getResponse().getContentAsString();

            var bySource = parseJson(body).get("articlesBySource");
            for (String s : SOURCES) {
                assert bySource.has(s) : "articlesBySource missing " + s;
                assert bySource.get(s).asInt() == 3 : "expected 3 for " + s;
            }
        }

        @Test
        @DisplayName("returns 401 without API key")
        void rejectsMissingApiKey() throws Exception {
            mockMvc.perform(get("/api/dashboard/overview"))
                .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("returns 401 with wrong API key")
        void rejectsBadApiKey() throws Exception {
            mockMvc.perform(get("/api/dashboard/overview")
                    .header(API_KEY_HEADER, "wrong"))
                .andExpect(status().isUnauthorized());
        }
    }
}