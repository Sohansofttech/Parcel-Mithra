package com.logistics.platform.driver.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Single append-only ledger entry from {@code public.driver_earnings}.
 */
public record DriverEarningEntryDto(
        UUID id,
        UUID driverId,
        UUID bookingId,
        String bookingNumber,
        String entryType,
        BigDecimal amountInr,
        String currency,
        String description,
        Instant settledAt,
        Instant createdAt
) {
}
