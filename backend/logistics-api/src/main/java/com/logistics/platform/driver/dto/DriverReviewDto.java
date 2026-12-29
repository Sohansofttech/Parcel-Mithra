package com.logistics.platform.driver.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Customer review summary for an authenticated driver's completed booking.
 */
public record DriverReviewDto(
        UUID id,
        String bookingNumber,
        Integer rating,
        String comment,
        Instant createdAt
) {
}
