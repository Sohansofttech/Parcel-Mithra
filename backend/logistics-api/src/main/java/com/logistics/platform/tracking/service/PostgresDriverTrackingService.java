package com.logistics.platform.tracking.service;

import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest.DriverLocationAckDto;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * PostgreSQL-backed active-trip location telemetry writer for {@code public.trip_locations}.
 */
public class PostgresDriverTrackingService implements DriverTrackingService {

    private static final Set<String> ACTIVE_STATUSES = Set.of(
            BookingStatus.DRIVER_ASSIGNED.name(),
            BookingStatus.DRIVER_ARRIVED_PICKUP.name(),
            BookingStatus.LOADING.name(),
            BookingStatus.IN_TRANSIT.name(),
            BookingStatus.ARRIVED_DROP.name()
    );

    private final JdbcTemplate jdbc;

    public PostgresDriverTrackingService(DataSource dataSource) {
        this(new JdbcTemplate(dataSource));
    }

    public PostgresDriverTrackingService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public DriverLocationAckDto recordDriverLocation(UUID authenticatedUserId, DriverLocationUpdateRequest request) {
        if (request.latitude() == null || request.latitude() < -90.0 || request.latitude() > 90.0
                || request.longitude() == null || request.longitude() < -180.0 || request.longitude() > 180.0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_COORDINATES",
                    "Latitude must be within [-90, 90] and longitude within [-180, 180]."
            );
        }

        UUID driverId = resolveDriverProfileId(authenticatedUserId);

        List<BookingOwnerRow> bookings = jdbc.query(
                "SELECT driver_id, status::TEXT AS status FROM public.bookings WHERE id = ?",
                (rs, i) -> new BookingOwnerRow(rs.getObject("driver_id", UUID.class), rs.getString("status")),
                request.bookingId()
        );
        if (bookings.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + request.bookingId());
        }
        BookingOwnerRow booking = bookings.getFirst();
        if (booking.driverId() == null || !driverId.equals(booking.driverId())) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "TRIP_OWNERSHIP_FORBIDDEN",
                    "You cannot publish location telemetry for another driver's booking."
            );
        }
        if (!ACTIVE_STATUSES.contains(booking.status())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "TRIP_NOT_ACTIVE",
                    "Location telemetry is only accepted for active trips (current status: " + booking.status() + ")."
            );
        }

        DriverLocationAckDto ack = jdbc.queryForObject(
                "INSERT INTO public.trip_locations (" +
                        "booking_id, driver_id, latitude, longitude, heading_deg, speed_kmph, accuracy_m, recorded_at" +
                        ") VALUES (?, ?, ?, ?, ?, ?, ?, NOW()) RETURNING id, recorded_at",
                (rs, i) -> {
                    Timestamp ts = rs.getTimestamp("recorded_at");
                    return new DriverLocationAckDto(
                            rs.getObject("id", UUID.class),
                            request.bookingId(),
                            ts != null ? ts.toInstant() : Instant.now()
                    );
                },
                request.bookingId(),
                driverId,
                request.latitude(),
                request.longitude(),
                request.headingDeg(),
                request.speedKmph(),
                request.accuracyM()
        );
        return ack;
    }

    private UUID resolveDriverProfileId(UUID userId) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.driver_profiles WHERE user_id = ?",
                (rs, i) -> rs.getObject("id", UUID.class),
                userId
        );
        if (ids.isEmpty()) {
            throw new ResourceNotFoundException("Driver profile not found for authenticated user.");
        }
        return ids.getFirst();
    }

    private record BookingOwnerRow(UUID driverId, String status) {
    }
}
