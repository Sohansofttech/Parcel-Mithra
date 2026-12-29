package com.logistics.platform.driver.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Bank settlement payout record from {@code public.driver_payouts}.
 */
public record DriverPayoutDto(
        UUID id,
        String referenceNumber,
        BigDecimal amountInr,
        String currency,
        String bankAccountMasked,
        String ifscCode,
        String status,
        Instant initiatedAt,
        Instant settledAt
) {
}
