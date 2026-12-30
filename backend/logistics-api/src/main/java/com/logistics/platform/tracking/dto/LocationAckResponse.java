package com.logistics.platform.tracking.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.Instant;
import java.util.UUID;

/**
 * Response returned when a driver submits a GPS location update.
 */
public record LocationAckResponse(
        @JsonIgnore UUID locationId,
        UUID bookingId,
        boolean persisted,
        boolean throttled,
        Instant recordedAt
) {
    public LocationAckResponse(UUID bookingId, boolean persisted, boolean throttled, Instant recordedAt) {
        this(null, bookingId, persisted, throttled, recordedAt);
    }
}
