package com.logistics.platform.auth.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.auth.util.PhoneNumberUtils;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.config.AppIntegrationProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Official Fast2SMS Smart OTP HTTP client.
 *
 * <p>Verified endpoints ({@code docs.fast2sms.com}):
 * <ul>
 *   <li>Send OTP: {@code POST {baseUrl}/dev/otp/send} with header {@code authorization: <API_KEY>} (no Bearer prefix)
 *       and JSON body {@code {mobile, otp_id, otp_length, otp_expiry}}</li>
 *   <li>Verify OTP: {@code POST {baseUrl}/dev/otp/verify} with header {@code authorization: <API_KEY>}
 *       and JSON body {@code {mobile, otp}} (do not include {@code otp_id})</li>
 * </ul>
 * Never logs API keys, template IDs, raw mobile numbers, response bodies, or OTP codes.</p>
 */
@Service
public class Fast2SmsClient {

    private static final Logger log = LoggerFactory.getLogger(Fast2SmsClient.class);

    private final AppIntegrationProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Autowired
    public Fast2SmsClient(AppIntegrationProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .build());
    }

    public Fast2SmsClient(AppIntegrationProperties properties, ObjectMapper objectMapper, HttpClient httpClient) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    public boolean isConfigured() {
        return properties.getIntegrations().getFast2sms().isConfigured();
    }

    public record SendResult(String providerRef) {
    }

    public SendResult sendSmartOtp(String tenDigitPhone, int otpLength, int expiryMinutes) {
        AppIntegrationProperties.Fast2Sms cfg = properties.getIntegrations().getFast2sms();
        if (!cfg.isApiKeyConfigured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "OTP_PROVIDER_NOT_CONFIGURED",
                    "SMS OTP delivery is not configured. Set FAST2SMS_API_KEY on the server."
            );
        }
        if (!cfg.hasOtpTemplateId()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "OTP_TEMPLATE_ID_MISSING",
                    "Smart OTP template ID is missing. Set FAST2SMS_OTP_TEMPLATE_ID (or FAST2SMS_OTP_ID) on the server."
            );
        }
        if (!cfg.hasValidOtpTemplateId()) {
            log.warn("Configured Fast2SMS Smart OTP template ID failed format validation (must be a single alphanumeric ID token without spaces).");
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "OTP_TEMPLATE_ID_INVALID",
                    "Configured FAST2SMS_OTP_TEMPLATE_ID / FAST2SMS_OTP_ID is not a valid Smart OTP template ID. Use the unique otp_id from the Fast2SMS Smart OTP panel (not a label or WhatsApp message ID)."
            );
        }

        int safeLength = Math.max(4, Math.min(10, otpLength));
        int safeExpiry = Math.max(1, Math.min(10080, expiryMinutes));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("mobile", tenDigitPhone);
        payload.put("otp_id", cfg.getOtpTemplateId());
        payload.put("otp_length", safeLength);
        payload.put("otp_expiry", safeExpiry);

        try {
            String json = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(cfg.getBaseUrl() + "/dev/otp/send"))
                    .timeout(Duration.ofSeconds(cfg.getTimeoutSeconds()))
                    .header("authorization", cfg.getApiKey())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 401 || response.statusCode() == 403) {
                log.error("Fast2SMS Smart OTP send returned HTTP {} (check FAST2SMS_API_KEY and account permissions).",
                        response.statusCode());
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY,
                        "OTP_PROVIDER_AUTH_ERROR",
                        "SMS OTP provider authentication failed."
                );
            }

            JsonNode root = safeParse(response.body());
            boolean ok = response.statusCode() >= 200
                    && response.statusCode() < 300
                    && root.path("return").asBoolean(false);

            if (!ok) {
                log.warn("Fast2SMS Smart OTP send failed for {} (status={})",
                        PhoneNumberUtils.maskPhone(tenDigitPhone), response.statusCode());
                throw new ApiException(
                        HttpStatus.BAD_GATEWAY,
                        "OTP_SEND_FAILED",
                        "Unable to send OTP via SMS right now. Please try again shortly."
                );
            }

            String requestId = root.path("request_id").asText(null);
            log.info("Fast2SMS Smart OTP dispatched to {} (hasRequestId={})",
                    PhoneNumberUtils.maskPhone(tenDigitPhone), requestId != null && !requestId.isBlank());
            return new SendResult(requestId);
        } catch (ApiException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "OTP_PROVIDER_TIMEOUT", "SMS provider timed out.");
        } catch (IOException | RuntimeException ex) {
            log.warn("Fast2SMS Smart OTP send error ({})", ex.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "OTP_SEND_FAILED", "Unable to reach SMS OTP provider.");
        }
    }

    public boolean verifySmartOtp(String tenDigitPhone, String otp) {
        AppIntegrationProperties.Fast2Sms cfg = properties.getIntegrations().getFast2sms();
        if (!cfg.isApiKeyConfigured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "OTP_PROVIDER_NOT_CONFIGURED",
                    "SMS OTP verification is not configured on the server."
            );
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("mobile", tenDigitPhone);
        payload.put("otp", otp);

        try {
            String json = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(cfg.getBaseUrl() + "/dev/otp/verify"))
                    .timeout(Duration.ofSeconds(cfg.getTimeoutSeconds()))
                    .header("authorization", cfg.getApiKey())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 401 || response.statusCode() == 403) {
                log.error("Fast2SMS Smart OTP verify returned HTTP {} (check FAST2SMS_API_KEY).", response.statusCode());
                throw new ApiException(HttpStatus.BAD_GATEWAY, "OTP_PROVIDER_AUTH_ERROR", "OTP service authentication failed.");
            }
            if (response.statusCode() >= 500) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "OTP_VERIFY_ERROR", "OTP service temporarily unavailable.");
            }
            JsonNode root = safeParse(response.body());
            return response.statusCode() >= 200
                    && response.statusCode() < 300
                    && root.path("return").asBoolean(false);
        } catch (ApiException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "OTP_PROVIDER_TIMEOUT", "SMS verification timed out.");
        } catch (IOException | RuntimeException ex) {
            log.warn("Fast2SMS Smart OTP verify error ({})", ex.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "OTP_VERIFY_ERROR", "Unable to verify OTP with SMS provider.");
        }
    }

    private JsonNode safeParse(String body) {
        if (body == null || body.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            return objectMapper.readTree(body);
        } catch (IOException ex) {
            return objectMapper.createObjectNode();
        }
    }
}
