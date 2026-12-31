package com.logistics.platform.auth.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.config.AppIntegrationProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Verifies Google reCAPTCHA v3 tokens server-side against Google's siteverify API.
 * Never reuses Google OAuth secrets; fails closed in production or when configured.
 */
@Service
public class RecaptchaService {

    private static final Logger log = LoggerFactory.getLogger(RecaptchaService.class);
    private static final java.util.Set<String> SAFE_GOOGLE_ERROR_CODES = java.util.Set.of(
            "missing-input-secret",
            "invalid-input-secret",
            "missing-input-response",
            "invalid-input-response",
            "timeout-or-duplicate",
            "bad-request"
    );

    private final AppIntegrationProperties properties;
    private final ObjectMapper objectMapper;
    private final Environment environment;
    private final HttpClient httpClient;

    @Autowired
    public RecaptchaService(
            AppIntegrationProperties properties,
            ObjectMapper objectMapper,
            Environment environment
    ) {
        this(properties, objectMapper, environment, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build());
    }

    public RecaptchaService(
            AppIntegrationProperties properties,
            ObjectMapper objectMapper,
            Environment environment,
            HttpClient httpClient
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.environment = environment;
        this.httpClient = httpClient;
    }

    public record RecaptchaResult(boolean verified, Double score, String action) {
    }

    public RecaptchaResult verify(String token, String expectedAction, String remoteIp) {
        AppIntegrationProperties.Recaptcha config = properties.getIntegrations().getRecaptcha();
        boolean isProd = environment.acceptsProfiles(Profiles.of("prod"));
        int tokenLength = token == null ? 0 : token.length();
        log.info("reCAPTCHA verification started: tokenPresent={}, tokenLength={}, action={}",
                token != null && !token.isBlank(), tokenLength, safeLogValue(expectedAction));

        if (!config.isServerConfigured()) {
            if (isProd) {
                log.error("GOOGLE_RECAPTCHA_SECRET_KEY is missing in production; rejecting OTP request.");
                throw new ApiException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "RECAPTCHA_NOT_CONFIGURED",
                        "Security verification is temporarily unavailable. Contact support."
                );
            }
            log.warn("reCAPTCHA secret key is not configured (non-production); skipping CAPTCHA check.");
            return new RecaptchaResult(false, null, expectedAction);
        }

