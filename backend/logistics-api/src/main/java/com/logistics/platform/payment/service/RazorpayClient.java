package com.logistics.platform.payment.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.auth.util.CryptoUtils;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.config.AppIntegrationProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

/**
 * Razorpay REST API client (TEST mode enforced by default).
 * Secret keys and webhook secrets remain strictly server-side.
 */
@Service
public class RazorpayClient {

    private static final Logger log = LoggerFactory.getLogger(RazorpayClient.class);

    private final AppIntegrationProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public RazorpayClient(AppIntegrationProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .build();
    }

    public record RazorpayOrderResult(String orderId, long amountPaise, String currency, String status) {
    }

    public record RazorpayRefundResult(String refundId, String status) {
    }

    public String getPublicKeyId() {
        ensureSafeConfiguration();
        return properties.getIntegrations().getRazorpay().getKeyId();
    }

    public String getMode() {
        return properties.getIntegrations().getRazorpay().getMode();
    }

    public RazorpayOrderResult createOrder(BigDecimal amountInr, String receipt, Map<String, String> notes) {
        ensureSafeConfiguration();
        AppIntegrationProperties.Razorpay cfg = properties.getIntegrations().getRazorpay();
        long amountPaise = amountInr.multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();

        Map<String, Object> body = Map.of(
                "amount", amountPaise,
                "currency", "INR",
                "receipt", receipt,
                "notes", notes != null ? notes : Map.of()
        );

        try {
            String json = objectMapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(cfg.getApiBaseUrl() + "/v1/orders"))
                    .timeout(Duration.ofSeconds(12))
                    .header("Authorization", basicAuth(cfg.getKeyId(), cfg.getKeySecret()))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                logSanitizedFailure("create order", response.statusCode(), response.body());
                throw new ApiException(HttpStatus.BAD_GATEWAY, "RAZORPAY_ORDER_FAILED",
                        "Unable to create payment order right now. Please try again.");
            }
            JsonNode root = objectMapper.readTree(response.body());
            return new RazorpayOrderResult(
                    root.path("id").asText(),
                    root.path("amount").asLong(amountPaise),
                    root.path("currency").asText("INR"),
                    root.path("status").asText("created")
            );
        } catch (ApiException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "RAZORPAY_TIMEOUT", "Payment provider timed out.");
        } catch (IOException | RuntimeException ex) {
            log.warn("Razorpay create order error: {}", ex.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "RAZORPAY_ERROR", "Unable to reach payment provider.");
        }
    }

    public RazorpayRefundResult createRefund(String paymentId, BigDecimal amountInr, String reason) {
        ensureSafeConfiguration();
        AppIntegrationProperties.Razorpay cfg = properties.getIntegrations().getRazorpay();
        long amountPaise = amountInr.multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();

        Map<String, Object> body = Map.of(
                "amount", amountPaise,
                "notes", Map.of("reason", reason != null ? reason : "Admin initiated refund")
        );

        try {
            String json = objectMapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(cfg.getApiBaseUrl() + "/v1/payments/" + paymentId + "/refund"))
                    .timeout(Duration.ofSeconds(12))
                    .header("Authorization", basicAuth(cfg.getKeyId(), cfg.getKeySecret()))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Razorpay refund failed (status={})", response.statusCode());
                throw new ApiException(HttpStatus.BAD_GATEWAY, "RAZORPAY_REFUND_FAILED",
                        "Unable to process refund with Razorpay.");
            }
            JsonNode root = objectMapper.readTree(response.body());
            return new RazorpayRefundResult(root.path("id").asText(), root.path("status").asText("processed"));
        } catch (ApiException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "RAZORPAY_TIMEOUT", "Refund request timed out.");
        } catch (IOException | RuntimeException ex) {
            log.warn("Razorpay refund error: {}", ex.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "RAZORPAY_ERROR", "Unable to reach Razorpay.");
        }
    }

    public boolean verifyPaymentSignature(String orderId, String paymentId, String signature) {
        String secret = properties.getIntegrations().getRazorpay().getKeySecret();
        if (secret == null || secret.isBlank() || orderId == null || paymentId == null || signature == null) {
            return false;
        }
        String expected = CryptoUtils.hmacSha256Hex(orderId + "|" + paymentId, secret);
        return CryptoUtils.constantTimeEquals(expected, signature.trim());
    }

    public boolean verifyWebhookSignature(String rawBody, String signatureHeader) {
        String webhookSecret = properties.getIntegrations().getRazorpay().getWebhookSecret();
        if (webhookSecret == null || webhookSecret.isBlank() || rawBody == null || signatureHeader == null) {
            return false;
        }
        String expected = CryptoUtils.hmacSha256Hex(rawBody, webhookSecret);
        return CryptoUtils.constantTimeEquals(expected, signatureHeader.trim());
    }

    private void ensureSafeConfiguration() {
        AppIntegrationProperties.Razorpay cfg = properties.getIntegrations().getRazorpay();
        if (!cfg.isConfigured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "RAZORPAY_NOT_CONFIGURED",
                    "Razorpay test credentials (RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET) are not configured on the server."
            );
        }
        if (!cfg.isTestKeyAllowed()) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "RAZORPAY_LIVE_BLOCKED",
                    "Live Razorpay keys are blocked until explicit live approval (RAZORPAY_LIVE_APPROVED=true)."
            );
        }
    }

    private static String basicAuth(String user, String password) {
        String token = Base64.getEncoder().encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
        return "Basic " + token;
    }

    private void logSanitizedFailure(String operation, int statusCode, String responseBody) {
        String errorCode = "";
        String description = "";
        if (responseBody != null && !responseBody.isBlank()) {
            try {
                JsonNode errorNode = objectMapper.readTree(responseBody).path("error");
                errorCode = errorNode.path("code").asText("");
                description = errorNode.path("description").asText("");
            } catch (IOException ignored) {
                // Non-JSON error body; keep sanitized fields empty.
            }
        }
        log.warn("Razorpay {} failed (status={}, errorCode={}, description={})",
                operation,
                statusCode,
                errorCode.isBlank() ? "UNKNOWN" : errorCode,
                description.isBlank() ? "none" : description);
    }
}
