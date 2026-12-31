package com.logistics.platform.tracking.service;

import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse.AssignedDriverSummary;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse.CustomerReviewSummary;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse.LatestLocationView;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse.ProofOfDeliverySummary;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse.TrackingEventView;
import com.logistics.platform.tracking.dto.DriverActiveTripResponse;
import com.logistics.platform.tracking.dto.DriverActiveTripResponse.TripStopView;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest;
import com.logistics.platform.tracking.dto.LocationAckResponse;
import com.logistics.platform.tracking.dto.TripTransitionRequest;
import com.logistics.platform.tracking.exception.PickupOtpRejectedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * PostgreSQL-backed trip lifecycle and GPS tracking service following D1's lock order:
 * {@code bookings -> driver_profiles -> vehicles -> driver_assignments}.
 */
public class PostgresTrackingService implements TrackingService {

    public static final String HEADING_TO_PICKUP_STATUS = "HEADING_TO_PICKUP";
    public static final String PICKUP_OTP_FAILED_EVENT = "PICKUP_OTP_FAILED";
    public static final int MAX_PICKUP_OTP_ATTEMPTS = 5;

    private static final Logger log = LoggerFactory.getLogger(PostgresTrackingService.class);
    private static final int EVENT_DESCRIPTION_MAX_LENGTH = 300;
    private static final Set<BookingStatus> ACTIVE_TRIP_STATUSES = Set.of(
            BookingStatus.DRIVER_ASSIGNED,
            BookingStatus.DRIVER_ARRIVED_PICKUP,
            BookingStatus.LOADING,
            BookingStatus.IN_TRANSIT,
            BookingStatus.ARRIVED_DROP
    );

    private static final Map<String, List<String>> ALLOWED_TRANSITIONS = buildTransitionMap();

    private final JdbcTemplate jdbc;

    public PostgresTrackingService(DataSource dataSource) {
        this(new JdbcTemplate(dataSource));
    }

    public PostgresTrackingService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public DriverActiveTripResponse getActiveTrip(UUID authenticatedUserId) {
        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        List<BookingTripRow> rows = jdbc.query(
                "SELECT b.id, b.booking_number, b.status::TEXT AS status, b.driver_id, b.vehicle_id, " +
                "vc.code AS vehicle_category, b.goods_description, b.estimated_weight_kg, " +
                "b.estimated_distance_km, b.estimated_duration_min, b.quoted_amount_inr, b.currency, " +
                "b.started_at, b.completed_at " +
                "FROM public.bookings b " +
                "JOIN public.vehicle_categories vc ON vc.id = b.vehicle_category_id " +
                "WHERE b.driver_id = ? AND b.status IN (" +
                "    'DRIVER_ASSIGNED'::public.booking_status, " +
                "    'DRIVER_ARRIVED_PICKUP'::public.booking_status, " +
                "    'LOADING'::public.booking_status, " +
                "    'IN_TRANSIT'::public.booking_status, " +
                "    'ARRIVED_DROP'::public.booking_status" +
                ") ORDER BY b.updated_at DESC LIMIT 2",
                this::mapBookingTripRow,
                driverId
        );
        if (rows.isEmpty()) {
            return null;
        }
        if (rows.size() > 1) {
            log.warn("Driver {} has multiple active bookings; returning most recently updated booking {}.",
                    driverId, rows.getFirst().id());
        }
        return toActiveTripResponse(rows.getFirst(), resolveEffectiveStatus(rows.getFirst().id(), rows.getFirst().status()));
    }

    @Override
    @Transactional(noRollbackFor = PickupOtpRejectedException.class)
    public DriverActiveTripResponse transitionTrip(
            UUID bookingId,
            TripTransitionRequest request,
            UUID authenticatedUserId
    ) {
        UUID currentDriverId = resolveDriverProfileId(authenticatedUserId);

        // Lock order: bookings -> driver_profiles -> vehicles -> driver_assignments
        BookingTripRow booking = lockBooking(bookingId);
        if (booking.driverId() == null || !booking.driverId().equals(currentDriverId)) {
            throw new ForbiddenException("You are not the assigned driver for this booking.");
        }

        String currentEffectiveStatus = resolveEffectiveStatus(booking.id(), booking.status());
        String targetStatusName = normalizeTargetStatus(request.nextStatus());
        List<String> allowed = ALLOWED_TRANSITIONS.getOrDefault(currentEffectiveStatus, List.of());
        if (!allowed.contains(targetStatusName)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "INVALID_TRIP_TRANSITION",
                    "Transition from " + currentEffectiveStatus + " to " + targetStatusName + " is not permitted."
            );
        }

