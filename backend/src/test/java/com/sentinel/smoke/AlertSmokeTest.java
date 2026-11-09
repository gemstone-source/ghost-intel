package com.sentinel.smoke;

import com.sentinel.model.entity.AlertEntity;
import com.sentinel.repository.AlertRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Smoke tests for the Alerts endpoints (/api/alerts/**).
 * Seeds the in-memory H2 with alert rows and verifies list, acknowledge,
 * acknowledge-all, and test-alert contracts.
 */
@DisplayName("Alert smoke tests")
class AlertSmokeTest extends SmokeTestBase {

    @Autowired
    private AlertRepository alertRepository;

    private static final String SEED_ALERT_ID = "alert-seed-1";
    private static final String SEED_ALERT_ID_2 = "alert-seed-2";

    @BeforeEach
    void seedAlertData() {
        stubNewsService();
        alertRepository.deleteAll();

        Instant now = Instant.now();

        alertRepository.save(new AlertEntity(
            SEED_ALERT_ID, "WATCHLIST_MATCH", "fp-1",
            "Watchlist match: 'OpenSSH' in article",
            "Article: Critical OpenSSH vulnerability\nSource: BleepingComputer",
            "ARTICLE", "art-1", now, false, null
        ));

        alertRepository.save(new AlertEntity(
            SEED_ALERT_ID_2, "KEV_ADDITION", "fp-2",
            "New KEV entry: CVE-2026-1234",
            "CVE-2026-1234 has been added to CISA KEV.",
            "CVE", "CVE-2026-1234", now.minusSeconds(3600), true, null
        ));
    }

    @Nested
    @DisplayName("GET /api/alerts — list")
    class ListAlerts {

        @Test
        @DisplayName("returns 200 with alert list")
        void returnsAlertList() throws Exception {
            String body = mockMvc.perform(get("/api/alerts")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.isArray() : "should be array";
            assert root.size() == 2 : "should have 2 alerts";
        }

        @Test
        @DisplayName("filters by type")
        void filtersByType() throws Exception {
            String body = mockMvc.perform(get("/api/alerts")
                    .param("type", "KEV_ADDITION")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.size() == 1 : "should have 1 KEV alert";
            assert "KEV_ADDITION".equals(root.get(0).get("type").asText()) : "type";
        }

        @Test
        @DisplayName("filters unacknowledged only")
        void filtersUnacknowledgedOnly() throws Exception {
            String body = mockMvc.perform(get("/api/alerts")
                    .param("unacknowledgedOnly", "true")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

            var root = parseJson(body);
            assert root.size() == 1 : "should have 1 unacknowledged";
            assert !root.get(0).get("acknowledged").asBoolean() : "not acknowledged";
        }

        @Test
        @DisplayName("returns 401 without API key")
        void rejectsMissingApiKey() throws Exception {
            mockMvc.perform(get("/api/alerts"))
                .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("POST /api/alerts/{id}/acknowledge")
    class Acknowledge {

        @Test
        @DisplayName("acknowledges a single alert")
        void acknowledgesAlert() throws Exception {
            mockMvc.perform(post("/api/alerts/" + SEED_ALERT_ID + "/acknowledge")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acknowledged").value(true));

            var alert = alertRepository.findById(SEED_ALERT_ID).orElseThrow();
            assert alert.isAcknowledged() : "alert should be acknowledged";
        }
    }

    @Nested
    @DisplayName("POST /api/alerts/acknowledge-all")
    class AcknowledgeAll {

        @Test
        @DisplayName("acknowledges all alerts")
        void acknowledgesAll() throws Exception {
            mockMvc.perform(post("/api/alerts/acknowledge-all")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acknowledged").value(true));

            assert alertRepository.findById(SEED_ALERT_ID).orElseThrow().isAcknowledged();
            assert alertRepository.findById(SEED_ALERT_ID_2).orElseThrow().isAcknowledged();
        }
    }

    @Nested
    @DisplayName("POST /api/alerts/test")
    class TestAlert {

        @Test
        @DisplayName("fires a test alert")
        void firesTestAlert() throws Exception {
            long countBefore = alertRepository.count();

            mockMvc.perform(post("/api/alerts/test")
                    .header(API_KEY_HEADER, API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fired").value(true));

            assert alertRepository.count() == countBefore + 1 : "new alert should be created";
        }

        @Test
        @DisplayName("returns 401 without API key")
        void rejectsMissingApiKey() throws Exception {
            mockMvc.perform(post("/api/alerts/test"))
                .andExpect(status().isUnauthorized());
        }
    }
}