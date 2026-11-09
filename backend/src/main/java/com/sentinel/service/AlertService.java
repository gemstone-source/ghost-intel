package com.sentinel.service;

import com.sentinel.config.AlertFeatureProperties;
import com.sentinel.model.dto.AlertDto;
import com.sentinel.model.entity.AlertEntity;
import com.sentinel.repository.*;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Manages alerts: fires, deduplicates, and delivers to configured channels
 * (webhook, Telegram, Slack, email). Also runs a scheduled job that checks
 * for new watchlist matches, KEV additions, and PoCs for watchlist CVEs.
 *
 * <p>Deduplication: each alert has a unique fingerprint. Before firing,
 * the service checks if an alert with the same fingerprint already exists.
 * If so, the alert is silently skipped.
 *
 * <p>All work is behind {@code sentinel.features.alerts.*} flags and wrapped
 * in try/catch so failures never crash the app.
 */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    private final WebClient webClient;
    private final AlertRepository alertRepository;
    private final NewsArticleRepository newsArticleRepository;
    private final CveRepository cveRepository;
    private final PoCRepository pocRepository;
    private final ArticleCveRepository articleCveRepository;
    private final WatchlistService watchlistService;
    private final AlertFeatureProperties props;

    public AlertService(WebClient.Builder webClientBuilder,
                        AlertRepository alertRepository,
                        NewsArticleRepository newsArticleRepository,
                        CveRepository cveRepository,
                        PoCRepository pocRepository,
                        ArticleCveRepository articleCveRepository,
                        WatchlistService watchlistService,
                        AlertFeatureProperties props) {
        this.webClient = webClientBuilder
            .codecs(c -> c.defaultCodecs().maxInMemorySize(2 * 1024 * 1024))
            .build();
        this.alertRepository = alertRepository;
        this.newsArticleRepository = newsArticleRepository;
        this.cveRepository = cveRepository;
        this.pocRepository = pocRepository;
        this.articleCveRepository = articleCveRepository;
        this.watchlistService = watchlistService;
        this.props = props;
    }

    private boolean isEnabled() {
        return props.isEnabled();
    }

    // --- Alert firing with dedup ---

    /**
     * Fire an alert if one with the same fingerprint doesn't already exist.
     * Returns true if a new alert was fired, false if deduplicated.
     */
    @Transactional
    public boolean fireAlert(String type, String fingerprint, String title,
                             String message, String entityType, String entityId) {
        if (!isEnabled()) return false;
        try {
            if (alertRepository.existsByFingerprint(fingerprint)) {
                log.debug("Alert deduplicated (fingerprint={}): {}", fingerprint, title);
                return false;
            }

            String id = UUID.nameUUIDFromBytes(("alert:" + fingerprint).getBytes()).toString();
            Instant now = Instant.now();

            List<String> channels = sendToChannels(type, title, message);
            String channelsStr = channels.isEmpty() ? null : String.join(",", channels);

            AlertEntity alert = new AlertEntity(
                id, type, fingerprint, title, message,
                entityType, entityId, now, false, channelsStr
            );
            alertRepository.save(alert);
            log.info("Alert fired: [{}] {}", type, title);
            return true;
        } catch (Exception e) {
            log.warn("Failed to fire alert: {}", e.getMessage());
            return false;
        }
    }

    // --- Channel delivery ---

    private List<String> sendToChannels(String type, String title, String message) {
        List<String> sent = new ArrayList<>();
        String jsonBody = buildJsonBody(type, title, message);

        if (props.getWebhook().isEnabled() && !props.getWebhook().getUrl().isBlank()) {
            if (sendWebhook(props.getWebhook().getUrl(), jsonBody)) sent.add("WEBHOOK");
        }
        if (props.getTelegram().isEnabled() && !props.getTelegram().getBotToken().isBlank()) {
            if (sendTelegram(props.getTelegram().getBotToken(), props.getTelegram().getChatId(), title, message)) sent.add("TELEGRAM");
        }
        if (props.getSlack().isEnabled() && !props.getSlack().getWebhookUrl().isBlank()) {
            if (sendSlack(props.getSlack().getWebhookUrl(), jsonBody)) sent.add("SLACK");
        }
        if (props.getEmail().isEnabled()) {
            log.info("Email alert (stub): [{}] {}", type, title);
            sent.add("EMAIL");
        }

        return sent;
    }

    private String buildJsonBody(String type, String title, String message) {
        String safeTitle = title == null ? "" : title.replace("\"", "\\\"");
        String safeMsg = message == null ? "" : message.replace("\"", "\\\"");
        return "{\"type\":\"" + type + "\",\"title\":\"" + safeTitle + "\",\"message\":\"" + safeMsg + "\"}";
    }

    private boolean sendWebhook(String url, String jsonBody) {
        try {
            webClient.post().uri(url)
                .header("Content-Type", "application/json")
                .bodyValue(jsonBody)
                .retrieve().bodyToMono(String.class)
                .timeout(Duration.ofSeconds(10)).block();
            return true;
        } catch (Exception e) {
            log.warn("Webhook delivery failed: {}", e.getMessage());
            return false;
        }
    }

    private boolean sendTelegram(String botToken, String chatId, String title, String message) {
        try {
            String text = "🚨 *" + title + "*\n" + (message != null ? message : "");
            String json = "{\"chat_id\":\"" + chatId + "\",\"text\":\"" +
                text.replace("\"", "\\\"").replace("\n", "\\n") +
                "\",\"parse_mode\":\"Markdown\"}";
            webClient.post()
                .uri("https://api.telegram.org/bot" + botToken + "/sendMessage")
                .header("Content-Type", "application/json")
                .bodyValue(json)
                .retrieve().bodyToMono(String.class)
                .timeout(Duration.ofSeconds(10)).block();
            return true;
        } catch (Exception e) {
            log.warn("Telegram delivery failed: {}", e.getMessage());
            return false;
        }
    }

    private boolean sendSlack(String webhookUrl, String jsonBody) {
        try {
            webClient.post().uri(webhookUrl)
                .header("Content-Type", "application/json")
                .bodyValue(jsonBody)
                .retrieve().bodyToMono(String.class)
                .timeout(Duration.ofSeconds(10)).block();
            return true;
        } catch (Exception e) {
            log.warn("Slack delivery failed: {}", e.getMessage());
            return false;
        }
    }

    // --- Scheduled alert checks ---

    @Scheduled(fixedDelayString = "${sentinel.features.alerts.check-interval-ms:300000}",
               initialDelayString = "${sentinel.features.alerts.check-interval-ms:300000}")
    public void scheduledCheck() {
        if (!isEnabled() || !watchlistService.isFeatureEnabled()) return;
        try {
            checkWatchlistMatches();
            checkKevAdditions();
            checkPocForWatchlistCves();
        } catch (Exception e) {
            log.warn("Scheduled alert check failed: {}", e.getMessage());
        }
    }

    private void checkWatchlistMatches() {
        try {
            Instant since = Instant.now().minus(24, ChronoUnit.HOURS);
            var recentArticles = newsArticleRepository.findAll().stream()
                .filter(a -> a.getFetchedAt() != null && a.getFetchedAt().isAfter(since))
                .toList();

            for (var article : recentArticles) {
                String matched = watchlistService.matchText(article.getTitle());
                if (matched == null) matched = watchlistService.matchText(article.getDescription());
                if (matched == null) continue;

                String fingerprint = "WATCHLIST_MATCH:" + article.getId() + ":" + matched;
                String title = "Watchlist match: '" + matched + "' in article";
                String message = "Article: " + article.getTitle() + "\nSource: " + article.getSource();
                fireAlert("WATCHLIST_MATCH", fingerprint, title, message, "ARTICLE", article.getId());
            }
        } catch (Exception e) {
            log.debug("Watchlist match check failed: {}", e.getMessage());
        }
    }

    private void checkKevAdditions() {
        try {
            var kevCves = cveRepository.findAll().stream()
                .filter(c -> c.isKevFlag())
                .toList();

            for (var cve : kevCves) {
                String fingerprint = "KEV_ADDITION:" + cve.getId();
                if (alertRepository.existsByFingerprint(fingerprint)) continue;

                String title = "New KEV entry: " + cve.getId();
                String message = "CVE " + cve.getId() + " has been added to CISA Known Exploited Vulnerabilities.";
                if (cve.getKevDueDate() != null) {
                    message += "\nDue date: " + cve.getKevDueDate();
                }
                fireAlert("KEV_ADDITION", fingerprint, title, message, "CVE", cve.getId());
            }
        } catch (Exception e) {
            log.debug("KEV addition check failed: {}", e.getMessage());
        }
    }

    private void checkPocForWatchlistCves() {
        try {
            var allPocs = pocRepository.findAllOrderByFirstSeenDesc();
            for (var poc : allPocs) {
                if (!watchlistService.isCveRelevant(poc.getCveId())) continue;

                String fingerprint = "POC_WATCHLIST:" + poc.getCveId() + ":" + poc.getId();
                if (alertRepository.existsByFingerprint(fingerprint)) continue;

                String title = "New PoC for watchlist CVE: " + poc.getCveId();
                String message = "A new PoC has been discovered for " + poc.getCveId() +
                    " (which matches your watchlist).\nSource: " + poc.getSource() +
                    "\nURL: " + poc.getUrl();
                fireAlert("POC_WATCHLIST", fingerprint, title, message, "POC", poc.getId());
            }
        } catch (Exception e) {
            log.debug("PoC watchlist check failed: {}", e.getMessage());
        }
    }

    // --- API methods ---

    public List<AlertDto> getAllAlerts() {
        if (!isEnabled()) return List.of();
        return alertRepository.findAllByOrderByCreatedAtDesc().stream()
            .map(this::toDto)
            .collect(Collectors.toList());
    }

    public List<AlertDto> getRecentAlerts(Instant since) {
        if (!isEnabled()) return List.of();
        return alertRepository.findRecentAlerts(since).stream()
            .map(this::toDto)
            .collect(Collectors.toList());
    }

    @Transactional
    public boolean acknowledgeAlert(String id) {
        if (!isEnabled()) return false;
        var alert = alertRepository.findById(id);
        if (alert.isEmpty()) return false;
        alert.get().setAcknowledged(true);
        alertRepository.save(alert.get());
        return true;
    }

    @Transactional
    public boolean acknowledgeAll() {
        if (!isEnabled()) return false;
        var alerts = alertRepository.findAllByOrderByCreatedAtDesc();
        for (var alert : alerts) {
            if (!alert.isAcknowledged()) {
                alert.setAcknowledged(true);
                alertRepository.save(alert);
            }
        }
        return true;
    }

    /**
     * Send a test alert to all enabled channels.
     */
    @Transactional
    public boolean testAlert() {
        if (!isEnabled()) return false;
        String fingerprint = "TEST:" + Instant.now().toEpochMilli();
        return fireAlert("TEST", fingerprint,
            "Test Alert from Ghost CTI",
            "This is a test alert to verify your notification channels are working correctly.",
            "TEST", null);
    }

    public long countAlertsSince(Instant since) {
        try {
            return alertRepository.countByCreatedAtAfter(since);
        } catch (Exception e) {
            return 0;
        }
    }

    // --- helpers ---

    private AlertDto toDto(AlertEntity e) {
        return new AlertDto(
            e.getId(), e.getType(), e.getTitle(), e.getMessage(),
            e.getEntityType(), e.getEntityId(), e.getCreatedAt(),
            e.isAcknowledged(), e.getChannelsSent()
        );
    }
}