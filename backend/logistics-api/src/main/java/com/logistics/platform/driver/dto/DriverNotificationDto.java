package com.logistics.platform.driver.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Driver alert item from {@code public.notifications}.
 */
public record DriverNotificationDto(
        UUID id,
        UUID recipientId,
        UUID bookingId,
        String channel,
        String category,
        String title,
        String body,
        Map<String, Object> metadataJson,
        @JsonProperty("isRead") boolean isRead,
        Instant readAt,
        Instant createdAt
) {
}
