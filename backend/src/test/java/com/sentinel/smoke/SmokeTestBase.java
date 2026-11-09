package com.sentinel.smoke;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sentinel.model.dto.PaginatedResponse;
import com.sentinel.model.dto.SecurityNewsArticle;
import com.sentinel.service.SecurityNewsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

/**
 * Shared base for all smoke tests. Boots the full Spring context under the
 * "test" profile (in-memory H2, create-drop) and stubs out the
 * SecurityNewsService so no live feed fetches or network calls happen.
 *
 * <p>These tests guard the existing HTTP contract of the dashboard and news
 * endpoints. They must keep passing before and after every phase so that new
 * features can never silently break existing routes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class SmokeTestBase {

    static final String API_KEY_HEADER = "X-API-Key";
    static final String API_KEY = "test-api-key";

    static final List<String> SOURCES = List.of(
        "BleepingComputer", "The Hacker News", "Dark Reading", "Krebs on Security",
        "SecurityWeek", "CISA Advisories", "Exploit-DB", "CyberScoop",
        "The Record", "Schneier on Security", "Darknet", "Graham Cluley"
    );

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @MockBean
    protected SecurityNewsService newsService;

    /**
     * Build a deterministic list of sample articles spanning all 12 sources.
     */
    static List<SecurityNewsArticle> sampleArticles() {
        Instant base = Instant.parse("2026-11-09T12:00:00Z");
        List<SecurityNewsArticle> articles = new ArrayList<>();
        int idx = 0;
        for (String source : SOURCES) {
            for (int i = 0; i < 3; i++) {
                articles.add(new SecurityNewsArticle(
                    "art-" + idx,
                    source + " article " + i + " — vulnerability disclosure",
                    "https://example.com/" + source.replaceAll("\\s+", "-") + "/" + i,
                    "Description for article " + idx + " mentioning a critical vulnerability.",
                    source,
                    "author-" + idx,
                    base.minusSeconds(3600L * idx),
                    List.of("vulnerability", "security")
                ));
                idx++;
            }
        }
        return articles;
    }

    /**
     * Stub every SecurityNewsService method used by the controllers so the
     * full request path works without touching the network or the DB.
     */
    void stubNewsService() {
        List<SecurityNewsArticle> articles = sampleArticles();

        when(newsService.getAllArticles()).thenReturn(articles);
        when(newsService.getAvailableSources()).thenReturn(SOURCES);
        when(newsService.getTotalArticles()).thenReturn(articles.size());
        when(newsService.getLastRefreshAt()).thenReturn(Instant.now());

        when(newsService.getLatestNews(anyString(), anyInt(), anyInt()))
            .thenAnswer(inv -> paginate(articles, inv.getArgument(1), inv.getArgument(2)));
        when(newsService.getLatestNews(isNull(), anyInt(), anyInt()))
            .thenAnswer(inv -> paginate(articles, 1, inv.getArgument(2)));

        when(newsService.searchArticles(anyString(), anyString(), anyInt(), anyInt()))
            .thenAnswer(inv -> paginate(articles, inv.getArgument(2), inv.getArgument(3)));
        when(newsService.searchArticles(anyString(), isNull(), anyInt(), anyInt()))
            .thenAnswer(inv -> paginate(articles, inv.getArgument(2), inv.getArgument(3)));
    }

    private PaginatedResponse<SecurityNewsArticle> paginate(List<SecurityNewsArticle> all, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.max(size, 1);
        int total = all.size();
        int from = Math.min((safePage - 1) * safeSize, total);
        int to = Math.min(from + safeSize, total);
        List<SecurityNewsArticle> items = IntStream.range(from, to)
            .mapToObj(all::get)
            .toList();
        return PaginatedResponse.of(items, total, safePage, safeSize);
    }

    JsonNode parseJson(String body) throws Exception {
        return objectMapper.readTree(body);
    }
}