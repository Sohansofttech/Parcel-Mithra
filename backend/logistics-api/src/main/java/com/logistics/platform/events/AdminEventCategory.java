package com.logistics.platform.events;

/**
 * Canonical Super Admin operational notification categories.
 */
public enum AdminEventCategory {
    BOOKINGS,
    CUSTOMERS,
    DRIVERS,
    KYC,
    VEHICLES,
    PAYMENTS,
    COD,
    PAYOUTS,
    SUPPORT,
    SYSTEM_ALERTS;

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return SYSTEM_ALERTS.name();
        }
        String upper = raw.trim().toUpperCase(java.util.Locale.ROOT);
        return switch (upper) {
            case "BOOKING", "BOOKINGS" -> BOOKINGS.name();
            case "CUSTOMER", "CUSTOMERS" -> CUSTOMERS.name();
            case "DRIVER", "DRIVERS" -> DRIVERS.name();
            case "KYC" -> KYC.name();
            case "VEHICLE", "VEHICLES" -> VEHICLES.name();
            case "PAYMENT", "PAYMENTS" -> PAYMENTS.name();
            case "COD" -> COD.name();
            case "PAYOUT", "PAYOUTS" -> PAYOUTS.name();
            case "SUPPORT" -> SUPPORT.name();
            case "SYSTEM", "SECURITY", "SYSTEM_ALERT", "SYSTEM_ALERTS" -> SYSTEM_ALERTS.name();
            default -> SYSTEM_ALERTS.name();
        };
    }
}
