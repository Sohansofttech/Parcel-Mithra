package com.logistics.platform.driver.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Completed or cancelled trip history item with embedded Proof of Delivery summary.
 */
public record DriverTripHistoryItemDto(
        UUID id,
        String bookingNumber,
        String status,
        String vehicleCategory,
        String city,
        String pickupArea,
        String dropArea,
        String goodsDescription,
        BigDecimal estimatedWeightKg,
        BigDecimal estimatedDistanceKm,
        BigDecimal finalFareInr,
        BigDecimal driverPayoutInr,
        String paymentMethod,
        BigDecimal collectCashInr,
        String currency,
        Instant completedAt,
        String cancellationReason,
        PodSummaryDto pod
) {
    public record PodSummaryDto(
            String recipientName,
            String handoverReference,
            String photoName,
            String photoPath,
            String signaturePath,
            boolean cashCollectedConfirmed,
            BigDecimal cashCollectedInr,
            Instant deliveredAt
    ) {
    }
}
