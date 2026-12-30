package com.logistics.platform.auth.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.config.AppIntegrationProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side Supabase GoTrue Admin API client used to provision an {@code auth.users}
 * record on first verified mobile OTP sign-in (since {@code public.profiles.id} references
 * {@code auth.users.id}). Never exposes {@code SUPABASE_SERVICE_ROLE_KEY} to clients.
 */
@Service
public class SupabaseAuthAdminClient {

    private static final Logger log = LoggerFactory.getLogger(SupabaseAuthAdminClient.class);

    private final AppIntegrationProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Autowired
    public SupabaseAuthAdminClient(AppIntegrationProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .build());
    }

    SupabaseAuthAdminClient(
            AppIntegrationProperties properties,
            ObjectMapper objectMapper,
            HttpClient httpClient
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    public boolean isConfigured() {
        return properties.getSupabase().isAdminApiConfigured();
    }

    public UUID createConfirmedPhoneUser(String phoneE164, String fullName) {
        AppIntegrationProperties.Supabase cfg = properties.getSupabase();
        if (!cfg.isAdminApiConfigured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "SUPABASE_ADMIN_NOT_CONFIGURED",
                    "Account provisioning is not configured (missing SUPABASE_URL or SUPABASE_SERVICE_ROLE_KEY)."
            );
        }

        Map<String, Object> payload = Map.of(
                "phone", phoneE164,
                "phone_confirm", true,
                "user_metadata", Map.of("full_name", (fullName != null && !fullName.isBlank()) ? fullName.trim() : "Parcel Mithra User"),
                "app_metadata", Map.of("role", "CUSTOMER", "provider", "mobile_otp")
        );

        try {
            String json = objectMapper.writeValueAsString(payload);
            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(cfg.getUrl() + "/auth/v1/admin/users"))
                    .timeout(Duration.ofSeconds(10))
                    .header("apikey", cfg.getServiceRoleKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json));
            if (!isNewSecretApiKey(cfg.getServiceRoleKey())) {
                requestBuilder.header("Authorization", "Bearer " + cfg.getServiceRoleKey());
            }
            HttpRequest request = requestBuilder.build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(response.body());
                String id = root.path("id").asText("");
                if (!id.isBlank()) {
                    return UUID.fromString(id);
                }
            }
            if (response.statusCode() == 422 || response.statusCode() == 409) {
                UUID existing = findUserIdByPhone(phoneE164);
                if (existing != null) {
                    return existing;
                }
            }
            log.warn("Supabase Admin create user returned HTTP {}", response.statusCode());
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "USER_PROVISION_FAILED",
                    "Unable to provision user account. Please try again."
            );
        } catch (ApiException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "AUTH_ADMIN_TIMEOUT", "Account provisioning timed out.");
        } catch (IOException | RuntimeException ex) {
            log.warn("Supabase Admin create user failed: {}", ex.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "USER_PROVISION_FAILED", "Unable to provision user account.");
        }
    }

    public UUID findUserIdByPhone(String phoneE164) {
        AppIntegrationProperties.Supabase cfg = properties.getSupabase();
        if (!cfg.isAdminApiConfigured()) {
            return null;
        }
        String digits = phoneE164.replaceAll("\\D", "");
        String lastTen = digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
        try {
            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(cfg.getUrl() + "/auth/v1/admin/users?page=1&per_page=1000"))
                    .timeout(Duration.ofSeconds(10))
                    .header("apikey", cfg.getServiceRoleKey())
                    .GET();
            if (!isNewSecretApiKey(cfg.getServiceRoleKey())) {
                requestBuilder.header("Authorization", "Bearer " + cfg.getServiceRoleKey());
            }
            HttpRequest request = requestBuilder.build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return null;
            }
            JsonNode users = objectMapper.readTree(response.body()).path("users");
            if (users.isArray()) {
                for (JsonNode u : users) {
                    String uPhone = u.path("phone").asText("").replaceAll("\\D", "");
                    if (uPhone.endsWith(lastTen)) {
                        String id = u.path("id").asText("");
                        if (!id.isBlank()) {
                            return UUID.fromString(id);
                        }
                    }
                }
            }
            return null;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private static boolean isNewSecretApiKey(String key) {
        return key != null && key.startsWith("sb_secret_");
    }
}