        if (BookingStatus.COMPLETED.name().equals(targetStatusName)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "POD_REQUIRED",
                    "Submit Proof of Delivery via /pod to complete the delivery."
            );
        }

        if (BookingStatus.LOADING.name().equals(targetStatusName)) {
            verifyPickupOtpOrThrow(bookingId, currentDriverId, request);
        }

        String cleanReason = trimToNull(request.reason());
        if (HEADING_TO_PICKUP_STATUS.equals(targetStatusName)) {
            String eventDesc = truncate(
                    cleanReason != null ? cleanReason : "Driver heading to pickup",
                    EVENT_DESCRIPTION_MAX_LENGTH
            );
            jdbc.update(
                    "INSERT INTO public.trip_tracking_events (" +
                    "booking_id, driver_id, event_type, description, latitude, longitude" +
                    ") VALUES (?, ?, ?, ?, ?, ?)",
                    bookingId,
                    currentDriverId,
                    HEADING_TO_PICKUP_STATUS,
                    eventDesc,
                    request.latitude(),
                    request.longitude()
            );
            return toActiveTripResponse(booking, HEADING_TO_PICKUP_STATUS);
        }

        BookingStatus currentStatus = BookingStatus.valueOf(booking.status());
        BookingStatus nextStatus = BookingStatus.valueOf(targetStatusName);

        lockDriver(currentDriverId);
        if (booking.vehicleId() != null) {
            lockVehicle(booking.vehicleId());
        }

        if (nextStatus == BookingStatus.CANCELLED_BY_DRIVER) {
            jdbc.query(
                    "SELECT id FROM public.driver_assignments " +
                    "WHERE booking_id = ? AND driver_id = ? AND assignment_status = 'ACCEPTED' FOR UPDATE",
                    (rs, i) -> rs.getObject("id", UUID.class),
                    bookingId,
                    currentDriverId
            );
        }

        applyBookingAndStopUpdates(bookingId, nextStatus, cleanReason);

        String fullReason = cleanReason != null ? cleanReason : defaultDescriptionFor(nextStatus);
        String eventDescription = truncate(fullReason, EVENT_DESCRIPTION_MAX_LENGTH);

        jdbc.update(
                "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                "VALUES (?, ?::public.booking_status, ?::public.booking_status, ?, ?)",
                bookingId,
                currentStatus.name(),
                nextStatus.name(),
                authenticatedUserId,
                fullReason
        );

        jdbc.update(
                "INSERT INTO public.trip_tracking_events (" +
                "booking_id, driver_id, event_type, description, latitude, longitude" +
                ") VALUES (?, ?, ?, ?, ?, ?)",
                bookingId,
                currentDriverId,
                nextStatus.name(),
                eventDescription,
                request.latitude(),
                request.longitude()
        );

        if (nextStatus == BookingStatus.CANCELLED_BY_DRIVER) {
            jdbc.update(
                    "UPDATE public.driver_assignments SET assignment_status = 'UNASSIGNED', notes = COALESCE(?, notes) " +
                    "WHERE booking_id = ? AND driver_id = ? AND assignment_status = 'ACCEPTED'",
                    cleanReason,
                    bookingId,
                    currentDriverId
            );
            releaseDriverAndVehicleIfIdle(currentDriverId, booking.vehicleId(), bookingId);
        }

        BookingTripRow updated = jdbc.queryForObject(
                "SELECT b.id, b.booking_number, b.status::TEXT AS status, b.driver_id, b.vehicle_id, " +
                "vc.code AS vehicle_category, b.goods_description, b.estimated_weight_kg, " +
                "b.estimated_distance_km, b.estimated_duration_min, b.quoted_amount_inr, b.currency, " +
                "b.started_at, b.completed_at " +
                "FROM public.bookings b " +
                "JOIN public.vehicle_categories vc ON vc.id = b.vehicle_category_id " +
                "WHERE b.id = ?",
                this::mapBookingTripRow,
                bookingId
        );
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                new com.logistics.platform.events.OperationalEventRequest(
                        "trip:status:" + bookingId + ":" + nextStatus.name(),
                        "TRIP_STATUS_CHANGED",
                        com.logistics.platform.events.AdminEventCategory.BOOKINGS,
                        nextStatus == BookingStatus.CANCELLED_BY_DRIVER ? "WARNING" : "INFO",
                        authenticatedUserId,
                        "DRIVER",
                        bookingId,
                        "BOOKING",
                        bookingId,
                        "Trip " + nextStatus.name().replace('_', ' ') + " — " + updated.bookingNumber(),
                        eventDescription,
                        "/super-admin/live-tracking",
                        java.util.Map.of("bookingNumber", updated.bookingNumber(), "status", nextStatus.name())
                )
        );
        return toActiveTripResponse(updated, updated.status());
    }

    @Override
    @Transactional
    public LocationAckResponse recordLocation(
            UUID bookingId,
            DriverLocationUpdateRequest request,
            UUID authenticatedUserId
    ) {
        UUID currentDriverId = resolveDriverProfileId(authenticatedUserId);

        // Lock booking FOR UPDATE to serialize concurrent GPS writes and prevent throttle bypass
        BookingTripRow booking = lockBooking(bookingId);
        if (booking.driverId() == null || !booking.driverId().equals(currentDriverId)) {
            throw new ForbiddenException("You are not the assigned driver for this booking.");
        }

        BookingStatus status = BookingStatus.valueOf(booking.status());
        if (!ACTIVE_TRIP_STATUSES.contains(status)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "TRIP_NOT_ACTIVE",
                    "GPS updates are only accepted while the trip is active (current status: " + status + ")."
            );
        }

        List<ThrottleCheck> recent = jdbc.query(
                "SELECT id, (recorded_at > NOW() - INTERVAL '5 seconds') AS throttled, recorded_at " +
                "FROM public.trip_locations WHERE booking_id = ? ORDER BY recorded_at DESC LIMIT 1",
                (rs, i) -> new ThrottleCheck(
                        rs.getObject("id", UUID.class),
                        rs.getBoolean("throttled"),
                        toInstant(rs.getTimestamp("recorded_at"))
                ),
                bookingId
        );

        if (!recent.isEmpty() && recent.getFirst().throttled()) {
            return new LocationAckResponse(
                    recent.getFirst().locationId(),
                    bookingId,
                    false,
                    true,
                    recent.getFirst().recordedAt()
            );
        }

        return jdbc.queryForObject(
                "INSERT INTO public.trip_locations (" +
                "booking_id, driver_id, latitude, longitude, heading_deg, speed_kmph, accuracy_m" +
                ") VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id, recorded_at",
                (rs, i) -> new LocationAckResponse(
                        rs.getObject("id", UUID.class),
                        bookingId,
                        true,
                        false,
                        toInstant(rs.getTimestamp("recorded_at"))
                ),
                bookingId,
                currentDriverId,
                request.latitude(),
                request.longitude(),
                request.headingDeg(),
                request.speedKmph(),
                request.accuracyM()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerTrackingResponse getCustomerTracking(
            UUID bookingId,
            UUID authenticatedUserId,
            boolean isAdmin
    ) {
        List<BookingTripRow> rows;
        if (isAdmin) {
            rows = jdbc.query(
                    "SELECT b.id, b.booking_number, b.status::TEXT AS status, b.driver_id, b.vehicle_id, " +
                    "vc.code AS vehicle_category, b.goods_description, b.estimated_weight_kg, " +
                    "b.estimated_distance_km, b.estimated_duration_min, b.quoted_amount_inr, b.currency, " +
                    "b.started_at, b.completed_at " +
                    "FROM public.bookings b " +
                    "JOIN public.vehicle_categories vc ON vc.id = b.vehicle_category_id " +
                    "WHERE b.id = ?",
                    this::mapBookingTripRow,
                    bookingId
            );
        } else {
            UUID customerId = resolveCustomerProfileId(authenticatedUserId);
            rows = jdbc.query(
                    "SELECT b.id, b.booking_number, b.status::TEXT AS status, b.driver_id, b.vehicle_id, " +
                    "vc.code AS vehicle_category, b.goods_description, b.estimated_weight_kg, " +
                    "b.estimated_distance_km, b.estimated_duration_min, b.quoted_amount_inr, b.currency, " +
                    "b.started_at, b.completed_at " +
                    "FROM public.bookings b " +
                    "JOIN public.vehicle_categories vc ON vc.id = b.vehicle_category_id " +
                    "WHERE b.id = ? AND b.customer_id = ?",
                    this::mapBookingTripRow,
                    bookingId,
                    customerId
            );
        }

        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }

        BookingTripRow booking = rows.getFirst();
        List<TripStopView> stops = loadStops(bookingId);
        AssignedDriverSummary driverSummary = loadDriverSummary(booking.driverId(), booking.vehicleId());
        List<TrackingEventView> events = loadTrackingEvents(bookingId);

        BookingStatus status = BookingStatus.valueOf(booking.status());
        LatestLocationView latestLocation = (ACTIVE_TRIP_STATUSES.contains(status) && booking.driverId() != null)
                ? loadLatestLocation(bookingId, booking.driverId())
                : null;
        ProofOfDeliverySummary proofOfDelivery = status == BookingStatus.COMPLETED
                ? loadProofOfDelivery(bookingId)
                : null;
        CustomerReviewSummary review = status == BookingStatus.COMPLETED
                ? loadCustomerReview(bookingId)
                : null;

        return new CustomerTrackingResponse(
                booking.id(),
                booking.bookingNumber(),
                booking.status(),
                booking.vehicleCategory(),
                booking.estimatedDistanceKm(),
                booking.estimatedDurationMin(),
                booking.startedAt(),
                booking.completedAt(),
                driverSummary,
                stops,
                events,
                latestLocation,
                proofOfDelivery,
                review
        );
    }

    private void applyBookingAndStopUpdates(UUID bookingId, BookingStatus nextStatus, String reason) {
        switch (nextStatus) {
            case DRIVER_ARRIVED_PICKUP -> {
                jdbc.update(
                        "UPDATE public.bookings SET status = 'DRIVER_ARRIVED_PICKUP'::public.booking_status WHERE id = ?",
                        bookingId
                );
                jdbc.update(
                        "UPDATE public.booking_stops SET arrived_at = COALESCE(arrived_at, NOW()) " +
                        "WHERE booking_id = ? AND stop_type = 'PICKUP'::public.booking_stop_type",
                        bookingId
                );
            }
            case LOADING -> {
                try {
                    jdbc.update(
                            "UPDATE public.bookings " +
                            "SET status = 'LOADING'::public.booking_status, pickup_otp_verified_at = NOW(), " +
                            "started_at = COALESCE(started_at, NOW()) WHERE id = ?",
                            bookingId
                    );
                } catch (BadSqlGrammarException ex) {
                    throw rethrowIfMissingMigration14Column("pickup_otp_verified_at", ex);
                }
                jdbc.update(
                        "UPDATE public.booking_stops SET completed_at = COALESCE(completed_at, NOW()) " +
                        "WHERE booking_id = ? AND stop_type = 'PICKUP'::public.booking_stop_type",
                        bookingId
                );
            }
            case IN_TRANSIT -> jdbc.update(
                    "UPDATE public.bookings SET status = 'IN_TRANSIT'::public.booking_status, " +
                    "started_at = COALESCE(started_at, NOW()) WHERE id = ?",
                    bookingId
            );
            case ARRIVED_DROP -> {
                jdbc.update(
                        "UPDATE public.bookings SET status = 'ARRIVED_DROP'::public.booking_status WHERE id = ?",
                        bookingId
                );
                jdbc.update(
                        "UPDATE public.booking_stops SET arrived_at = COALESCE(arrived_at, NOW()) " +
                        "WHERE booking_id = ? AND stop_type = 'DROP'::public.booking_stop_type",
                        bookingId
                );
            }
            case COMPLETED -> {
                jdbc.update(
                        "UPDATE public.bookings SET status = 'COMPLETED'::public.booking_status, " +
                        "completed_at = NOW(), final_amount_inr = COALESCE(final_amount_inr, quoted_amount_inr) WHERE id = ?",
                        bookingId
                );
                jdbc.update(
                        "UPDATE public.booking_stops SET completed_at = COALESCE(completed_at, NOW()) " +
                        "WHERE booking_id = ? AND stop_type = 'DROP'::public.booking_stop_type",
                        bookingId
                );
            }
            case CANCELLED_BY_DRIVER -> jdbc.update(
                    "UPDATE public.bookings SET status = 'CANCELLED_BY_DRIVER'::public.booking_status, " +
                    "cancelled_at = NOW(), cancellation_reason = ? WHERE id = ?",
                    reason != null ? reason : "Cancelled by driver",
                    bookingId
            );
            default -> throw new ApiException(
                    HttpStatus.CONFLICT,
                    "INVALID_TRIP_TRANSITION",
                    "Unsupported trip status: " + nextStatus
            );
        }
    }

    private void releaseDriverAndVehicleIfIdle(UUID driverId, UUID vehicleId, UUID currentBookingId) {
        List<UUID> otherDriverBookings = jdbc.query(
                "SELECT id FROM public.bookings WHERE driver_id = ? AND id <> ? AND status IN (" +
                "'DRIVER_ASSIGNED'::public.booking_status, 'DRIVER_ARRIVED_PICKUP'::public.booking_status, " +
                "'LOADING'::public.booking_status, 'IN_TRANSIT'::public.booking_status, 'ARRIVED_DROP'::public.booking_status)",
                (rs, i) -> rs.getObject("id", UUID.class),
                driverId,
                currentBookingId
        );
        if (otherDriverBookings.isEmpty()) {
            jdbc.update(
                    "UPDATE public.driver_profiles SET availability_status = 'ONLINE'::public.driver_availability WHERE id = ?",
                    driverId
            );
        }

        if (vehicleId != null) {
            List<UUID> otherVehicleBookings = jdbc.query(
                    "SELECT id FROM public.bookings WHERE vehicle_id = ? AND id <> ? AND status IN (" +
                    "'DRIVER_ASSIGNED'::public.booking_status, 'DRIVER_ARRIVED_PICKUP'::public.booking_status, " +
                    "'LOADING'::public.booking_status, 'IN_TRANSIT'::public.booking_status, 'ARRIVED_DROP'::public.booking_status)",
                    (rs, i) -> rs.getObject("id", UUID.class),
                    vehicleId,
                    currentBookingId
            );
            if (otherVehicleBookings.isEmpty()) {
                jdbc.update("UPDATE public.vehicles SET is_available = TRUE WHERE id = ?", vehicleId);
            }
        }
    }

    private DriverActiveTripResponse toActiveTripResponse(BookingTripRow row, String effectiveStatus) {
        List<String> allowed = ALLOWED_TRANSITIONS.getOrDefault(effectiveStatus, List.of());
        return new DriverActiveTripResponse(
                row.id(),
                row.bookingNumber(),
                effectiveStatus,
                allowed,
                row.vehicleId(),
                row.vehicleCategory(),
                row.goodsDescription(),
                row.estimatedWeightKg(),
                row.estimatedDistanceKm(),
                row.estimatedDurationMin(),
                row.quotedAmountInr(),
                row.currency(),
                row.startedAt(),
                loadStops(row.id())
        );
    }

    private List<TripStopView> loadStops(UUID bookingId) {
        return jdbc.query(
                "SELECT id, stop_type::TEXT AS stop_type, sequence_order, address_line, landmark, " +
                "latitude, longitude, arrived_at, completed_at " +
                "FROM public.booking_stops WHERE booking_id = ? ORDER BY sequence_order ASC",
                (rs, i) -> new TripStopView(
                        rs.getObject("id", UUID.class),
                        rs.getString("stop_type"),
                        rs.getInt("sequence_order"),
                        rs.getString("address_line"),
                        rs.getString("landmark"),
                        rs.getDouble("latitude"),
                        rs.getDouble("longitude"),
                        toInstant(rs.getTimestamp("arrived_at")),
                        toInstant(rs.getTimestamp("completed_at"))
                ),
                bookingId
        );
    }

    private AssignedDriverSummary loadDriverSummary(UUID driverId, UUID vehicleId) {
        if (driverId == null) {
            return null;
        }
        List<AssignedDriverSummary> rows = jdbc.query(
                "SELECT p.full_name, p.phone, dp.rating_avg, v.registration_number, v.make, v.model " +
                "FROM public.driver_profiles dp " +
                "JOIN public.profiles p ON p.id = dp.user_id " +
                "LEFT JOIN public.vehicles v ON v.id = ? " +
                "WHERE dp.id = ?",
                (rs, i) -> new AssignedDriverSummary(
                        rs.getString("full_name"),
                        maskPhone(rs.getString("phone")),
                        rs.getBigDecimal("rating_avg"),
                        rs.getString("registration_number"),
                        rs.getString("make"),
                        rs.getString("model")
                ),
                vehicleId,
                driverId
        );
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private ProofOfDeliverySummary loadProofOfDelivery(UUID bookingId) {
        List<ProofOfDeliverySummary> rows = jdbc.query(
                "SELECT recipient_name, handover_reference, " +
                "(photo_storage_path IS NOT NULL AND photo_storage_path <> '') AS has_photo, " +
                "(signature_storage_path IS NOT NULL AND signature_storage_path <> '') AS has_signature, " +
                "delivered_at " +
                "FROM public.delivery_proofs WHERE booking_id = ? LIMIT 1",
                (rs, i) -> new ProofOfDeliverySummary(
                        rs.getString("recipient_name"),
                        rs.getString("handover_reference"),
                        rs.getBoolean("has_photo"),
                        rs.getBoolean("has_signature"),
                        toInstant(rs.getTimestamp("delivered_at"))
                ),
                bookingId
        );
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private CustomerReviewSummary loadCustomerReview(UUID bookingId) {
        List<CustomerReviewSummary> rows = jdbc.query(
                "SELECT id, rating, comment, created_at FROM public.reviews WHERE booking_id = ? LIMIT 1",
                (rs, i) -> new CustomerReviewSummary(
                        rs.getObject("id", UUID.class),
                        rs.getInt("rating"),
                        rs.getString("comment"),
                        toInstant(rs.getTimestamp("created_at"))
                ),
                bookingId
        );
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() < 4) {
            return "****";
        }
        return "******" + digits.substring(digits.length() - 4);
    }

    private List<TrackingEventView> loadTrackingEvents(UUID bookingId) {
        return jdbc.query(
                "SELECT id, event_type, description, latitude, longitude, recorded_at " +
                "FROM public.trip_tracking_events WHERE booking_id = ? ORDER BY recorded_at DESC",
                (rs, i) -> new TrackingEventView(
                        rs.getObject("id", UUID.class),
                        rs.getString("event_type"),
                        rs.getString("description"),
                        (Double) rs.getObject("latitude"),
                        (Double) rs.getObject("longitude"),
                        toInstant(rs.getTimestamp("recorded_at"))
                ),
                bookingId
        );
    }

    private LatestLocationView loadLatestLocation(UUID bookingId, UUID driverId) {
        List<LatestLocationView> rows = jdbc.query(
                "SELECT latitude, longitude, heading_deg, speed_kmph, accuracy_m, recorded_at " +
                "FROM public.trip_locations " +
                "WHERE booking_id = ? AND driver_id = ? " +
                "ORDER BY recorded_at DESC LIMIT 1",
                (rs, i) -> new LatestLocationView(
                        rs.getDouble("latitude"),
                        rs.getDouble("longitude"),
                        rs.getBigDecimal("heading_deg"),
                        rs.getBigDecimal("speed_kmph"),
                        rs.getBigDecimal("accuracy_m"),
                        toInstant(rs.getTimestamp("recorded_at"))
                ),
                bookingId,
                driverId
        );
        return rows.isEmpty() ? null : rows.getFirst();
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

    private UUID resolveCustomerProfileId(UUID userId) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.customer_profiles WHERE user_id = ?",
                (rs, i) -> rs.getObject("id", UUID.class),
                userId
        );
        if (ids.isEmpty()) {
            throw new ResourceNotFoundException("Customer profile not found for authenticated user.");
        }
        return ids.getFirst();
    }

    private BookingTripRow lockBooking(UUID bookingId) {
        List<BookingTripRow> rows = jdbc.query(
                "SELECT b.id, b.booking_number, b.status::TEXT AS status, b.driver_id, b.vehicle_id, " +
                "vc.code AS vehicle_category, b.goods_description, b.estimated_weight_kg, " +
                "b.estimated_distance_km, b.estimated_duration_min, b.quoted_amount_inr, b.currency, " +
                "b.started_at, b.completed_at " +
                "FROM public.bookings b " +
                "JOIN public.vehicle_categories vc ON vc.id = b.vehicle_category_id " +
                "WHERE b.id = ? FOR UPDATE OF b",
                this::mapBookingTripRow,
                bookingId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        return rows.getFirst();
    }

    private void lockDriver(UUID driverId) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.driver_profiles WHERE id = ? FOR UPDATE",
                (rs, i) -> rs.getObject("id", UUID.class),
                driverId
        );
        if (ids.isEmpty()) {
            throw new ResourceNotFoundException("Driver profile not found: " + driverId);
        }
    }

    private void lockVehicle(UUID vehicleId) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.vehicles WHERE id = ? FOR UPDATE",
                (rs, i) -> rs.getObject("id", UUID.class),
                vehicleId
        );
        if (ids.isEmpty()) {
            throw new ResourceNotFoundException("Vehicle not found: " + vehicleId);
        }
    }

    private BookingTripRow mapBookingTripRow(ResultSet rs, int i) throws SQLException {
        return new BookingTripRow(
                rs.getObject("id", UUID.class),
                rs.getString("booking_number"),
                rs.getString("status"),
                rs.getObject("driver_id", UUID.class),
                rs.getObject("vehicle_id", UUID.class),
                rs.getString("vehicle_category"),
                rs.getString("goods_description"),
                rs.getBigDecimal("estimated_weight_kg"),
                rs.getBigDecimal("estimated_distance_km"),
                (Integer) rs.getObject("estimated_duration_min"),
                rs.getBigDecimal("quoted_amount_inr"),
                rs.getString("currency"),
                toInstant(rs.getTimestamp("started_at")),
                toInstant(rs.getTimestamp("completed_at"))
        );
    }

    private void verifyPickupOtpOrThrow(UUID bookingId, UUID driverId, TripTransitionRequest request) {
        List<String> otpHashes;
        try {
            otpHashes = jdbc.query(
                    "SELECT pickup_otp_hash FROM public.bookings WHERE id = ?",
                    (rs, i) -> rs.getString("pickup_otp_hash"),
                    bookingId
            );
        } catch (BadSqlGrammarException ex) {
            throw rethrowIfMissingMigration14Column("pickup_otp_hash", ex);
        }
        String pickupOtpHash = otpHashes.isEmpty() ? null : otpHashes.getFirst();

        Long failedAttemptsObj = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.trip_tracking_events WHERE booking_id = ? AND event_type = ?",
                Long.class,
                bookingId,
                PICKUP_OTP_FAILED_EVENT
        );
        long failedAttempts = failedAttemptsObj != null ? failedAttemptsObj : 0L;
        if (failedAttempts >= MAX_PICKUP_OTP_ATTEMPTS) {
            throw new PickupOtpRejectedException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "PICKUP_OTP_ATTEMPTS_EXCEEDED",
                    "Maximum pickup code attempts (" + MAX_PICKUP_OTP_ATTEMPTS + ") exceeded. Contact customer support."
            );
        }

        String cleanOtp = trimToNull(request.pickupCode());
        if (cleanOtp == null || !cleanOtp.matches("^\\d{4,6}$")) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PICKUP_OTP",
                    "Enter the 4 to 6 digit Pickup Code from the sender."
            );
        }

        if (pickupOtpHash == null || !sha256Hex(cleanOtp).equals(pickupOtpHash)) {
            long nextFailures = failedAttempts + 1L;
            jdbc.update(
                    "INSERT INTO public.trip_tracking_events (" +
                    "booking_id, driver_id, event_type, description, latitude, longitude" +
                    ") VALUES (?, ?, ?, ?, ?, ?)",
                    bookingId,
                    driverId,
                    PICKUP_OTP_FAILED_EVENT,
                    truncate("Failed pickup code attempt " + nextFailures + " of " + MAX_PICKUP_OTP_ATTEMPTS,
                            EVENT_DESCRIPTION_MAX_LENGTH),
                    request.latitude(),
                    request.longitude()
            );
            if (nextFailures >= MAX_PICKUP_OTP_ATTEMPTS) {
                throw new PickupOtpRejectedException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "PICKUP_OTP_ATTEMPTS_EXCEEDED",
                        "Incorrect Pickup Code. Maximum attempts (" + MAX_PICKUP_OTP_ATTEMPTS
                                + ") reached; pickup verification is now locked."
                );
            }
            long remaining = MAX_PICKUP_OTP_ATTEMPTS - nextFailures;
            throw new PickupOtpRejectedException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PICKUP_OTP",
                    "Pickup Code does not match sender verification OTP. " + remaining + " attempt(s) remaining."
            );
        }
    }

    private String resolveEffectiveStatus(UUID bookingId, String dbStatus) {
        if (!BookingStatus.DRIVER_ASSIGNED.name().equals(dbStatus)) {
            return dbStatus;
        }
        Long headingEvents = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.trip_tracking_events WHERE booking_id = ? AND event_type = ?",
                Long.class,
                bookingId,
                HEADING_TO_PICKUP_STATUS
        );
        return headingEvents != null && headingEvents > 0
                ? HEADING_TO_PICKUP_STATUS
                : dbStatus;
    }

    private static String normalizeTargetStatus(String rawNextStatus) {
        if (rawNextStatus == null || rawNextStatus.isBlank()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_TRIP_TRANSITION",
                    "nextStatus is required."
            );
        }
        return rawNextStatus.trim().toUpperCase(Locale.ROOT);
    }

    private static ApiException rethrowIfMissingMigration14Column(String columnName, BadSqlGrammarException cause) {
        SQLException sqlException = cause.getSQLException();
        String sqlState = sqlException != null ? sqlException.getSQLState() : null;
        String detail = sqlException != null && sqlException.getMessage() != null
                ? sqlException.getMessage()
                : cause.getMessage();
        if ("42703".equals(sqlState)
                && detail != null
                && detail.toLowerCase(Locale.ROOT).contains(columnName.toLowerCase(Locale.ROOT))) {
            log.warn("Missing Migration 14 column '{}' detected during tracking operation.", columnName, cause);
            return new ApiException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "SCHEMA_MIGRATION_REQUIRED",
                    "Required database schema column is missing (" + columnName + "). Apply canonical Migration 14 before enabling trip OTP verification."
            );
        }
        throw cause;
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format(Locale.ROOT, "%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable.", ex);
        }
    }

    private static Map<String, List<String>> buildTransitionMap() {
        return Map.of(
                BookingStatus.DRIVER_ASSIGNED.name(), List.of(
                        HEADING_TO_PICKUP_STATUS,
                        BookingStatus.DRIVER_ARRIVED_PICKUP.name(),
                        BookingStatus.CANCELLED_BY_DRIVER.name()
                ),
                HEADING_TO_PICKUP_STATUS, List.of(
                        BookingStatus.DRIVER_ARRIVED_PICKUP.name(),
                        BookingStatus.CANCELLED_BY_DRIVER.name()
                ),
                BookingStatus.DRIVER_ARRIVED_PICKUP.name(), List.of(
                        BookingStatus.LOADING.name(),
                        BookingStatus.CANCELLED_BY_DRIVER.name()
                ),
                BookingStatus.LOADING.name(), List.of(
                        BookingStatus.IN_TRANSIT.name(),
                        BookingStatus.CANCELLED_BY_DRIVER.name()
                ),
                BookingStatus.IN_TRANSIT.name(), List.of(
                        BookingStatus.ARRIVED_DROP.name()
                ),
                BookingStatus.ARRIVED_DROP.name(), List.of(
                        BookingStatus.COMPLETED.name()
                )
        );
    }

    private static String defaultDescriptionFor(BookingStatus status) {
        return switch (status) {
            case DRIVER_ARRIVED_PICKUP -> "Driver arrived at pickup location";
            case LOADING -> "Parcel loaded for delivery";
            case IN_TRANSIT -> "Trip started and in transit to drop";
            case ARRIVED_DROP -> "Driver arrived at drop location";
            case COMPLETED -> "Delivery completed";
            case CANCELLED_BY_DRIVER -> "Cancelled by driver";
            default -> status.name();
        };
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private record BookingTripRow(
            UUID id,
            String bookingNumber,
            String status,
            UUID driverId,
            UUID vehicleId,
            String vehicleCategory,
            String goodsDescription,
            BigDecimal estimatedWeightKg,
            BigDecimal estimatedDistanceKm,
            Integer estimatedDurationMin,
            BigDecimal quotedAmountInr,
            String currency,
            Instant startedAt,
            Instant completedAt
    ) {
    }

    private record ThrottleCheck(UUID locationId, boolean throttled, Instant recordedAt) {
    }
}
