package com.logistics.platform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.config.AppIntegrationProperties;
import com.logistics.platform.notification.service.WebPushService;
import com.logistics.platform.notification.service.WebPushService.PushPayload;
import com.logistics.platform.notification.service.WebPushService.PushSubscriptionInput;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WebPushServiceTest {

    private static AppIntegrationProperties configuredProps() {
        AppIntegrationProperties props = new AppIntegrationProperties();
        props.getIntegrations().getWebPush().setVapidPublicKey("BPublicTestKey123");
        props.getIntegrations().getWebPush().setVapidPrivateKey("PrivateSecretShouldNeverLeak");
        props.getIntegrations().getWebPush().setVapidSubject("mailto:support@parcelmithra.in");
        return props;
    }

    @Test
    void publicKeyDtoNeverExposesPrivateKey() {
        WebPushService service = new WebPushService(null, configuredProps(), new ObjectMapper(), null);
        var dto = service.getPublicKey();
        assertTrue(dto.configured());
        assertEquals("BPublicTestKey123", dto.publicKey());
        assertFalse(dto.toString().contains("PrivateSecretShouldNeverLeak"));
    }

    @Test
    void subscribeRejectsNonHttpsEndpointAndScopesToUserId() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        WebPushService service = new WebPushService(jdbc, configuredProps(), new ObjectMapper(), null);
        UUID userId = UUID.randomUUID();

        assertThrows(ApiException.class, () -> service.subscribe(
                userId,
                new PushSubscriptionInput("http://insecure.example/push", "p256dh-1", "auth-1", "Chrome")
        ));

        when(jdbc.queryForList(anyString(), eq(userId))).thenReturn(List.of());
        service.subscribe(
                userId,
                new PushSubscriptionInput("https://fcm.googleapis.com/fcm/send/abc", "p256dh-1", "auth-1", "Chrome")
        );
        verify(jdbc).update(anyString(), eq(userId), eq("https://fcm.googleapis.com/fcm/send/abc"),
                eq("p256dh-1"), eq("auth-1"), eq("Chrome"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendToUserSanitizesOtpDigitsDeduplicatesAndDeactivatesExpiredEndpoints() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ObjectMapper mapper = new ObjectMapper();
        UUID userA = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        List<String> sentPayloads = new ArrayList<>();
        WebPushService.PushTransport transport = (endpoint, p256dh, auth, payload, pub, priv, subj) -> {
            sentPayloads.add(new String(payload, StandardCharsets.UTF_8));
            return endpoint.contains("expired") ? 410 : 201;
        };

        WebPushService service = new WebPushService(jdbc, configuredProps(), mapper, transport);

        UUID subActive = UUID.randomUUID();
        UUID subExpired = UUID.randomUUID();
        when(jdbc.query(anyString(), any(RowMapper.class), eq(userA))).thenAnswer(inv -> {
            RowMapper<Object> rm = inv.getArgument(1);
            var rs1 = mock(java.sql.ResultSet.class);
            when(rs1.getObject("id", UUID.class)).thenReturn(subActive);
            when(rs1.getString("endpoint")).thenReturn("https://push.example/active");
            when(rs1.getString("p256dh")).thenReturn("k1");
            when(rs1.getString("auth")).thenReturn("a1");

            var rs2 = mock(java.sql.ResultSet.class);
            when(rs2.getObject("id", UUID.class)).thenReturn(subExpired);
            when(rs2.getString("endpoint")).thenReturn("https://push.example/expired");
            when(rs2.getString("p256dh")).thenReturn("k2");
            when(rs2.getString("auth")).thenReturn("a2");
            return List.of(rm.mapRow(rs1, 0), rm.mapRow(rs2, 1));
        });

        PushPayload payload = new PushPayload(
                "Delivery OTP Ready",
                "Your delivery OTP is 482910 for booking PM-2026-1001",
                null, null,
                "DELIVERY_OTP:" + bookingId,
                "/customer/tracking?bookingId=" + bookingId,
                bookingId,
                "PM-2026-1001",
                "DELIVERY_OTP"
        );

        int delivered = service.sendToUser(userA, payload);
        assertEquals(1, delivered);
        assertEquals(2, sentPayloads.size());

        JsonNode parsed = mapper.readTree(sentPayloads.getFirst());
        assertFalse(parsed.get("body").asText().contains("482910"));
        assertTrue(parsed.get("body").asText().contains("PM-2026-1001"));
        assertEquals("/customer/tracking?bookingId=" + bookingId, parsed.get("url").asText());

        // Expired 410 subscription deactivated
        verify(jdbc).update(
                eq("UPDATE public.push_subscriptions SET is_active = FALSE, updated_at = NOW() WHERE id = ?"),
                eq(subExpired)
        );

        // Duplicate within 60s window is skipped
        int duplicateDelivered = service.sendToUser(userA, payload);
        assertEquals(0, duplicateDelivered);

        // Different customer without subscriptions gets 0
        UUID userB = UUID.randomUUID();
        when(jdbc.query(anyString(), any(RowMapper.class), eq(userB))).thenReturn(List.of());
        assertEquals(0, service.sendToUser(userB, new PushPayload(
                "Other", "Body", null, null, "TAG-B", "/customer/bookings", null, null, "BOOKING"
        )));
        verify(jdbc, never()).update(anyString(), eq(userB));
    }

    @Test
    void sanitizeSensitiveTextRedactsTokensAndPins() {
        String sanitized = WebPushService.sanitizeSensitiveText(
                "Bearer eyJhbGciOiJIUzI1NiJ9.payload123.sig123456 with PIN 9988",
                "BOOKING"
        );
        assertFalse(sanitized.contains("eyJhbGci"));
        assertFalse(sanitized.contains("9988"));
        assertTrue(sanitized.contains("[redacted-token]"));
        assertTrue(sanitized.contains("[protected]"));
    }

    @Test
    void preferenceAndUnsubscribeStrictlyScopeToAuthenticatedUserId() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), any(UUID.class))).thenReturn(List.of());
        WebPushService service = new WebPushService(jdbc, configuredProps(), new ObjectMapper(), null);

        UUID userId = UUID.randomUUID();
        service.updatePreference(userId, false);
        verify(jdbc).update(
                eq("UPDATE public.push_subscriptions SET push_enabled = ?, updated_at = NOW() WHERE user_id = ?"),
                eq(false),
                eq(userId)
        );

        service.unsubscribe(userId, "https://push.example/ep1");
        verify(jdbc).update(
                eq("UPDATE public.push_subscriptions SET is_active = FALSE, updated_at = NOW() WHERE user_id = ? AND endpoint = ?"),
                eq(userId),
                eq("https://push.example/ep1")
        );
    }
}
