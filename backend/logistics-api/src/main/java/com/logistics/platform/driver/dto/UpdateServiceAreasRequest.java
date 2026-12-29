package com.logistics.platform.driver.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Set;

/**
 * Request payload for {@code PUT /api/v1/drivers/service-areas}.
 */
public record UpdateServiceAreasRequest(
        @NotEmpty(message = "Select at least one Bengaluru service zone.")
        List<String> serviceAreas,

        @NotNull(message = "Service radius is required.")
        @Min(value = 1, message = "Service radius must be at least 1 km.")
        @Max(value = 30, message = "Service radius cannot exceed 30 km.")
        Integer serviceRadiusKm
) {
    public static final Set<String> BENGALURU_ZONES = Set.of(
            "Indiranagar",
            "Koramangala",
            "HSR Layout",
            "Whitefield",
            "Jayanagar",
            "Malleswaram",
            "Electronic City",
            "MG Road"
    );

    @AssertTrue(message = "All service areas must be valid Bengaluru delivery zones.")
    public boolean isValidBengaluruZones() {
        if (serviceAreas == null || serviceAreas.isEmpty()) {
            return true;
        }
        for (String zone : serviceAreas) {
            if (zone == null || zone.isBlank()) {
                return false;
            }
            String trimmed = zone.trim();
            boolean matched = BENGALURU_ZONES.stream().anyMatch(z -> z.equalsIgnoreCase(trimmed));
            if (!matched) {
                return false;
            }
        }
        return true;
    }
}
