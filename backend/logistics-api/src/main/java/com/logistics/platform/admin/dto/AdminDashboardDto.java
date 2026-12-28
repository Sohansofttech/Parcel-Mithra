package com.logistics.platform.admin.dto;

import java.math.BigDecimal;

/**
 * Real aggregated KPI metrics returned by {@code GET /api/v1/admin/dashboard}.
 */
public record AdminDashboardDto(
        long totalCustomers,
        long totalDrivers,
        long verifiedDrivers,
        long pendingKycCount,
        long totalVehicles,
        long activeBookings,
        long completedBookings,
        long cancelledBookings,
        BigDecimal totalRevenueInr,
        long pendingDisputes
) {
}
