package com.sentinel.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Type-safe binding for the {@code sentinel.features.poc.*} feature-flag block.
 * Every PoC feature is gated behind these flags so that a failure in any
 * discovery source can never crash the app or block article ingestion.
 *
 * <p>All flags default to {@code true} but can be disabled individually via
 * environment variables (e.g. {@code POC_GITHUB_ENABLED=false}).
 */
@ConfigurationProperties(prefix = "sentinel.features.poc")
public class PoCFeatureProperties {

    private boolean enabled = true;
    private Discovery discovery = new Discovery();
    private ExploitDb exploitDb = new ExploitDb();
    private Nvd nvd = new Nvd();
    private GitHub github = new GitHub();
    private Nuclei nuclei = new Nuclei();
    private Metasploit metasploit = new Metasploit();

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public Discovery getDiscovery() { return discovery; }
    public void setDiscovery(Discovery discovery) { this.discovery = discovery; }
    public ExploitDb getExploitDb() { return exploitDb; }
    public void setExploitDb(ExploitDb exploitDb) { this.exploitDb = exploitDb; }
    public Nvd getNvd() { return nvd; }
    public void setNvd(Nvd nvd) { this.nvd = nvd; }
    public GitHub getGithub() { return github; }
    public void setGithub(GitHub github) { this.github = github; }
    public Nuclei getNuclei() { return nuclei; }
    public void setNuclei(Nuclei nuclei) { this.nuclei = nuclei; }
    public Metasploit getMetasploit() { return metasploit; }
    public void setMetasploit(Metasploit metasploit) { this.metasploit = metasploit; }

    public static class Discovery {
        private boolean enabled = true;
        private int batchSize = 20;
        private long intervalMs = 1800000;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public int getBatchSize() { return batchSize; }
        public void setBatchSize(int batchSize) { this.batchSize = batchSize; }
        public long getIntervalMs() { return intervalMs; }
        public void setIntervalMs(long intervalMs) { this.intervalMs = intervalMs; }
    }

    public static class ExploitDb {
        private boolean enabled = true;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }

    public static class Nvd {
        private boolean enabled = true;
        private String baseUrl = "https://services.nvd.nist.gov/rest/v2.0/cves";
        private String apiKey = "";
        private long requestDelayMs = 6000;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public long getRequestDelayMs() { return requestDelayMs; }
        public void setRequestDelayMs(long requestDelayMs) { this.requestDelayMs = requestDelayMs; }
    }

    public static class GitHub {
        private boolean enabled = true;
        private String token = "";
        private int minStars = 1;
        private int maxResults = 5;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getToken() { return token; }
        public void setToken(String token) { this.token = token; }
        public int getMinStars() { return minStars; }
        public void setMinStars(int minStars) { this.minStars = minStars; }
        public int getMaxResults() { return maxResults; }
        public void setMaxResults(int maxResults) { this.maxResults = maxResults; }
    }

    public static class Nuclei {
        private boolean enabled = true;
        private String repo = "projectdiscovery/nuclei-templates";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getRepo() { return repo; }
        public void setRepo(String repo) { this.repo = repo; }
    }

    public static class Metasploit {
        private boolean enabled = true;
        private String repo = "rapid7/metasploit-framework";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getRepo() { return repo; }
        public void setRepo(String repo) { this.repo = repo; }
    }
}