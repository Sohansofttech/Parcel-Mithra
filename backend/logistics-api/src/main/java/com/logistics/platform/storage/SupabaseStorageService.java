package com.logistics.platform.storage;

import com.logistics.platform.common.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Private-bucket integration for Supabase Storage (driver KYC, driving licenses,
 * and vehicle registration/compliance documents). Generates short-lived signed URLs
 * and streams authorized private objects using backend-only credentials without
 * exposing private objects publicly.
 */
@Service
public class SupabaseStorageService {

    private static final Logger log = LoggerFactory.getLogger(SupabaseStorageService.class);
    private static final int MAX_DOWNLOAD_BYTES = 20 * 1024 * 1024;

    private final SupabaseStorageProperties properties;
    private final RestClient restClient;

    @Autowired
    public SupabaseStorageService(SupabaseStorageProperties properties) {
        this(properties, RestClient.builder().build());
    }

    public SupabaseStorageService(SupabaseStorageProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    public record StoredObjectData(byte[] bytes, String contentType) {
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

    public String createSignedUploadUrl(String objectPath) {
        return createSignedUploadUrl(properties.getStorage().getBucket(), objectPath);
    }

    @SuppressWarnings("unchecked")
    public String createSignedUploadUrl(String bucket, String objectPath) {
        ensureConfigured();
        validateSegment(bucket, "bucket");
        validateObjectPath(objectPath);

        String endpoint = normalizeBaseUrl() + "/storage/v1/object/upload/sign/"
                + encodeSegment(bucket) + "/" + encodeObjectPath(objectPath);

        try {
            Map<String, Object> response = restClient.post()
                    .uri(URI.create(endpoint))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getServiceRoleKey())
                    .header("apikey", properties.getServiceRoleKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of())
                    .retrieve()
                    .body(Map.class);
            return extractSignedUrl(response);
        } catch (RestClientResponseException ex) {
            throw translateStorageException("upload-sign", ex);
        } catch (ResourceAccessException ex) {
            throw translateNetworkException("upload-sign", ex);
        } catch (RestClientException ex) {
            log.warn("Supabase Storage upload-sign failed: {}", ex.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "STORAGE_SERVICE_ERROR",
                    "Unable to generate signed upload URL from private storage.");
        }
    }

    public String createSignedDownloadUrl(String objectPath) {
        return createSignedDownloadUrl(properties.getStorage().getBucket(), objectPath);
    }

    @SuppressWarnings("unchecked")
    public String createSignedDownloadUrl(String bucket, String objectPath) {
        ensureConfigured();
        validateSegment(bucket, "bucket");
        validateObjectPath(objectPath);

        String endpoint = normalizeBaseUrl() + "/storage/v1/object/sign/"
                + encodeSegment(bucket) + "/" + encodeObjectPath(objectPath);

        try {
            Map<String, Object> response = restClient.post()
                    .uri(URI.create(endpoint))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getServiceRoleKey())
                    .header("apikey", properties.getServiceRoleKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expiresIn", properties.getStorage().getSignedUrlTtlSeconds()))
                    .retrieve()
                    .body(Map.class);
            return extractSignedUrl(response);
        } catch (RestClientResponseException ex) {
            throw translateStorageException("download-sign", ex);
        } catch (ResourceAccessException ex) {
            throw translateNetworkException("download-sign", ex);
        } catch (RestClientException ex) {
            log.warn("Supabase Storage download-sign failed: {}", ex.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "STORAGE_SERVICE_ERROR",
                    "Unable to generate signed preview URL from private storage.");
        }
    }

    /**
     * Streams raw bytes for an authorized private storage object using backend credentials.
     * Callers must enforce role and ownership verification before invoking this method.
     */
    public StoredObjectData downloadObject(String bucket, String objectPath) {
        ensureConfigured();
        validateSegment(bucket, "bucket");
        validateObjectPath(objectPath);

        String endpoint = normalizeBaseUrl() + "/storage/v1/object/authenticated/"
                + encodeSegment(bucket) + "/" + encodeObjectPath(objectPath);

        try {
            ResponseEntity<byte[]> response = restClient.get()
                    .uri(URI.create(endpoint))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getServiceRoleKey())
                    .header("apikey", properties.getServiceRoleKey())
                    .retrieve()
                    .toEntity(byte[].class);
            byte[] body = response.getBody();
            if (body == null || body.length == 0) {
                throw new ApiException(HttpStatus.NOT_FOUND, "STORAGE_OBJECT_NOT_FOUND",
                        "Document file is empty or missing in private storage.");
            }
            if (body.length > MAX_DOWNLOAD_BYTES) {
                throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "STORAGE_OBJECT_TOO_LARGE",
                        "Document file exceeds the maximum supported preview size (20 MB).");
            }
            MediaType contentType = response.getHeaders().getContentType();
            String resolvedType = contentType != null ? contentType.toString() : null;
            return new StoredObjectData(body, resolvedType);
        } catch (ApiException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            throw translateStorageException("download-object", ex);
        } catch (ResourceAccessException ex) {
            throw translateNetworkException("download-object", ex);
        } catch (RestClientException ex) {
            log.warn("Supabase Storage download failed: {}", ex.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "STORAGE_SERVICE_ERROR",
                    "Unable to retrieve document file from private storage.");
        }
    }

    private ApiException translateStorageException(String op, RestClientResponseException ex) {
        int status = ex.getStatusCode().value();
        String body = ex.getResponseBodyAsString();
        String lowerBody = body != null ? body.toLowerCase(java.util.Locale.ROOT) : "";
        log.warn("Supabase Storage {} returned HTTP {}", op, status);

        if (status == 404 || (status == 400 && (lowerBody.contains("not_found") || lowerBody.contains("not found")))) {
            return new ApiException(
                    HttpStatus.NOT_FOUND,
                    "STORAGE_OBJECT_NOT_FOUND",
                    "Document file was not found in private storage. It may have been deleted or never uploaded."
            );
        }
        if (status == 401 || status == 403) {
            return new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "STORAGE_AUTH_ERROR",
                    "Private storage rejected the backend request. Verify Supabase Storage credentials."
            );
        }
        return new ApiException(
                HttpStatus.BAD_GATEWAY,
                "STORAGE_SERVICE_ERROR",
                "Private storage service returned an error while accessing the document."
        );
    }

    private ApiException translateNetworkException(String op, ResourceAccessException ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof SocketTimeoutException || current instanceof HttpTimeoutException) {
                log.warn("Supabase Storage {} timed out", op);
                return new ApiException(HttpStatus.GATEWAY_TIMEOUT, "STORAGE_SERVICE_TIMEOUT",
                        "Private storage request timed out. Please retry.");
            }
            current = current.getCause();
        }
        log.warn("Supabase Storage {} network error: {}", op, ex.getClass().getSimpleName());
        return new ApiException(HttpStatus.BAD_GATEWAY, "STORAGE_SERVICE_ERROR",
                "Unable to reach private storage service.");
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
            throw new ApiException(HttpStatus.BAD_GATEWAY, "STORAGE_SERVICE_ERROR",
                    "Empty response from private storage.");
        }
        Object signedUrl = response.get("signedURL");
        if (signedUrl == null) {
            signedUrl = response.get("url");
        }
        if (signedUrl == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "STORAGE_SERVICE_ERROR",
                    "Signed URL missing in private storage response.");
        }
        String path = signedUrl.toString();
        return path.startsWith("http") ? path : normalizeBaseUrl() + "/storage/v1" + path;
    }

    private String encodeObjectPath(String objectPath) {
        String clean = objectPath.startsWith("/") ? objectPath.substring(1) : objectPath;
        return Arrays.stream(clean.split("/"))
                .map(this::encodeSegment)
                .collect(Collectors.joining("/"));
    }

    private String encodeSegment(String segment) {
        return URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private void validateObjectPath(String objectPath) {
        if (objectPath == null || objectPath.isBlank() || objectPath.contains("..") || objectPath.startsWith("/") || objectPath.contains("\\")) {
            throw new IllegalArgumentException("Invalid storage object path.");
        }
    }

    private void validateSegment(String segment, String fieldName) {
        if (segment == null || segment.isBlank() || segment.contains("..") || segment.contains("/") || segment.contains("\\")) {
            throw new IllegalArgumentException("Invalid " + fieldName + " for storage path.");
        }
    }
}
