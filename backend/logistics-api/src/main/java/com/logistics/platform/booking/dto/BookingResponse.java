package com.logistics.platform.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Customer-facing booking response including stops and immutable fare breakdown.
 */
public record BookingResponse(
        UUID bookingId,
        String bookingNumber,
        String status,
        UUID priceQuoteId,
        String vehicleCategory,
        UUID serviceZoneId,
        String goodsDescription,
        BigDecimal estimatedWeightKg,
        BigDecimal estimatedDistanceKm,
        Integer estimatedDurationMin,
        BigDecimal quotedAmountInr,
        String currency,
        Instant scheduledAt,
        List<BookingStopView> stops,
        FareBreakdownView fareBreakdown,
        Instant createdAt
) {
    public record BookingStopView(
            UUID stopId,
            String stopType,
            int sequenceOrder,
            String addressLine,
            String landmark,
            String contactName,
            String contactPhone,
            double latitude,
            double longitude,
            String googlePlaceId
    ) {
    }

    public record FareBreakdownView(
            BigDecimal baseFareInr,
            BigDecimal distanceFareInr,
            BigDecimal waitingChargeInr,
            BigDecimal surgeChargeInr,
            BigDecimal minimumFareAdjustmentInr,
            BigDecimal discountInr,
            BigDecimal taxInr,
            BigDecimal totalInr,
            String currency
    ) {
    }
}
