package com.logistics.platform.driver.service;

import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.common.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Authoritative server-side driver trip workflow state machine.
 *
 * <p>{@code HEADING_TO_PICKUP} is tracked as a {@code public.trip_tracking_events} milestone
 * while {@code public.bookings.status} remains {@code DRIVER_ASSIGNED} so the existing
 * {@link BookingStatus} enum and PostgreSQL {@code booking_status} enum remain intact across
 * customer and admin modules.</p>
 */
public final class TripStateMachine {

    public static final String HEADING_TO_PICKUP = "HEADING_TO_PICKUP";

    private static final Map<String, List<String>> ALLOWED_TRANSITIONS = Map.of(
            BookingStatus.DRIVER_ASSIGNED.name(), List.of(
                    HEADING_TO_PICKUP,
                    BookingStatus.DRIVER_ARRIVED_PICKUP.name(),
                    BookingStatus.CANCELLED_BY_DRIVER.name()
            ),
            HEADING_TO_PICKUP, List.of(
                    BookingStatus.DRIVER_ARRIVED_PICKUP.name(),
                    BookingStatus.CANCELLED_BY_DRIVER.name()
            ),
            BookingStatus.DRIVER_ARRIVED_PICKUP.name(), List.of(
                    BookingStatus.LOADING.name(),
                    BookingStatus.CANCELLED_BY_DRIVER.name()
            ),
            BookingStatus.LOADING.name(), List.of(
                    BookingStatus.IN_TRANSIT.name()
            ),
            BookingStatus.IN_TRANSIT.name(), List.of(
                    BookingStatus.COMPLETED.name()
            ),
            BookingStatus.ARRIVED_DROP.name(), List.of(
                    BookingStatus.COMPLETED.name()
            )
    );

    private TripStateMachine() {
    }

    public static List<String> allowedTransitionsFor(String effectiveStatus) {
        if (effectiveStatus == null || effectiveStatus.isBlank()) {
            return List.of();
        }
        return ALLOWED_TRANSITIONS.getOrDefault(effectiveStatus.trim().toUpperCase(Locale.ROOT), List.of());
    }

    public static String normalizeTargetStatus(String rawNextStatus) {
        if (rawNextStatus == null || rawNextStatus.isBlank()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_TRIP_TRANSITION",
                    "nextStatus is required."
            );
        }
        return rawNextStatus.trim().toUpperCase(Locale.ROOT);
    }

    public static void validateTransition(String currentEffectiveStatus, String rawNextStatus) {
        String target = normalizeTargetStatus(rawNextStatus);
        List<String> allowed = allowedTransitionsFor(currentEffectiveStatus);
        if (!allowed.contains(target)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "INVALID_TRIP_TRANSITION",
                    "Transition from " + currentEffectiveStatus + " to " + target + " is not permitted."
            );
        }
        if (BookingStatus.COMPLETED.name().equals(target)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "POD_REQUIRED",
                    "Submit Proof of Delivery via /pod to complete the delivery."
            );
        }
    }
}