        if (token == null || token.isBlank()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "RECAPTCHA_TOKEN_MISSING",
                    "Security verification token is required. Please refresh and try again."
            );
        }

        long siteverifyStartedAt = System.nanoTime();
        try {
            StringBuilder body = new StringBuilder();
            body.append("secret=").append(urlEncode(config.getSecretKey()));
            // Preserve Google's opaque token exactly; only URL-encode it for form transport.
            body.append("&response=").append(urlEncode(token));
            if (remoteIp != null && !remoteIp.isBlank()) {
                body.append("&remoteip=").append(urlEncode(remoteIp));
            }

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(config.getVerifyUrl()))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            long siteverifyDurationMs = Duration.ofNanos(System.nanoTime() - siteverifyStartedAt).toMillis();
            log.info("reCAPTCHA siteverify completed: httpStatus={}, durationMs={}",
                    response.statusCode(), siteverifyDurationMs);
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("reCAPTCHA siteverify returned HTTP {}", response.statusCode());
                throw new ApiException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "RECAPTCHA_SERVICE_ERROR",
                        "Unable to verify security check right now. Please try again."
                );
            }

            JsonNode root = objectMapper.readTree(response.body());
            boolean success = root.path("success").asBoolean(false);
            if (!success) {
                java.util.List<String> errorCodes = safeGoogleErrorCodes(root.path("error-codes"));
                log.warn("reCAPTCHA siteverify rejected request: errorCodes={}", errorCodes);
                if (errorCodes.contains("missing-input-secret") || errorCodes.contains("invalid-input-secret")) {
                    throw new ApiException(
                            HttpStatus.SERVICE_UNAVAILABLE,
                            "RECAPTCHA_SECRET_INVALID",
                            "Security verification is temporarily unavailable. Contact support."
                    );
                }
                if (errorCodes.contains("missing-input-response")
                        || errorCodes.contains("invalid-input-response")
                        || errorCodes.contains("timeout-or-duplicate")) {
                    throw new ApiException(
                            HttpStatus.FORBIDDEN,
                            "RECAPTCHA_TOKEN_INVALID",
                            "Google rejected or expired the security token. Request a fresh token and try again."
                    );
                }
                if (errorCodes.contains("bad-request")) {
                    throw new ApiException(
                            HttpStatus.SERVICE_UNAVAILABLE,
                            "RECAPTCHA_SERVICE_ERROR",
                            "Unable to verify security check right now. Please try again."
                    );
                }
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "RECAPTCHA_FAILED",
                        "Security verification failed. Please refresh the page and try again."
                );
            }
            if (!root.path("score").isNumber()) {
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "RECAPTCHA_SCORE_MISSING",
                        "Security verification could not be validated. Please refresh and try again."
                );
            }
            double score = root.path("score").asDouble();
            String action = root.path("action").asText("");

            if (expectedAction != null && !expectedAction.isBlank() && !expectedAction.equals(action)) {
                log.warn("reCAPTCHA action mismatch: hostname={}, action={}, score={}",
                        safeLogValue(root.path("hostname").asText("")), safeLogValue(action), score);
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "RECAPTCHA_ACTION_MISMATCH",
                        "Security verification action mismatch. Please try again."
                );
            }

            if (score < config.getMinScore()) {
                log.info("reCAPTCHA low score rejected: hostname={}, action={}, score={}",
                        safeLogValue(root.path("hostname").asText("")), safeLogValue(action), score);
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "RECAPTCHA_LOW_SCORE",
                        "Automated request detected. Please try again shortly."
                );
            }

            // 6. Validate hostname from Google's siteverify response (never trust client-supplied host).
            String hostname = root.path("hostname").asText("");
            String normalizedHostname = config.normalizeHostname(hostname);

            if (normalizedHostname.isBlank()) {
                log.info("reCAPTCHA response missing hostname: action={}, score={}", safeLogValue(action), score);
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "RECAPTCHA_HOSTNAME_MISSING",
                        "Security verification hostname is missing. Please refresh the page and try again."
                );
            }

            // Production must fail closed when the hostname allowlist is missing or invalid.
            if (isProd && !config.isAllowedHostnamesConfigured()) {
                log.error("reCAPTCHA hostname allowlist is missing in production; rejecting OTP request.");
                throw new ApiException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "RECAPTCHA_HOSTNAME_ALLOWLIST_NOT_CONFIGURED",
                        "Security verification is temporarily unavailable. Contact support."
                );
            }

            // localhost is development-only; never allowed in production even if listed.
            boolean isLocalhost = normalizedHostname.equals("localhost");
            if (isLocalhost && isProd) {
                log.warn("reCAPTCHA hostname not allowed: localhost in production");
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "RECAPTCHA_HOSTNAME_NOT_ALLOWED",
                        "Security verification host mismatch. Please refresh the page and try again."
                );
            }
            if (!isLocalhost && !config.isAllowedHostname(normalizedHostname)) {
                log.warn("reCAPTCHA hostname not allowed: hostname={}, action={}, score={}",
                        safeLogValue(normalizedHostname), safeLogValue(action), score);
                throw new ApiException(
                        HttpStatus.FORBIDDEN,
                        "RECAPTCHA_HOSTNAME_NOT_ALLOWED",
                        "Security verification host mismatch. Please refresh the page and try again."
                );
            }

            return new RecaptchaResult(true, score, action);
        } catch (ApiException ex) {
            throw ex;
        } catch (HttpTimeoutException ex) {
            log.warn("reCAPTCHA siteverify timed out: durationMs={}",
                    Duration.ofNanos(System.nanoTime() - siteverifyStartedAt).toMillis());
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "RECAPTCHA_TIMEOUT",
                    "Security verification timed out. Please try again."
            );
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("reCAPTCHA siteverify interrupted: durationMs={}",
                    Duration.ofNanos(System.nanoTime() - siteverifyStartedAt).toMillis());
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "RECAPTCHA_TIMEOUT",
                    "Security verification timed out. Please try again."
            );
        } catch (IOException | RuntimeException ex) {
            // Exception messages may include request or provider details; log only a fixed category.
            log.warn("reCAPTCHA siteverify failed due to a transport or response error: durationMs={}",
                    Duration.ofNanos(System.nanoTime() - siteverifyStartedAt).toMillis());
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "RECAPTCHA_SERVICE_ERROR",
                    "Unable to verify security check right now. Please try again."
            );
        }
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static java.util.List<String> safeGoogleErrorCodes(JsonNode codes) {
        if (!codes.isArray()) {
            return java.util.List.of();
        }
        java.util.List<String> safe = new java.util.ArrayList<>();
        for (JsonNode code : codes) {
            String value = code.asText("");
            if (SAFE_GOOGLE_ERROR_CODES.contains(value)) {
                safe.add(value);
            }
        }
        return java.util.List.copyOf(safe);
    }

    private static String safeLogValue(String value) {
        if (value == null || !value.matches("[A-Za-z0-9._:-]{1,128}")) {
            return "unavailable";
        }
        return value;
    }
}
