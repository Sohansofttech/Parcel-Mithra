package com.logistics.platform.driver.service;

/**
 * Generates short-lived signed upload URLs for private Supabase Storage buckets.
 */
public interface StorageSignedUrlService {

    SignedUploadUrl createSignedUploadUrl(String bucket, String objectPath, String contentType);

    record SignedUploadUrl(
            String uploadUrl,
            String token,
            String bucket,
            String path,
            int expiresInSeconds
    ) {
    }
}
