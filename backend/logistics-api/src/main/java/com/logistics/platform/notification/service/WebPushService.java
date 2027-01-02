package com.logistics.platform.notification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.config.AppIntegrationProperties;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import org.apache.http.HttpResponse;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.security.Security;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * VAPID-authenticated Web Push subscription & delivery service.
 * Strictly scopes all subscription operations to the authenticated {@code user_id},
 * never exposes {@code VAPID_PRIVATE_KEY}, and redacts OTP/PIN digits from push payloads.
 */
@Service
public class WebPushService {

    private static final Logger log = LoggerFactory.getLogger(WebPushService.class);
    private static final Duration DEDUPE_WINDOW = Duration.ofSeconds(15);
    private static final int MAX_DEDUPE_CACHE_SIZE = 512;
    private static final Pattern OTP_SENSITIVE_PATTERN = Pattern.compile(
            "(?i)\\b(otp|one[-\\s]?time\\s*(?:code|password|pin)|verification\\s*code|pickup\\s*code|delivery\\s*code|passcode|password|pin)\\b[^0-9\\n]{0,20}\\d{4,8}\\b"
    );
    private static final Pattern JWT_OR_BEARER_PATTERN = Pattern.compile(
            "(?i)(Bearer\\s+[A-Za-z0-9._-]+|eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,})"
    );
    private static final Pattern STANDALONE_CODE_PATTERN = Pattern.compile("(?<![A-Z0-9-])\\d{4,6}(?!-)\\b");

    static {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    @FunctionalInterface
    public interface PushTransport {
        int send(String endpoint, String p256dh, String auth, byte[] payload, String publicKey, String privateKey, String subject)
                throws Exception;
    }

    public record PushSubscriptionInput(String endpoint, String p256dh, String auth, String userAgent) {
    }

    public record VapidPublicKeyDto(boolean configured, String publicKey) {
    }

    public record PushStatusDto(boolean configured, boolean subscribed, boolean pushEnabled, int subscriptionCount) {
    }

    public record PushPayload(
            String title,
            String body,
            String icon,
            String badge,
            String tag,
            String url,
            UUID bookingId,
            String bookingNumber,
            String category
    ) {
    }

    private final JdbcTemplate jdbc;
    private final AppIntegrationProperties properties;
    private final ObjectMapper objectMapper;
    private final PushTransport transport;
    private final ConcurrentHashMap<String, Instant> recentDeliveries = new ConcurrentHashMap<>();

    @Autowired
    public WebPushService(
            ObjectProvider<DataSource> dataSourceProvider,
            AppIntegrationProperties properties,
            ObjectMapper objectMapper
    ) {
        this(
                dataSourceProvider.getIfAvailable() != null ? new JdbcTemplate(dataSourceProvider.getIfAvailable()) : null,
                properties,
                objectMapper,
                defaultTransport()
        );
    }

    public WebPushService(
            JdbcTemplate jdbc,
            AppIntegrationProperties properties,
            ObjectMapper objectMapper,
            PushTransport transport
    ) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.transport = transport != null ? transport : defaultTransport();
        CustomerNotificationService.registerPushDispatcher(this::dispatchFromNotification);
    }

    private static PushTransport defaultTransport() {
        return (endpoint, p256dh, auth, payload, publicKey, privateKey, subject) -> {
            PushService service = new PushService(publicKey, privateKey, subject);
            Notification notification = new Notification(endpoint, p256dh, auth, payload);
            HttpResponse response = service.send(notification);
            return response != null && response.getStatusLine() != null
                    ? response.getStatusLine().getStatusCode()
                    : 500;
        };
    }

    public VapidPublicKeyDto getPublicKey() {
        AppIntegrationProperties.WebPush cfg = properties.getIntegrations().getWebPush();
        return new VapidPublicKeyDto(cfg.isConfigured(), cfg.isConfigured() ? cfg.getVapidPublicKey() : "");
    }

    @Transactional(readOnly = true)
    public PushStatusDto getStatus(UUID userId) {
        boolean configured = properties.getIntegrations().getWebPush().isConfigured();
        if (jdbc == null) {
            return new PushStatusDto(configured, false, true, 0);
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT is_active, push_enabled FROM public.push_subscriptions WHERE user_id = ? AND is_active = TRUE",
                userId
        );
        boolean pushEnabled = rows.isEmpty() || rows.stream().anyMatch(r -> Boolean.TRUE.equals(r.get("push_enabled")));
        return new PushStatusDto(configured, !rows.isEmpty(), pushEnabled, rows.size());
    }

