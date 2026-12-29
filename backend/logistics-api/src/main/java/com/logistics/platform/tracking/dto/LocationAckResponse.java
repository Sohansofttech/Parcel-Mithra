package com.logistics.platform.tracking.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Response returned when a driver submits a GPS location update.
 */
public record LocationAckResponse(
        UUID bookingId,
        boolean persisted,
        boolean throttled,
        Instant recordedAt
) {
}
