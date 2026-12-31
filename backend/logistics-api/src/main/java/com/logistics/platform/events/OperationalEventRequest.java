package com.logistics.platform.events;

import java.util.Map;
import java.util.UUID;

/**
 * Immutable event payload emitted from verified server-side business operations.
 */
public record OperationalEventRequest(
        String eventKey,
        String eventType,
        AdminEventCategory category,
        String severity,
        UUID actorUserId,
        String actorRole,
        UUID bookingId,
        String resourceType,
        UUID resourceId,
        String title,
        String description,
        String actionUrl,
        Map<String, Object> metadata
) {
    public OperationalEventRequest {
        if (eventKey == null || eventKey.isBlank()) {
            throw new IllegalArgumentException("eventKey is required");
        }
        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("eventType is required");
        }
        category = category != null ? category : AdminEventCategory.SYSTEM_ALERTS;
        severity = switch (severity == null ? "INFO" : severity.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "WARNING", "CRITICAL" -> severity.trim().toUpperCase(java.util.Locale.ROOT);
            default -> "INFO";
        };
        title = title == null ? eventType : title.trim();
        if (title.length() > 160) {
            title = title.substring(0, 160);
        }
        description = description == null ? title : description.trim();
        if (actionUrl != null) {
            String trimmed = actionUrl.trim();
            actionUrl = trimmed.startsWith("/super-admin") && trimmed.length() <= 255 ? trimmed : null;
        }
        metadata = metadata != null ? Map.copyOf(metadata) : Map.of();
    }

    public static OperationalEventRequest info(
            String eventKey,
            String eventType,
            AdminEventCategory category,
            UUID actorUserId,
            String actorRole,
            UUID bookingId,
            String resourceType,
            UUID resourceId,
            String title,
            String description,
            String actionUrl,
            Map<String, Object> metadata
    ) {
        return new OperationalEventRequest(
                eventKey, eventType, category, "INFO",
                actorUserId, actorRole, bookingId, resourceType, resourceId,
                title, description, actionUrl, metadata
        );
    }
}
