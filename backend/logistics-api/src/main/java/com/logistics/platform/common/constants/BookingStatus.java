package com.logistics.platform.common.constants;

/**
 * Lifecycle states for a transportation booking. Matches database constraint in {@code bookings.status}.
 */
public enum BookingStatus {
    DRAFT,
    REQUESTED,
    SEARCHING_DRIVER,
    DRIVER_ASSIGNED,
    DRIVER_ARRIVED_PICKUP,
    LOADING,
    IN_TRANSIT,
    ARRIVED_DROP,
    COMPLETED,
    CANCELLED_BY_CUSTOMER,
    CANCELLED_BY_DRIVER,
    CANCELLED_BY_ADMIN,
    EXPIRED
}
