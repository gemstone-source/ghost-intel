package com.sentinel.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Type-safe binding for the {@code sentinel.features.cve.*} feature-flag block.
 * Every CVE feature is gated behind these flags so that a failure in any
 * enrichment source can never crash the app or block article ingestion.
 *
 * <p>All flags default to {@code true} but can be disabled individually via
 * environment variables (e.g. {@code NVD_ENABLED=false}).
 */
@ConfigurationProperties(prefix = "sentinel.features.cve")
public class CveFeatureProperties {

    private boolean enabled = true;
    private Extraction extraction = new Extraction();
    private Nvd nvd = new Nvd();
    private Epss epss = new Epss();
    private Kev kev = new Kev();

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public Extraction getExtraction() { return extraction; }
    public void setExtraction(Extraction extraction) { this.extraction = extraction; }
    public Nvd getNvd() { return nvd; }
    public void setNvd(Nvd nvd) { this.nvd = nvd; }
    public Epss getEpss() { return epss; }
    public void setEpss(Epss epss) { this.epss = epss; }
    public Kev getKev() { return kev; }
    public void setKev(Kev kev) { this.kev = kev; }

    public static class Extraction {
        private boolean enabled = true;
        private int batchSize = 50;
        private long intervalMs = 300000;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public int getBatchSize() { return batchSize; }
        public void setBatchSize(int batchSize) { this.batchSize = batchSize; }
        public long getIntervalMs() { return intervalMs; }
        public void setIntervalMs(long intervalMs) { this.intervalMs = intervalMs; }
    }

    public static class Nvd {
        private boolean enabled = true;
        private String baseUrl = "https://services.nvd.nist.gov/rest/v2.0/cves";
        private String apiKey = "";
        private int cacheTtlHours = 24;
        private long requestDelayMs = 6000;
        private int batchSize = 20;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public int getCacheTtlHours() { return cacheTtlHours; }
        public void setCacheTtlHours(int cacheTtlHours) { this.cacheTtlHours = cacheTtlHours; }
        public long getRequestDelayMs() { return requestDelayMs; }
        public void setRequestDelayMs(long requestDelayMs) { this.requestDelayMs = requestDelayMs; }
        public int getBatchSize() { return batchSize; }
        public void setBatchSize(int batchSize) { this.batchSize = batchSize; }
    }

    public static class Epss {
        private boolean enabled = true;
        private String allUrl = "https://epss.cybersecurity.com/api/v1/all";
        private String singleUrl = "https://epss.cybersecurity.com/api/v1";
        private String refreshCron = "0 0 6 * * ?";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getAllUrl() { return allUrl; }
        public void setAllUrl(String allUrl) { this.allUrl = allUrl; }
        public String getSingleUrl() { return singleUrl; }
        public void setSingleUrl(String singleUrl) { this.singleUrl = singleUrl; }
        public String getRefreshCron() { return refreshCron; }
        public void setRefreshCron(String refreshCron) { this.refreshCron = refreshCron; }
    }

    public static class Kev {
        private boolean enabled = true;
        private String url = "https://www.cisa.gov/sites/default/files/feeds/known_exploited_vulnerabilities.json";
        private String refreshCron = "0 30 6 * * ?";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }
        public String getRefreshCron() { return refreshCron; }
        public void setRefreshCron(String refreshCron) { this.refreshCron = refreshCron; }
    }
}