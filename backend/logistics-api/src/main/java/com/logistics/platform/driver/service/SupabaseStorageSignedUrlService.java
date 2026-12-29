package com.logistics.platform.driver.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.config.SupabaseStorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.Map;

/**
 * Requests signed upload URLs from Supabase Storage via {@link RestClient}.
 * Fails closed with {@code 503 STORAGE_NOT_CONFIGURED} when server credentials are blank.
 */
@Service
public class SupabaseStorageSignedUrlService implements StorageSignedUrlService {

    private static final Logger log = LoggerFactory.getLogger(SupabaseStorageSignedUrlService.class);

    private final RestClient restClient;
    private final SupabaseStorageProperties properties;

    @Autowired
    public SupabaseStorageSignedUrlService(
            RestClient.Builder restClientBuilder,
            SupabaseStorageProperties properties
    ) {
        this(buildRestClient(restClientBuilder, properties), properties);
    }

    public SupabaseStorageSignedUrlService(
            RestClient restClient,
            SupabaseStorageProperties properties
    ) {
        this.restClient = restClient;
        this.properties = properties;
    }

    private static RestClient buildRestClient(
            RestClient.Builder restClientBuilder,
            SupabaseStorageProperties properties
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Math.max(100, properties.getConnectTimeoutMs()));
        requestFactory.setReadTimeout(Math.max(100, properties.getReadTimeoutMs()));
        return restClientBuilder
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public SignedUploadUrl createSignedUploadUrl(String bucket, String objectPath, String contentType) {
        if (!properties.isConfigured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "STORAGE_NOT_CONFIGURED",
                    "Supabase Storage is not configured on this server. Set SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY."
            );
        }

        String baseUrl = trimTrailingSlashes(properties.getProjectUrl());
        String cleanPath = stripLeadingSlashes(objectPath);
        String signEndpoint = baseUrl + "/storage/v1/object/upload/sign/" + bucket + "/" + cleanPath;
        int ttl = properties.getSignedUrlTtlSeconds() > 0 ? properties.getSignedUrlTtlSeconds() : 300;

        SupabaseSignUploadResponse response;
        try {
            response = restClient.post()
                    .uri(signEndpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + properties.getServiceRoleKey())
                    .header("apikey", properties.getServiceRoleKey())
                    .header("x-upsert", "true")
                    .body(Map.of("expiresIn", ttl))
                    .retrieve()
                    .body(SupabaseSignUploadResponse.class);
        } catch (RestClientResponseException ex) {
            log.warn("Supabase Storage upload-sign API returned HTTP {}", ex.getStatusCode().value());
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "STORAGE_SERVICE_ERROR",
                    "Unable to generate signed upload URL from Supabase Storage."
            );
        } catch (ResourceAccessException ex) {
            if (isTimeout(ex)) {
                log.warn("Supabase Storage upload-sign request timed out");
                throw new ApiException(
                        HttpStatus.GATEWAY_TIMEOUT,
                        "STORAGE_SERVICE_TIMEOUT",
                        "Signed upload URL generation timed out."
                );
            }
            log.warn("Supabase Storage network failure: {}", ex.getClass().getSimpleName());
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "STORAGE_SERVICE_ERROR",
                    "Unable to reach Supabase Storage service."
            );
        } catch (RestClientException ex) {
            log.warn("Supabase Storage client failure: {}", ex.getClass().getSimpleName());
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "STORAGE_SERVICE_ERROR",
                    "Unable to process Supabase Storage signed URL response."
            );
        }

        if (response == null || response.url() == null || response.url().isBlank()) {
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "STORAGE_SERVICE_ERROR",
                    "Supabase Storage returned an empty signed upload URL."
            );
        }

        String resolvedUrl = resolveUploadUrl(baseUrl, response.url().trim());
        String token = response.token();
        return new SignedUploadUrl(resolvedUrl, token, bucket, cleanPath, ttl);
    }

    private static String resolveUploadUrl(String baseUrl, String returnedUrl) {
        if (returnedUrl.startsWith("http://") || returnedUrl.startsWith("https://")) {
            return returnedUrl;
        }
        if (returnedUrl.startsWith("/storage/v1/")) {
            return baseUrl + returnedUrl;
        }
        if (returnedUrl.startsWith("/")) {
            return baseUrl + "/storage/v1" + returnedUrl;
        }
        return baseUrl + "/storage/v1/" + returnedUrl;
    }

    private static String trimTrailingSlashes(String value) {
        String result = value.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private static String stripLeadingSlashes(String value) {
        String result = value == null ? "" : value.trim();
        while (result.startsWith("/")) {
            result = result.substring(1);
        }
        return result;
    }

    private static boolean isTimeout(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof SocketTimeoutException || current instanceof HttpTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private record SupabaseSignUploadResponse(String url, String token) {
    }
}
