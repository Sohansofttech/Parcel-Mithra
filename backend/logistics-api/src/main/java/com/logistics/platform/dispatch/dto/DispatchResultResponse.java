package com.logistics.platform.dispatch.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Result of a dispatch, offer accept/decline, or admin assign/reassign operation.
 */
public record DispatchResultResponse(
        UUID bookingId,
        String bookingNumber,
        String bookingStatus,
        UUID assignmentId,
        UUID driverId,
        UUID vehicleId,
        String assignmentStatus,
        String eventType,
        Instant timestamp
) {
}
