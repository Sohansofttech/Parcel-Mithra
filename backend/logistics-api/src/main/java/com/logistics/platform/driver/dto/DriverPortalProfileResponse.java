package com.logistics.platform.driver.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Authenticated driver partner profile payload aligned with frontend {@code driverProfileService.js}.
 */
public record DriverPortalProfileResponse(
        UUID id,
        UUID profileId,
        String fullName,
        String email,
        String phoneE164,
        String emergencyContact,
        String operatingCity,
        String preferredLanguage,
        String role,
        String accountStatus,
        String kycStatus,
        String licenseNumber,
        LocalDate licenseExpiryDate,
        String availabilityStatus,
        BigDecimal ratingAvg,
        Integer completedTripsCount,
        List<String> serviceAreas,
        Integer serviceRadiusKm,
        BigDecimal cashDueInr,
        BigDecimal cashDueLimitInr,
        Boolean cashJobsBlocked,
        DriverBankDetailsDto bankDetails
) {
}
