package com.logistics.platform.vehicle.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Driver two-wheeler vehicle profile response aligned with frontend {@code DriverVehiclePage}.
 */
public record TwoWheelerVehicleResponse(
        UUID id,
        UUID driverId,
        String category,
        String twoWheelerType,
        String registrationNumber,
        String make,
        String model,
        BigDecimal payloadCapacityKg,
        BigDecimal lengthFt,
        BigDecimal widthFt,
        BigDecimal heightFt,
        String rcDocPath,
        String insuranceDocPath,
        String insurancePolicyNumber,
        LocalDate insuranceExpiryDate,
        String verificationStatus,
        String complianceRejectionReason,
        Boolean isActive
) {
}
