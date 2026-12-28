package com.logistics.platform.storage;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * Private-bucket integration for Supabase Storage (driver KYC, driving licenses,
 * and vehicle registration/compliance documents). Generates short-lived signed URLs
 * using the backend-only service-role key without exposing private objects publicly.
 */
@Service
public class SupabaseStorageService {

    private final SupabaseStorageProperties properties;
    private final RestClient restClient;

    public SupabaseStorageService(SupabaseStorageProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.builder().build();
    }

    public boolean isConfigured() {
        return properties.isStorageConfigured();
    }

    public int getSignedUrlTtlSeconds() {
        return properties.getStorage().getSignedUrlTtlSeconds();
    }

    public String buildDriverDocumentPath(String driverUserId, String docCategory, String fileName) {
        validateSegment(driverUserId, "driverUserId");
        validateSegment(docCategory, "docCategory");
        validateSegment(fileName, "fileName");
        return "drivers/" + driverUserId + "/" + docCategory + "/" + fileName;
    }

    public String buildVehicleDocumentPath(String vehicleId, String docCategory, String fileName) {
        validateSegment(vehicleId, "vehicleId");
        validateSegment(docCategory, "docCategory");
        validateSegment(fileName, "fileName");
        return "vehicles/" + vehicleId + "/" + docCategory + "/" + fileName;
    }

    @SuppressWarnings("unchecked")
    public String createSignedUploadUrl(String objectPath) {
        return createSignedUploadUrl(properties.getStorage().getBucket(), objectPath);
    }

    @SuppressWarnings("unchecked")
    public String createSignedUploadUrl(String bucket, String objectPath) {
        ensureConfigured();
        validateSegment(bucket, "bucket");
        validateObjectPath(objectPath);

        String endpoint = normalizeBaseUrl() + "/storage/v1/object/upload/sign/"
                + bucket + "/" + objectPath;

        Map<String, Object> response = restClient.post()
                .uri(endpoint)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getServiceRoleKey())
                .header("apikey", properties.getServiceRoleKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .retrieve()
                .body(Map.class);

        return extractSignedUrl(response);
    }

    @SuppressWarnings("unchecked")
    public String createSignedDownloadUrl(String objectPath) {
        return createSignedDownloadUrl(properties.getStorage().getBucket(), objectPath);
    }

    @SuppressWarnings("unchecked")
    public String createSignedDownloadUrl(String bucket, String objectPath) {
        ensureConfigured();
        validateSegment(bucket, "bucket");
        validateObjectPath(objectPath);

        String endpoint = normalizeBaseUrl() + "/storage/v1/object/sign/"
                + bucket + "/" + objectPath;

        Map<String, Object> response = restClient.post()
                .uri(endpoint)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getServiceRoleKey())
                .header("apikey", properties.getServiceRoleKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("expiresIn", properties.getStorage().getSignedUrlTtlSeconds()))
                .retrieve()
                .body(Map.class);

        return extractSignedUrl(response);
    }

    private void ensureConfigured() {
        if (!isConfigured()) {
            throw new IllegalStateException(
                    "Supabase Storage is not configured. Set SUPABASE_URL, SUPABASE_SERVICE_ROLE_KEY, and SUPABASE_STORAGE_BUCKET."
            );
        }
    }

    private String normalizeBaseUrl() {
        String base = properties.getUrl().trim();
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    private String extractSignedUrl(Map<String, Object> response) {
        if (response == null) {
            throw new IllegalStateException("Empty response from Supabase Storage.");
        }
        Object signedUrl = response.get("signedURL");
        if (signedUrl == null) {
            signedUrl = response.get("url");
        }
        if (signedUrl == null) {
            throw new IllegalStateException("Signed URL missing in Supabase Storage response.");
        }
        String path = signedUrl.toString();
        return path.startsWith("http") ? path : normalizeBaseUrl() + "/storage/v1" + path;
    }

    private void validateObjectPath(String objectPath) {
        if (objectPath == null || objectPath.isBlank() || objectPath.contains("..") || objectPath.startsWith("/")) {
            throw new IllegalArgumentException("Invalid storage object path.");
        }
    }

    private void validateSegment(String segment, String fieldName) {
        if (segment == null || segment.isBlank() || segment.contains("..") || segment.contains("/") || segment.contains("\\")) {
            throw new IllegalArgumentException("Invalid " + fieldName + " for storage path.");
        }
    }
}
