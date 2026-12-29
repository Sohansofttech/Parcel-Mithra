package com.logistics.platform.driver.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Stop representation used inside driver job offer and active trip payloads.
 */
public record DriverOfferStopDto(
        UUID id,
        String stopType,
        int sequenceOrder,
        String addressLine,
        String landmark,
        String contactName,
        String contactPhone,
        Double latitude,
        Double longitude,
        Instant arrivedAt,
        Instant completedAt
) {
}
