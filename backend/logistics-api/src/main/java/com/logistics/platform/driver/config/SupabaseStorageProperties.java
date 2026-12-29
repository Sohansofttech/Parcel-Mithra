package com.logistics.platform.driver.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds server-only Supabase Storage configuration under {@code app.supabase.storage.*}.
 * Service-role credentials must never be exposed to frontend clients.
 */
@ConfigurationProperties(prefix = "app.supabase.storage")
public class SupabaseStorageProperties {

    private String projectUrl = "";
    private String serviceRoleKey = "";
    private int signedUrlTtlSeconds = 300;
    private int connectTimeoutMs = 3000;
    private int readTimeoutMs = 5000;

    public String getProjectUrl() {
        return projectUrl;
    }

    public void setProjectUrl(String projectUrl) {
        this.projectUrl = projectUrl;
    }

    public String getServiceRoleKey() {
        return serviceRoleKey;
    }

    public void setServiceRoleKey(String serviceRoleKey) {
        this.serviceRoleKey = serviceRoleKey;
    }

    public int getSignedUrlTtlSeconds() {
        return signedUrlTtlSeconds;
    }

    public void setSignedUrlTtlSeconds(int signedUrlTtlSeconds) {
        this.signedUrlTtlSeconds = signedUrlTtlSeconds;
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

    public boolean isConfigured() {
        return projectUrl != null && !projectUrl.isBlank()
                && serviceRoleKey != null && !serviceRoleKey.isBlank();
    }
}
