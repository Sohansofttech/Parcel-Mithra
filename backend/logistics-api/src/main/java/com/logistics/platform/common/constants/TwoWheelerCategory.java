package com.logistics.platform.common.constants;

import com.logistics.platform.common.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * Approved delivery vehicle categories for PARCEL MITHRA.
 * The platform supports TWO-WHEELER delivery vehicles ONLY (max payload 50 kg).
 * Three-wheelers, auto-rickshaws, tempos, mini-trucks, pickups, trucks, and
 * heavy vehicles are strictly disallowed.
 */
public enum TwoWheelerCategory {
    MOTORCYCLE("Motorcycle"),
    SCOOTER("Scooter"),
    ELECTRIC_TWO_WHEELER("Electric Two-Wheeler");

    public static final BigDecimal MAX_PAYLOAD_KG = new BigDecimal("50.00");
    public static final String ERROR_CODE = "UNSUPPORTED_VEHICLE_CATEGORY";
    public static final String ERROR_MESSAGE =
            "Parcel Mithra supports only two-wheeler delivery vehicles: MOTORCYCLE, SCOOTER, ELECTRIC_TWO_WHEELER.";

    private final String displayName;

    TwoWheelerCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static boolean isAllowed(String code) {
        if (code == null || code.isBlank()) {
            return false;
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        for (TwoWheelerCategory category : values()) {
            if (category.name().equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    public static TwoWheelerCategory requireAllowed(String code) {
        if (code == null || code.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ERROR_CODE, ERROR_MESSAGE);
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        for (TwoWheelerCategory category : values()) {
            if (category.name().equals(normalized)) {
                return category;
            }
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, ERROR_CODE, ERROR_MESSAGE);
    }
}