    @Transactional
    public PushStatusDto subscribe(UUID userId, PushSubscriptionInput input) {
        requireDatabase();
        if (input == null || isBlank(input.endpoint()) || isBlank(input.p256dh()) || isBlank(input.auth())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PUSH_SUBSCRIPTION",
                    "Push subscription endpoint and encryption keys (p256dh, auth) are required.");
        }
        String trimmedEndpoint = input.endpoint().trim();
        if (!trimmedEndpoint.startsWith("https://")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PUSH_ENDPOINT",
                    "Push subscription endpoint must use HTTPS.");
        }
        String safeUserAgent = input.userAgent() != null && input.userAgent().length() > 255
                ? input.userAgent().substring(0, 255)
                : input.userAgent();

        jdbc.update(
                "INSERT INTO public.push_subscriptions (user_id, endpoint, p256dh, auth, user_agent, is_active, push_enabled) " +
                "VALUES (?, ?, ?, ?, ?, TRUE, TRUE) " +
                "ON CONFLICT (user_id, endpoint) DO UPDATE SET " +
                "p256dh = EXCLUDED.p256dh, auth = EXCLUDED.auth, user_agent = EXCLUDED.user_agent, " +
                "is_active = TRUE, push_enabled = TRUE, updated_at = NOW()",
                userId, trimmedEndpoint, input.p256dh().trim(), input.auth().trim(), safeUserAgent
        );
        return getStatus(userId);
    }

    @Transactional
    public PushStatusDto unsubscribe(UUID userId, String endpoint) {
        requireDatabase();
        if (!isBlank(endpoint)) {
            jdbc.update(
                    "UPDATE public.push_subscriptions SET is_active = FALSE, updated_at = NOW() " +
                    "WHERE user_id = ? AND endpoint = ?",
                    userId, endpoint.trim()
            );
        } else {
            jdbc.update(
                    "UPDATE public.push_subscriptions SET is_active = FALSE, updated_at = NOW() WHERE user_id = ?",
                    userId
            );
        }
        return getStatus(userId);
    }

    @Transactional
    public PushStatusDto updatePreference(UUID userId, boolean pushEnabled) {
        requireDatabase();
        jdbc.update(
                "UPDATE public.push_subscriptions SET push_enabled = ?, updated_at = NOW() WHERE user_id = ?",
                pushEnabled, userId
        );
        return getStatus(userId);
    }

    public void dispatchFromNotification(
            UUID recipientId,
            UUID bookingId,
            String category,
            String title,
            String body
    ) {
        if (recipientId == null || jdbc == null || !properties.getIntegrations().getWebPush().isConfigured()) {
            return;
        }
        String bookingNumber = resolveBookingNumber(bookingId);
        String targetUrl = bookingId != null
                ? "/customer/tracking?bookingId=" + bookingId
                : "/customer/bookings";
        String safeTitle = sanitizeSensitiveText(title, category);
        String safeBody = sanitizeSensitiveText(body, category);
        if (!isBlank(bookingNumber) && !safeBody.contains(bookingNumber)) {
            safeBody = "[" + bookingNumber + "] " + safeBody;
        }
        String tag = (category != null ? category : "UPDATE")
                + ":" + (bookingId != null ? bookingId.toString() : "general")
                + ":" + Integer.toHexString((safeTitle + "|" + safeBody).hashCode());

        sendToUser(recipientId, new PushPayload(
                safeTitle,
                safeBody,
                "/parcel-mithra-logo.png",
                "/favicon-48.png",
                tag,
                targetUrl,
                bookingId,
                bookingNumber,
                category != null ? category : "BOOKING"
        ));
    }

    public int sendToUser(UUID userId, PushPayload payload) {
        AppIntegrationProperties.WebPush cfg = properties.getIntegrations().getWebPush();
        if (userId == null || jdbc == null || !cfg.isConfigured() || payload == null) {
            return 0;
        }

        String dedupeKey = userId + "|" + (payload.tag() != null ? payload.tag() : payload.title());
        Instant now = Instant.now();
        if (recentDeliveries.size() > MAX_DEDUPE_CACHE_SIZE) {
            recentDeliveries.entrySet().removeIf(e -> Duration.between(e.getValue(), now).compareTo(DEDUPE_WINDOW) >= 0);
        }
        Instant previous = recentDeliveries.get(dedupeKey);
        if (previous != null && Duration.between(previous, now).compareTo(DEDUPE_WINDOW) < 0) {
            return 0;
        }
        recentDeliveries.put(dedupeKey, now);

        List<SubscriptionRow> subscriptions = jdbc.query(
                "SELECT id, endpoint, p256dh, auth FROM public.push_subscriptions " +
                "WHERE user_id = ? AND is_active = TRUE AND push_enabled = TRUE",
                (rs, i) -> new SubscriptionRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("endpoint"),
                        rs.getString("p256dh"),
                        rs.getString("auth")
                ),
                userId
        );
        if (subscriptions.isEmpty()) {
            return 0;
        }

        byte[] payloadBytes;
        try {
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("title", sanitizeSensitiveText(payload.title(), payload.category()));
            json.put("body", sanitizeSensitiveText(payload.body(), payload.category()));
            json.put("icon", isBlank(payload.icon()) ? "/parcel-mithra-logo.png" : payload.icon());
            json.put("badge", isBlank(payload.badge()) ? "/favicon-48.png" : payload.badge());
            json.put("tag", payload.tag());
            json.put("url", isBlank(payload.url()) ? "/customer/bookings" : payload.url());
            if (payload.bookingId() != null) {
                json.put("bookingId", payload.bookingId().toString());
            }
            if (!isBlank(payload.bookingNumber())) {
                json.put("bookingNumber", payload.bookingNumber());
            }
            json.put("category", payload.category());
            payloadBytes = objectMapper.writeValueAsBytes(json);
        } catch (Exception ex) {
            log.warn("Failed to serialize Web Push payload: {}", ex.getClass().getSimpleName());
            return 0;
        }

        int delivered = 0;
        for (SubscriptionRow sub : subscriptions) {
            try {
                int status = transport.send(
                        sub.endpoint(),
                        sub.p256dh(),
                        sub.auth(),
                        payloadBytes,
                        cfg.getVapidPublicKey(),
                        cfg.getVapidPrivateKey(),
                        cfg.getVapidSubject()
                );
                if (status >= 200 && status < 300) {
                    delivered++;
                    jdbc.update("UPDATE public.push_subscriptions SET last_notified_at = NOW() WHERE id = ?", sub.id());
                } else if (status == 404 || status == 410) {
                    jdbc.update("UPDATE public.push_subscriptions SET is_active = FALSE, updated_at = NOW() WHERE id = ?", sub.id());
                    log.info("Deactivated expired Web Push subscription (status={})", status);
                } else {
                    log.warn("Web Push delivery returned HTTP {}", status);
                }
            } catch (Exception ex) {
                log.warn("Web Push delivery failed for subscription {}: {}", sub.id(), ex.getClass().getSimpleName());
            }
        }
        return delivered;
    }

    public static String sanitizeSensitiveText(String text, String category) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String sanitized = JWT_OR_BEARER_PATTERN.matcher(text).replaceAll("[redacted-token]");
        sanitized = OTP_SENSITIVE_PATTERN.matcher(sanitized).replaceAll("$1 [protected]");
        if (category != null && (category.toUpperCase().contains("OTP") || category.toUpperCase().contains("AUTH"))) {
            sanitized = STANDALONE_CODE_PATTERN.matcher(sanitized).replaceAll("[protected]");
        }
        return sanitized.trim();
    }

    private String resolveBookingNumber(UUID bookingId) {
        if (bookingId == null || jdbc == null) {
            return null;
        }
        List<String> rows = jdbc.query(
                "SELECT booking_number FROM public.bookings WHERE id = ?",
                (rs, i) -> rs.getString(1),
                bookingId
        );
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private void requireDatabase() {
        if (jdbc == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "DATABASE_UNAVAILABLE",
                    "Push subscriptions require a database connection.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record SubscriptionRow(UUID id, String endpoint, String p256dh, String auth) {
    }
}
