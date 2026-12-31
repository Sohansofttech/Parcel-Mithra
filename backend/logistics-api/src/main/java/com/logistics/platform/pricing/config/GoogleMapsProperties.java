package com.logistics.platform.pricing.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds {@code app.integrations.google-maps.*} from {@code application.yml}.
 */
@ConfigurationProperties(prefix = "app.integrations.google-maps")
public class GoogleMapsProperties {

    private String serverApiKey = "";
    private String routesApiUrl = "https://routes.googleapis.com/directions/v2:computeRoutes";
    private int connectTimeoutMs = 3000;
    private int readTimeoutMs = 5000;
    private boolean allowDevHaversineFallback = false;

    public String getServerApiKey() {
        return serverApiKey;
    }

    public void setServerApiKey(String serverApiKey) {
        this.serverApiKey = normalizeConfigValue(serverApiKey);
    }

    private static String normalizeConfigValue(String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() >= 2) {
            char first = trimmed.charAt(0);
            char last = trimmed.charAt(trimmed.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return trimmed.substring(1, trimmed.length() - 1).trim();
            }
        }
        return trimmed;
    }

    public String getRoutesApiUrl() {
        return routesApiUrl;
    }

    public void setRoutesApiUrl(String routesApiUrl) {
        this.routesApiUrl = routesApiUrl;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }

    public boolean isAllowDevHaversineFallback() {
        return allowDevHaversineFallback;
    }

    public void setAllowDevHaversineFallback(boolean allowDevHaversineFallback) {
        this.allowDevHaversineFallback = allowDevHaversineFallback;
    }

    public boolean isConfigured() {
        return serverApiKey != null && !serverApiKey.isBlank();
    }
}
