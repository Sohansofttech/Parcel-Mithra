package com.logistics.platform.driver.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Driver support ticket summary from {@code public.support_tickets}.
 */
public record DriverSupportTicketDto(
        UUID id,
        String ticketNumber,
        String category,
        UUID bookingId,
        String bookingNumber,
        String subject,
        String description,
        String priority,
        String status,
        String resolutionNote,
        Instant resolvedAt,
        Instant createdAt
) {
}
