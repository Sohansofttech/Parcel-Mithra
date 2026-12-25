package com.logistics.platform.admin.dto;

/**
 * Read-only aggregate KPI payload for the local {@code dev-db} dashboard endpoint
 * ({@code GET /api/v1/dev/dashboard}). Contains counts only — never PII, KYC documents,
 * payment data, or operational details.
 */
public record DevDashboardKpiDto(
        long totalCustomers,
        long totalDrivers,
        long verifiedDrivers,
        long totalVehicles,
        long totalBookings,
        long activeBookings,
        long completedBookings,
        long cancelledBookings
) {
}
