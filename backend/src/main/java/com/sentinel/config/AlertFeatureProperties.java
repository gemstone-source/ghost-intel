package com.sentinel.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Type-safe binding for the {@code sentinel.features.alerts.*} feature-flag block.
 * Configures alert delivery channels (webhook, Telegram, Slack, email).
 * Any subset can be enabled — disabled channels are silently skipped.
 */
@ConfigurationProperties(prefix = "sentinel.features.alerts")
public class AlertFeatureProperties {

    private boolean enabled = true;
    private long checkIntervalMs = 300000;
    private Webhook webhook = new Webhook();
    private Telegram telegram = new Telegram();
    private Slack slack = new Slack();
    private Email email = new Email();

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public long getCheckIntervalMs() { return checkIntervalMs; }
    public void setCheckIntervalMs(long checkIntervalMs) { this.checkIntervalMs = checkIntervalMs; }
    public Webhook getWebhook() { return webhook; }
    public void setWebhook(Webhook webhook) { this.webhook = webhook; }
    public Telegram getTelegram() { return telegram; }
    public void setTelegram(Telegram telegram) { this.telegram = telegram; }
    public Slack getSlack() { return slack; }
    public void setSlack(Slack slack) { this.slack = slack; }
    public Email getEmail() { return email; }
    public void setEmail(Email email) { this.email = email; }

    public static class Webhook {
        private boolean enabled = false;
        private String url = "";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }
    }

    public static class Telegram {
        private boolean enabled = false;
        private String botToken = "";
        private String chatId = "";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getBotToken() { return botToken; }
        public void setBotToken(String botToken) { this.botToken = botToken; }
        public String getChatId() { return chatId; }
        public void setChatId(String chatId) { this.chatId = chatId; }
    }

    public static class Slack {
        private boolean enabled = false;
        private String webhookUrl = "";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getWebhookUrl() { return webhookUrl; }
        public void setWebhookUrl(String webhookUrl) { this.webhookUrl = webhookUrl; }
    }

    public static class Email {
        private boolean enabled = false;
        private String smtpHost = "";
        private int smtpPort = 587;
        private String username = "";
        private String password = "";
        private String from = "";
        private String to = "";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getSmtpHost() { return smtpHost; }
        public void setSmtpHost(String smtpHost) { this.smtpHost = smtpHost; }
        public int getSmtpPort() { return smtpPort; }
        public void setSmtpPort(int smtpPort) { this.smtpPort = smtpPort; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
        public String getFrom() { return from; }
        public void setFrom(String from) { this.from = from; }
        public String getTo() { return to; }
        public void setTo(String to) { this.to = to; }
    }
}