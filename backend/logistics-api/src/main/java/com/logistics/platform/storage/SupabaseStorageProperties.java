package com.logistics.platform.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Backend-only Supabase project &amp; private storage configuration.
 * Service-role credentials must never be exposed to frontend clients or logs.
 */
@ConfigurationProperties(prefix = "app.supabase")
public class SupabaseStorageProperties {

    private String url = "";
    private String projectRef = "";
    private String serviceRoleKey = "";
    private Storage storage = new Storage();

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getProjectRef() {
        return projectRef;
    }

    public void setProjectRef(String projectRef) {
        this.projectRef = projectRef;
    }

    public String getServiceRoleKey() {
        return serviceRoleKey;
    }

    public void setServiceRoleKey(String serviceRoleKey) {
        this.serviceRoleKey = serviceRoleKey;
    }

    public Storage getStorage() {
        return storage;
    }

    public void setStorage(Storage storage) {
        this.storage = storage;
    }

    public boolean isStorageConfigured() {
        return url != null && !url.isBlank()
                && serviceRoleKey != null && !serviceRoleKey.isBlank()
                && storage != null && storage.getBucket() != null && !storage.getBucket().isBlank();
    }

    public static class Storage {
        private String bucket = "parcel-mithra-private";
        private int signedUrlTtlSeconds = 300;

        public String getBucket() {
            return bucket;
        }

        public void setBucket(String bucket) {
            this.bucket = bucket;
        }

        public int getSignedUrlTtlSeconds() {
            return signedUrlTtlSeconds;
        }

        public void setSignedUrlTtlSeconds(int signedUrlTtlSeconds) {
            this.signedUrlTtlSeconds = signedUrlTtlSeconds;
        }
    }
}
