package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Request payload for {@code POST /api/v1/driver/apply}.
 * Creates an initial {@code driver_profiles} record in {@code NOT_SUBMITTED} KYC state
 * and grants {@code DRIVER} role without bypassing KYC or admin verification.
 */
public record ApplyDriverRequest(
        @NotBlank(message = "Full name is required.")
        @Size(min = 2, max = 150, message = "Full name must be between 2 and 150 characters.")
        @Pattern(
                regexp = "^[a-zA-Z.\\s'-]+$",
                message = "Full name can only contain letters, spaces, dots, hyphens, or apostrophes."
        )
        String fullName,

        @NotBlank(message = "Phone number is required.")
        @Pattern(
                regexp = "^\\+91[6-9]\\d{9}$",
                message = "Phone number must be in Indian E.164 format (+91XXXXXXXXXX)."
        )
        String phoneE164,

        @NotBlank(message = "Operating city is required.")
        String operatingCity,

        @Size(max = 60, message = "Preferred language cannot exceed 60 characters.")
        String preferredLanguage,

        List<String> serviceAreas,

        @AssertTrue(message = "Confirm you operate a two-wheeler delivery vehicle (max 50 kg payload).")
        boolean twoWheelerOnlyAccepted
) {
    @AssertTrue(message = "Operating city must be Bengaluru.")
    public boolean isSupportedOperatingCity() {
        if (operatingCity == null || operatingCity.isBlank()) {
            return true;
        }
        return "Bengaluru".equalsIgnoreCase(operatingCity.trim());
    }

    @AssertTrue(message = "All selected service areas must be valid Bengaluru delivery zones.")
    public boolean isValidBengaluruZones() {
        if (serviceAreas == null || serviceAreas.isEmpty()) {
            return true;
        }
        for (String zone : serviceAreas) {
            if (zone == null || zone.isBlank()) {
                return false;
            }
            String trimmed = zone.trim();
            boolean matched = UpdateServiceAreasRequest.BENGALURU_ZONES.stream()
                    .anyMatch(allowed -> allowed.equalsIgnoreCase(trimmed));
            if (!matched) {
                return false;
            }
        }
        return true;
    }
}
