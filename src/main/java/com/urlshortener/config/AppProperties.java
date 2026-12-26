package com.urlshortener.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String baseUrl = "http://localhost:8080";
    private SafeBrowsing safeBrowsing = new SafeBrowsing();
    private GeoIp geoip = new GeoIp();
    private Qr qr = new Qr();

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        if (baseUrl != null && baseUrl.endsWith("/")) {
            this.baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        } else {
            this.baseUrl = baseUrl;
        }
    }

    public SafeBrowsing getSafeBrowsing() {
        return safeBrowsing;
    }

    public void setSafeBrowsing(SafeBrowsing safeBrowsing) {
        this.safeBrowsing = safeBrowsing;
    }

    public GeoIp getGeoip() {
        return geoip;
    }

    public void setGeoip(GeoIp geoip) {
        this.geoip = geoip;
    }

    public Qr getQr() {
        return qr;
    }

    public void setQr(Qr qr) {
        this.qr = qr;
    }

    public static class SafeBrowsing {
        private boolean enabled = true;
        private String apiKey = "";
        private boolean failClosed = false;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public boolean isFailClosed() {
            return failClosed;
        }

        public void setFailClosed(boolean failClosed) {
            this.failClosed = failClosed;
        }
    }

    public static class GeoIp {
        private String databasePath = "";

        public String getDatabasePath() {
            return databasePath;
        }

        public void setDatabasePath(String databasePath) {
            this.databasePath = databasePath;
        }
    }

    public static class Qr {
        private int size = 300;

        public int getSize() {
            return size;
        }

        public void setSize(int size) {
            this.size = size;
        }
    }
}
