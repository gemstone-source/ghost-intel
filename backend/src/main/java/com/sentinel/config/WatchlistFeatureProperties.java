package com.sentinel.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Type-safe binding for the {@code sentinel.features.watchlist.*} feature-flag block.
 * All watchlist features are gated behind these flags so failures never crash
 * the app or block article ingestion.
 */
@ConfigurationProperties(prefix = "sentinel.features.watchlist")
public class WatchlistFeatureProperties {

    private boolean enabled = true;
    private boolean alertsEnabled = true;
    private String[] defaultEntries = {"OpenSSH", "GitLab", "Harbor", "SonarQube", "Wazuh", "USSD"};

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isAlertsEnabled() { return alertsEnabled; }
    public void setAlertsEnabled(boolean alertsEnabled) { this.alertsEnabled = alertsEnabled; }
    public String[] getDefaultEntries() { return defaultEntries; }
    public void setDefaultEntries(String[] defaultEntries) { this.defaultEntries = defaultEntries; }
}