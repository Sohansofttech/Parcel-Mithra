package com.logistics.platform.dispatch.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.dispatch.dto.AdminAssignDriverRequest;
import com.logistics.platform.dispatch.dto.DispatchResultResponse;
import com.logistics.platform.dispatch.dto.DriverOfferResponse;
import com.logistics.platform.dispatch.dto.DriverOfferResponse.OfferStopSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * PostgreSQL-backed Dispatch engine using a strict global lock order:
 * {@code bookings -> driver_profiles (UUID order) -> vehicles (UUID order) -> driver_assignments}.
 */
public class PostgresDispatchService implements DispatchService {

    private static final Logger log = LoggerFactory.getLogger(PostgresDispatchService.class);
    private static final int EXPIRY_BATCH_LIMIT = 50;
    private static final Set<String> DISPATCHABLE_BOOKING_STATUSES = Set.of(
            BookingStatus.REQUESTED.name(),
            BookingStatus.SEARCHING_DRIVER.name()
    );
    private static final Set<String> ASSIGNABLE_BOOKING_STATUSES = Set.of(
            BookingStatus.REQUESTED.name(),
            BookingStatus.SEARCHING_DRIVER.name(),
            BookingStatus.DRIVER_ASSIGNED.name()
    );

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final SecureRandom secureRandom = new SecureRandom();

    public PostgresDispatchService(
            DataSource dataSource,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager
    ) {
        this(new JdbcTemplate(dataSource), objectMapper, new TransactionTemplate(transactionManager));
    }

    public PostgresDispatchService(
            JdbcTemplate jdbc,
            ObjectMapper objectMapper,
            TransactionTemplate transactionTemplate
    ) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    @Transactional
    public DispatchResultResponse dispatchBooking(UUID bookingId, UUID adminUserId) {
        BookingRow booking = lockBooking(bookingId);
        if (!DISPATCHABLE_BOOKING_STATUSES.contains(booking.status()) || booking.driverId() != null) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "BOOKING_NOT_DISPATCHABLE",
                    "Booking in status " + booking.status() + " cannot be dispatched."
            );
        }

        expireStaleOffersForBookingLocked(bookingId, adminUserId);

        List<UUID> activeOffers = jdbc.query(
                "SELECT id FROM public.driver_assignments " +
                "WHERE booking_id = ? AND assignment_status = 'OFFERED' AND expires_at > NOW()",
                (rs, i) -> rs.getObject("id", UUID.class),
                bookingId
        );
        if (!activeOffers.isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "OFFER_ALREADY_ACTIVE",
                    "An active driver offer already exists for this booking."
            );
        }

        String city = requireActiveBookingZoneCity(booking.serviceZoneId());

        if (BookingStatus.REQUESTED.name().equals(booking.status())) {
            jdbc.update(
                    "UPDATE public.bookings SET status = 'SEARCHING_DRIVER'::public.booking_status WHERE id = ?",
                    bookingId
            );
            jdbc.update(
                    "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                    "VALUES (?, 'REQUESTED'::public.booking_status, 'SEARCHING_DRIVER'::public.booking_status, ?, ?)",
                    bookingId,
                    adminUserId,
                    "Dispatch search initiated"
            );
        }

        return offerNextCandidateLocked(booking, city, adminUserId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DriverOfferResponse> listDriverOffers(UUID authenticatedUserId, String statusFilter) {
        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder(offerSelectSql("WHERE da.driver_id = ?"));
        params.add(driverId);

        if (statusFilter != null && !statusFilter.isBlank()) {
            String normalized = statusFilter.trim().toUpperCase(Locale.ROOT);
            sql.append(" AND da.assignment_status = ? ");
            params.add(normalized);
            if ("OFFERED".equals(normalized)) {
                sql.append(" AND da.expires_at > NOW() ");
            }
        }
        sql.append(" ORDER BY da.offered_at DESC");

        List<DriverOfferResponse> offers = jdbc.query(sql.toString(), this::mapOfferHeader, params.toArray());
        return offers.stream().map(this::enrichOfferStops).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DriverOfferResponse getDriverOffer(UUID assignmentId, UUID authenticatedUserId) {
        UUID driverId = resolveDriverProfileId(authenticatedUserId);
        List<DriverOfferResponse> offers = jdbc.query(
                offerSelectSql("WHERE da.id = ? AND da.driver_id = ?"),
                this::mapOfferHeader,
                assignmentId,
                driverId
        );
        if (offers.isEmpty()) {
            throw new ResourceNotFoundException("Driver offer not found: " + assignmentId);
        }
        return enrichOfferStops(offers.getFirst());
    }

    @Override
    @Transactional
    public DispatchResultResponse acceptOffer(UUID assignmentId, UUID authenticatedUserId) {
        UUID currentDriverId = resolveDriverProfileId(authenticatedUserId);
        AssignmentDiscovery discovery = discoverAssignment(assignmentId);
        if (!discovery.driverId().equals(currentDriverId)) {
            throw new ForbiddenException("You do not own this delivery offer.");
        }
        if (discovery.vehicleId() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "VEHICLE_NOT_AVAILABLE", "Offer has no assigned vehicle.");
        }

        // Strict global lock order: bookings -> driver_profiles -> vehicles -> driver_assignments
        BookingRow booking = lockBooking(discovery.bookingId());
        DriverRow driver = lockDriver(currentDriverId);
        VehicleRow vehicle = lockVehicle(discovery.vehicleId());
        AssignmentRow assignment = lockAssignment(assignmentId);

        if (!"OFFERED".equals(assignment.status())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "OFFER_NOT_ACTIONABLE",
                    "Offer is no longer active (status: " + assignment.status() + ")."
            );
        }
        if (assignment.expired()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "OFFER_EXPIRED", "Delivery offer has expired.");
        }
        if (!DISPATCHABLE_BOOKING_STATUSES.contains(booking.status()) || booking.driverId() != null) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "BOOKING_ALREADY_ASSIGNED",
                    "Booking has already been assigned or is no longer open for dispatch."
            );
        }

        validateDriverEligibleForAssignment(driver, booking.id());
        validateVehicleCompatibleAndAvailable(vehicle, driver.id(), booking);
        validateCashJobsAllowed(driver.id(), booking.id());

        String pickupOtp = String.format(Locale.ROOT, "%04d", 1000 + secureRandom.nextInt(9000));
        String pickupOtpHash = sha256Hex(pickupOtp);

        Instant now = Instant.now();
        jdbc.update(
                "UPDATE public.driver_assignments SET assignment_status = 'ACCEPTED', responded_at = ? WHERE id = ?",
                Timestamp.from(now),
                assignmentId
        );
        jdbc.update(
                "UPDATE public.driver_assignments SET assignment_status = 'EXPIRED', updated_at = NOW() " +
                "WHERE booking_id = ? AND id <> ? AND assignment_status = 'OFFERED'",
                booking.id(),
                assignmentId
        );
        try {
            jdbc.update(
                    "UPDATE public.bookings " +
                    "SET driver_id = ?, vehicle_id = ?, status = 'DRIVER_ASSIGNED'::public.booking_status, " +
                    "pickup_otp_hash = ?, started_at = COALESCE(started_at, NOW()) " +
                    "WHERE id = ?",
                    driver.id(),
                    vehicle.id(),
                    pickupOtpHash,
                    booking.id()
            );
        } catch (BadSqlGrammarException ex) {
            throw rethrowIfMissingMigration14Column("pickup_otp_hash", ex);
        }
        jdbc.update(
                "UPDATE public.driver_profiles SET availability_status = 'ON_TRIP'::public.driver_availability WHERE id = ?",
                driver.id()
        );
        jdbc.update(
                "UPDATE public.vehicles SET is_available = FALSE WHERE id = ?",
                vehicle.id()
        );
        jdbc.update(
                "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                "VALUES (?, ?::public.booking_status, 'DRIVER_ASSIGNED'::public.booking_status, ?, ?)",
                booking.id(),
                booking.status(),
                authenticatedUserId,
                "Driver accepted delivery offer"
        );
        recordDispatchEvent(
                booking.id(),
                assignmentId,
                "OFFER_ACCEPTED",
                Map.of("driverId", driver.id().toString(), "vehicleId", vehicle.id().toString()),
                authenticatedUserId
        );
        notifyCustomerPickupOtp(booking.id(), booking.bookingNumber(), pickupOtp);
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "dispatch:accepted:" + assignmentId,
                        "DRIVER_ACCEPTED_BOOKING",
                        com.logistics.platform.events.AdminEventCategory.BOOKINGS,
                        authenticatedUserId,
                        "DRIVER",
                        booking.id(),
                        "BOOKING",
                        booking.id(),
                        "Driver Accepted Booking — " + booking.bookingNumber(),
                        "Driver " + driver.id() + " accepted booking " + booking.bookingNumber() + ".",
                        "/super-admin/bookings",
                        Map.of("bookingNumber", booking.bookingNumber(), "driverId", driver.id().toString())
                )
        );

        return new DispatchResultResponse(
                booking.id(),
                booking.bookingNumber(),
                BookingStatus.DRIVER_ASSIGNED.name(),
                assignmentId,
                driver.id(),
                vehicle.id(),
                "ACCEPTED",
                "OFFER_ACCEPTED",
                now
        );
    }

    @Override
    @Transactional
    public DispatchResultResponse declineOffer(UUID assignmentId, String reason, UUID authenticatedUserId) {
        UUID currentDriverId = resolveDriverProfileId(authenticatedUserId);
        AssignmentDiscovery discovery = discoverAssignment(assignmentId);
        if (!discovery.driverId().equals(currentDriverId)) {
            throw new ForbiddenException("You do not own this delivery offer.");
        }

        // Strict global lock order: bookings -> driver_assignments
        BookingRow booking = lockBooking(discovery.bookingId());
        AssignmentRow assignment = lockAssignment(assignmentId);

        if (!"OFFERED".equals(assignment.status())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "OFFER_NOT_ACTIONABLE",
                    "Offer is no longer active (status: " + assignment.status() + ")."
            );
        }
        if (assignment.expired()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "OFFER_EXPIRED", "Delivery offer has expired.");
        }

        String cleanReason = trimToNull(reason);
        Instant now = Instant.now();
        jdbc.update(
                "UPDATE public.driver_assignments SET assignment_status = 'REJECTED', responded_at = ?, notes = ? WHERE id = ?",
                Timestamp.from(now),
                cleanReason,
                assignmentId
        );
        recordDispatchEvent(
                booking.id(),
                assignmentId,
                "OFFER_DECLINED",
                Map.of("driverId", currentDriverId.toString(), "reason", cleanReason != null ? cleanReason : ""),
                authenticatedUserId
        );
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                new com.logistics.platform.events.OperationalEventRequest(
                        "dispatch:declined:" + assignmentId,
                        "DRIVER_DECLINED_OFFER",
                        com.logistics.platform.events.AdminEventCategory.BOOKINGS,
                        "WARNING",
                        authenticatedUserId,
                        "DRIVER",
                        booking.id(),
                        "BOOKING",
                        booking.id(),
                        "Driver Declined Offer — " + booking.bookingNumber(),
                        "Driver " + currentDriverId + " declined booking " + booking.bookingNumber() + (cleanReason != null ? ". Reason: " + cleanReason : "."),
                        "/super-admin/bookings",
                        Map.of("bookingNumber", booking.bookingNumber(), "driverId", currentDriverId.toString())
                )
        );

        if (DISPATCHABLE_BOOKING_STATUSES.contains(booking.status())
                && booking.driverId() == null
                && booking.serviceZoneId() != null) {
            List<String> cities = jdbc.query(
                    "SELECT city FROM public.service_zones WHERE id = ? AND is_active = TRUE",
                    (rs, i) -> rs.getString("city"),
                    booking.serviceZoneId()
            );
            if (!cities.isEmpty()) {
                offerNextCandidateLocked(booking, cities.getFirst(), authenticatedUserId);
            }
        }

        return new DispatchResultResponse(
                booking.id(),
                booking.bookingNumber(),
                booking.status(),
                assignmentId,
                currentDriverId,
                assignment.vehicleId(),
                "REJECTED",
                "OFFER_DECLINED",
                now
        );
    }

    @Override
    public int expireStaleOffers() {
        List<ExpiredOfferCandidate> stale = jdbc.query(
                "SELECT id, booking_id FROM public.driver_assignments " +
                "WHERE assignment_status = 'OFFERED' AND expires_at <= NOW() " +
                "ORDER BY expires_at ASC LIMIT ?",
                (rs, i) -> new ExpiredOfferCandidate(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class)
                ),
                EXPIRY_BATCH_LIMIT
        );

        int expiredCount = 0;
        for (ExpiredOfferCandidate candidate : stale) {
            Boolean processed = transactionTemplate.execute(status -> expireSingleOffer(candidate));
            if (Boolean.TRUE.equals(processed)) {
                expiredCount++;
            }
        }
        return expiredCount;
    }

    private boolean expireSingleOffer(ExpiredOfferCandidate candidate) {
        // Strict global lock order: bookings -> driver_assignments
        BookingRow booking = lockBooking(candidate.bookingId());
        AssignmentRow assignment = lockAssignment(candidate.assignmentId());

        if (!"OFFERED".equals(assignment.status()) || !assignment.expired()) {
            return false;
        }

        jdbc.update(
                "UPDATE public.driver_assignments SET assignment_status = 'EXPIRED', responded_at = NOW() WHERE id = ?",
                assignment.id()
        );
        recordDispatchEvent(
                booking.id(),
                assignment.id(),
                "OFFER_EXPIRED",
                Map.of("driverId", assignment.driverId().toString()),
                null
        );
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                new com.logistics.platform.events.OperationalEventRequest(
                        "dispatch:expired:" + assignment.id(),
                        "DISPATCH_OFFER_EXPIRED",
                        com.logistics.platform.events.AdminEventCategory.SYSTEM_ALERTS,
                        "WARNING",
                        null,
                        "SYSTEM",
                        booking.id(),
                        "BOOKING",
                        booking.id(),
                        "Dispatch Offer Expired — " + booking.bookingNumber(),
                        "Offer to driver " + assignment.driverId() + " expired for booking " + booking.bookingNumber() + ".",
                        "/super-admin/bookings",
                        Map.of("bookingNumber", booking.bookingNumber(), "driverId", assignment.driverId().toString())
                )
        );

        if (DISPATCHABLE_BOOKING_STATUSES.contains(booking.status())
                && booking.driverId() == null
                && booking.serviceZoneId() != null) {
            List<UUID> activeOffers = jdbc.query(
                    "SELECT id FROM public.driver_assignments " +
                    "WHERE booking_id = ? AND assignment_status = 'OFFERED' AND expires_at > NOW()",
                    (rs, i) -> rs.getObject("id", UUID.class),
                    booking.id()
            );
            if (activeOffers.isEmpty()) {
                List<String> cities = jdbc.query(
                        "SELECT city FROM public.service_zones WHERE id = ? AND is_active = TRUE",
                        (rs, i) -> rs.getString("city"),
                        booking.serviceZoneId()
                );
                if (!cities.isEmpty()) {
                    offerNextCandidateLocked(booking, cities.getFirst(), null);
                }
            }
        }
        return true;
    }

    @Override
    @Transactional
    public DispatchResultResponse adminAssignOrReassign(UUID bookingId, AdminAssignDriverRequest request, UUID adminUserId) {
        // Unlocked discovery read to determine old driver/vehicle for deterministic lock ordering
        BookingDiscovery discovery = discoverBooking(bookingId);

        // Strict global lock order: bookings -> driver_profiles (UUID order) -> vehicles (UUID order)
        BookingRow booking = lockBooking(bookingId);
        if (!Objects.equals(discovery.driverId(), booking.driverId())
                || !Objects.equals(discovery.vehicleId(), booking.vehicleId())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "BOOKING_STATE_CHANGED",
                    "Booking assignment state changed concurrently; please retry."
            );
        }
        if (!ASSIGNABLE_BOOKING_STATUSES.contains(booking.status())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "BOOKING_NOT_ASSIGNABLE",
                    "Booking in status " + booking.status() + " cannot be manually assigned."
            );
        }

        Map<UUID, DriverRow> lockedDrivers = lockDriversInUuidOrder(discovery.driverId(), request.driverId());
        Map<UUID, VehicleRow> lockedVehicles = lockVehiclesInUuidOrder(discovery.vehicleId(), request.vehicleId());

        DriverRow targetDriver = lockedDrivers.get(request.driverId());
        VehicleRow targetVehicle = lockedVehicles.get(request.vehicleId());

        boolean isReassignment = booking.driverId() != null || booking.vehicleId() != null;
        if (isReassignment && booking.driverId() != null && booking.driverId().equals(targetDriver.id())
                && booking.vehicleId() != null && booking.vehicleId().equals(targetVehicle.id())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "SAME_DRIVER_AND_VEHICLE",
                    "Booking is already assigned to the specified driver and vehicle."
            );
        }

        boolean driverChanged = booking.driverId() == null || !booking.driverId().equals(targetDriver.id());
        boolean vehicleChanged = booking.vehicleId() == null || !booking.vehicleId().equals(targetVehicle.id());

        if (driverChanged) {
            validateDriverEligibleForAssignment(targetDriver, booking.id());
            validateCashJobsAllowed(targetDriver.id(), booking.id());
        }
        if (vehicleChanged) {
            validateVehicleCompatibleAndAvailable(targetVehicle, targetDriver.id(), booking);
        }

        String cleanReason = trimToNull(request.reason());
        if (isReassignment) {
            jdbc.update(
                    "UPDATE public.driver_assignments SET assignment_status = 'UNASSIGNED', notes = COALESCE(?, notes) " +
                    "WHERE booking_id = ? AND assignment_status = 'ACCEPTED'",
                    cleanReason,
                    booking.id()
            );
            releasePreviousDriverAndVehicle(
                    driverChanged ? booking.driverId() : null,
                    vehicleChanged ? booking.vehicleId() : null,
                    booking.id()
            );
        }

        jdbc.update(
                "UPDATE public.driver_assignments SET assignment_status = 'EXPIRED', updated_at = NOW() " +
                "WHERE booking_id = ? AND assignment_status = 'OFFERED'",
                booking.id()
        );

        Instant now = Instant.now();
        UUID assignmentId = jdbc.queryForObject(
                "INSERT INTO public.driver_assignments (" +
                "booking_id, driver_id, vehicle_id, assignment_status, offered_at, responded_at, notes" +
                ") VALUES (?, ?, ?, 'ACCEPTED', ?, ?, ?) RETURNING id",
                UUID.class,
                booking.id(),
                targetDriver.id(),
                targetVehicle.id(),
                Timestamp.from(now),
                Timestamp.from(now),
                cleanReason
        );

        String pickupOtp = null;
        if (driverChanged) {
            pickupOtp = String.format(Locale.ROOT, "%04d", 1000 + secureRandom.nextInt(9000));
            String pickupOtpHash = sha256Hex(pickupOtp);
            try {
                jdbc.update(
                        "UPDATE public.bookings " +
                        "SET driver_id = ?, vehicle_id = ?, status = 'DRIVER_ASSIGNED'::public.booking_status, " +
                        "pickup_otp_hash = ?, started_at = COALESCE(started_at, NOW()) " +
                        "WHERE id = ?",
                        targetDriver.id(),
                        targetVehicle.id(),
                        pickupOtpHash,
                        booking.id()
                );
            } catch (BadSqlGrammarException ex) {
                throw rethrowIfMissingMigration14Column("pickup_otp_hash", ex);
            }
        } else {
            jdbc.update(
                    "UPDATE public.bookings SET driver_id = ?, vehicle_id = ?, status = 'DRIVER_ASSIGNED'::public.booking_status " +
                    "WHERE id = ?",
                    targetDriver.id(),
                    targetVehicle.id(),
                    booking.id()
            );
        }
        jdbc.update(
                "UPDATE public.driver_profiles SET availability_status = 'ON_TRIP'::public.driver_availability WHERE id = ?",
                targetDriver.id()
        );
        jdbc.update(
                "UPDATE public.vehicles SET is_available = FALSE WHERE id = ?",
                targetVehicle.id()
        );
        jdbc.update(
                "INSERT INTO public.booking_status_history (booking_id, from_status, to_status, changed_by, reason) " +
                "VALUES (?, ?::public.booking_status, 'DRIVER_ASSIGNED'::public.booking_status, ?, ?)",
                booking.id(),
                booking.status(),
                adminUserId,
                cleanReason != null ? cleanReason : (isReassignment ? "Admin reassigned driver" : "Admin assigned driver")
        );

        String eventType = isReassignment ? "ADMIN_REASSIGNED" : "ADMIN_ASSIGNED";
        recordDispatchEvent(
                booking.id(),
                assignmentId,
                eventType,
                Map.of("driverId", targetDriver.id().toString(), "vehicleId", targetVehicle.id().toString()),
                adminUserId
        );
        com.logistics.platform.events.OperationalEventService.emit(
                jdbc,
                com.logistics.platform.events.OperationalEventRequest.info(
                        "dispatch:" + eventType.toLowerCase(Locale.ROOT) + ":" + assignmentId,
                        eventType,
                        com.logistics.platform.events.AdminEventCategory.BOOKINGS,
                        adminUserId,
                        "SUPER_ADMIN",
                        booking.id(),
                        "BOOKING",
                        booking.id(),
                        (isReassignment ? "Booking Reassigned — " : "Driver Assigned — ") + booking.bookingNumber(),
                        "Booking " + booking.bookingNumber() + (isReassignment ? " reassigned to " : " assigned to ") + "driver " + targetDriver.id() + ".",
                        "/super-admin/bookings",
                        Map.of("bookingNumber", booking.bookingNumber(), "driverId", targetDriver.id().toString(), "reassigned", isReassignment)
                )
        );
        if (pickupOtp != null) {
            notifyCustomerPickupOtp(booking.id(), booking.bookingNumber(), pickupOtp);
        }

        return new DispatchResultResponse(
                booking.id(),
                booking.bookingNumber(),
                BookingStatus.DRIVER_ASSIGNED.name(),
                assignmentId,
                targetDriver.id(),
                targetVehicle.id(),
                "ACCEPTED",
                eventType,
                now
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<DispatchResultResponse> listBookingAssignments(UUID bookingId) {
        discoverBooking(bookingId);
        return jdbc.query(
                "SELECT da.id AS assignment_id, da.booking_id, b.booking_number, b.status::TEXT AS booking_status, " +
                "da.driver_id, da.vehicle_id, da.assignment_status, COALESCE(da.responded_at, da.offered_at) AS ts " +
                "FROM public.driver_assignments da " +
                "JOIN public.bookings b ON b.id = da.booking_id " +
                "WHERE da.booking_id = ? ORDER BY da.offered_at DESC",
                (rs, i) -> new DispatchResultResponse(
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("booking_number"),
                        rs.getString("booking_status"),
                        rs.getObject("assignment_id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getObject("vehicle_id", UUID.class),
                        rs.getString("assignment_status"),
                        null,
                        toInstant(rs.getTimestamp("ts"))
                ),
                bookingId
        );
    }

    private DispatchResultResponse offerNextCandidateLocked(BookingRow booking, String city, UUID actorUserId) {
        boolean codBooking = isCodBooking(booking.id());
        String cashBlockedClause = codBooking ? "  AND dp.cash_jobs_blocked = FALSE " : "";
        List<CandidatePair> candidates;
        try {
            candidates = jdbc.query(
                    "SELECT dp.id AS driver_id, v.id AS vehicle_id " +
                    "FROM public.driver_profiles dp " +
                    "JOIN public.vehicles v ON v.driver_id = dp.id " +
                    "WHERE dp.kyc_status = 'APPROVED'::public.kyc_status " +
                    "  AND dp.availability_status = 'ONLINE'::public.driver_availability " +
                    "  AND dp.is_active = TRUE " +
                    cashBlockedClause +
                    "  AND LOWER(dp.operating_city) = LOWER(?) " +
                    "  AND v.category_id = ? " +
                    "  AND v.compliance_status = 'APPROVED'::public.kyc_status " +
                    "  AND v.is_available = TRUE " +
                    "  AND v.is_active = TRUE " +
                    "  AND (?::NUMERIC IS NULL OR v.payload_capacity_kg >= ?::NUMERIC) " +
                    "  AND NOT EXISTS (" +
                    "      SELECT 1 FROM public.driver_assignments da " +
                    "      WHERE da.booking_id = ? AND da.driver_id = dp.id " +
                    "        AND da.assignment_status IN ('OFFERED', 'REJECTED', 'EXPIRED')" +
                    "  ) " +
                    "  AND NOT EXISTS (" +
                    "      SELECT 1 FROM public.bookings b_active " +
                    "      WHERE b_active.driver_id = dp.id " +
                    "        AND b_active.status IN (" +
                    "            'DRIVER_ASSIGNED'::public.booking_status, " +
                    "            'DRIVER_ARRIVED_PICKUP'::public.booking_status, " +
                    "            'LOADING'::public.booking_status, " +
                    "            'IN_TRANSIT'::public.booking_status, " +
                    "            'ARRIVED_DROP'::public.booking_status" +
                    "        )" +
                    "  ) " +
                    "ORDER BY dp.rating_avg DESC, dp.completed_trips_count DESC, v.created_at ASC " +
                    "LIMIT 1",
                    (rs, i) -> new CandidatePair(
                            rs.getObject("driver_id", UUID.class),
                            rs.getObject("vehicle_id", UUID.class)
                    ),
                    city,
                    booking.vehicleCategoryId(),
                    booking.estimatedWeightKg(),
                    booking.estimatedWeightKg(),
                    booking.id()
            );
        } catch (BadSqlGrammarException ex) {
            throw rethrowIfMissingMigration14Column("cash_jobs_blocked", ex);
        }

        Instant now = Instant.now();
        if (candidates.isEmpty()) {
            recordDispatchEvent(booking.id(), null, "NO_CANDIDATES_FOUND", Map.of("city", city), actorUserId);
            return new DispatchResultResponse(
                    booking.id(),
                    booking.bookingNumber(),
                    BookingStatus.SEARCHING_DRIVER.name(),
                    null,
                    null,
                    null,
                    null,
                    "NO_CANDIDATES_FOUND",
                    now
            );
        }

        CandidatePair pair = candidates.getFirst();
        DriverRow driver = lockDriver(pair.driverId());
        VehicleRow vehicle = lockVehicle(pair.vehicleId());
        validateDriverEligibleForAssignment(driver, booking.id());
        validateVehicleCompatibleAndAvailable(vehicle, driver.id(), booking);

        UUID assignmentId = jdbc.queryForObject(
                "INSERT INTO public.driver_assignments (" +
                "booking_id, driver_id, vehicle_id, assignment_status, expires_at" +
                ") VALUES (?, ?, ?, 'OFFERED', NOW() + INTERVAL '60 seconds') RETURNING id",
                UUID.class,
                booking.id(),
                driver.id(),
                vehicle.id()
        );

        recordDispatchEvent(
                booking.id(),
                assignmentId,
                "OFFER_CREATED",
                Map.of("driverId", driver.id().toString(), "vehicleId", vehicle.id().toString()),
                actorUserId
        );

        return new DispatchResultResponse(
                booking.id(),
                booking.bookingNumber(),
                BookingStatus.SEARCHING_DRIVER.name(),
                assignmentId,
                driver.id(),
                vehicle.id(),
                "OFFERED",
                "OFFER_CREATED",
                now
        );
    }

    private void expireStaleOffersForBookingLocked(UUID bookingId, UUID actorUserId) {
        List<AssignmentRow> stale = jdbc.query(
                "SELECT id, booking_id, driver_id, vehicle_id, assignment_status, (expires_at <= NOW()) AS expired " +
                "FROM public.driver_assignments " +
                "WHERE booking_id = ? AND assignment_status = 'OFFERED' AND expires_at <= NOW() FOR UPDATE",
                (rs, i) -> new AssignmentRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getObject("vehicle_id", UUID.class),
                        rs.getString("assignment_status"),
                        rs.getBoolean("expired")
                ),
                bookingId
        );
        for (AssignmentRow row : stale) {
            jdbc.update(
                    "UPDATE public.driver_assignments SET assignment_status = 'EXPIRED', responded_at = NOW() WHERE id = ?",
                    row.id()
            );
            recordDispatchEvent(
                    bookingId,
                    row.id(),
                    "OFFER_EXPIRED",
                    Map.of("driverId", row.driverId().toString()),
                    actorUserId
            );
        }
    }

    private void releasePreviousDriverAndVehicle(UUID oldDriverId, UUID oldVehicleId, UUID currentBookingId) {
        if (oldDriverId != null) {
            List<UUID> otherDriverBookings = jdbc.query(
                    "SELECT id FROM public.bookings WHERE driver_id = ? AND id <> ? AND status IN (" +
                    "'DRIVER_ASSIGNED'::public.booking_status, 'DRIVER_ARRIVED_PICKUP'::public.booking_status, " +
                    "'LOADING'::public.booking_status, 'IN_TRANSIT'::public.booking_status, 'ARRIVED_DROP'::public.booking_status)",
                    (rs, i) -> rs.getObject("id", UUID.class),
                    oldDriverId,
                    currentBookingId
            );
            if (otherDriverBookings.isEmpty()) {
                jdbc.update(
                        "UPDATE public.driver_profiles SET availability_status = 'ONLINE'::public.driver_availability WHERE id = ?",
                        oldDriverId
                );
            }
        }
        if (oldVehicleId != null) {
            List<UUID> otherVehicleBookings = jdbc.query(
                    "SELECT id FROM public.bookings WHERE vehicle_id = ? AND id <> ? AND status IN (" +
                    "'DRIVER_ASSIGNED'::public.booking_status, 'DRIVER_ARRIVED_PICKUP'::public.booking_status, " +
                    "'LOADING'::public.booking_status, 'IN_TRANSIT'::public.booking_status, 'ARRIVED_DROP'::public.booking_status)",
                    (rs, i) -> rs.getObject("id", UUID.class),
                    oldVehicleId,
                    currentBookingId
            );
            if (otherVehicleBookings.isEmpty()) {
                jdbc.update("UPDATE public.vehicles SET is_available = TRUE WHERE id = ?", oldVehicleId);
            }
        }
    }

    private void validateDriverEligibleForAssignment(DriverRow driver, UUID targetBookingId) {
        if (!driver.isActive() || !"APPROVED".equals(driver.kycStatus())) {
            throw new ForbiddenException("Driver is not active and KYC-approved.");
        }
        if (!"ONLINE".equals(driver.availabilityStatus())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "DRIVER_NOT_AVAILABLE",
                    "Driver is not currently ONLINE (status: " + driver.availabilityStatus() + ")."
            );
        }
        List<UUID> activeBookings = jdbc.query(
                "SELECT id FROM public.bookings WHERE driver_id = ? AND id <> ? AND status IN (" +
                "'DRIVER_ASSIGNED'::public.booking_status, 'DRIVER_ARRIVED_PICKUP'::public.booking_status, " +
                "'LOADING'::public.booking_status, 'IN_TRANSIT'::public.booking_status, 'ARRIVED_DROP'::public.booking_status)",
                (rs, i) -> rs.getObject("id", UUID.class),
                driver.id(),
                targetBookingId
        );
        if (!activeBookings.isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "DRIVER_NOT_AVAILABLE",
                    "Driver is already assigned to another active booking."
            );
        }
    }

    private void validateVehicleCompatibleAndAvailable(VehicleRow vehicle, UUID expectedDriverId, BookingRow booking) {
        if (!vehicle.driverId().equals(expectedDriverId)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "VEHICLE_DRIVER_MISMATCH",
                    "Selected vehicle does not belong to the assigned driver."
            );
        }
        if (!vehicle.categoryId().equals(booking.vehicleCategoryId())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "VEHICLE_INCOMPATIBLE",
                    "Vehicle category does not match the booking's required category."
            );
        }
        if (booking.estimatedWeightKg() != null
                && vehicle.payloadCapacityKg().compareTo(booking.estimatedWeightKg()) < 0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "VEHICLE_INCOMPATIBLE",
                    "Vehicle payload capacity is below the booking's estimated weight."
            );
        }
        if (!vehicle.isActive() || !"APPROVED".equals(vehicle.complianceStatus()) || !vehicle.isAvailable()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "VEHICLE_NOT_AVAILABLE",
                    "Vehicle is not active, compliant, and available."
            );
        }
    }

    private String requireActiveBookingZoneCity(UUID serviceZoneId) {
        if (serviceZoneId == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "BOOKING_SERVICE_ZONE_REQUIRED",
                    "Booking must have an assigned service zone before dispatch."
            );
        }
        List<String> cities = jdbc.query(
                "SELECT city FROM public.service_zones WHERE id = ? AND is_active = TRUE",
                (rs, i) -> rs.getString("city"),
                serviceZoneId
        );
        if (cities.isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "SERVICE_ZONE_INACTIVE",
                    "Booking service zone is missing or inactive."
            );
        }
        return cities.getFirst();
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

    private BookingDiscovery discoverBooking(UUID bookingId) {
        List<BookingDiscovery> rows = jdbc.query(
                "SELECT id, driver_id, vehicle_id FROM public.bookings WHERE id = ?",
                (rs, i) -> new BookingDiscovery(
                        rs.getObject("id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getObject("vehicle_id", UUID.class)
                ),
                bookingId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        return rows.getFirst();
    }

    private AssignmentDiscovery discoverAssignment(UUID assignmentId) {
        List<AssignmentDiscovery> rows = jdbc.query(
                "SELECT id, booking_id, driver_id, vehicle_id FROM public.driver_assignments WHERE id = ?",
                (rs, i) -> new AssignmentDiscovery(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getObject("vehicle_id", UUID.class)
                ),
                assignmentId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Driver assignment not found: " + assignmentId);
        }
        return rows.getFirst();
    }

    private BookingRow lockBooking(UUID bookingId) {
        List<BookingRow> rows = jdbc.query(
                "SELECT id, booking_number, status::TEXT AS status, driver_id, vehicle_id, " +
                "vehicle_category_id, service_zone_id, estimated_weight_kg " +
                "FROM public.bookings WHERE id = ? FOR UPDATE",
                (rs, i) -> new BookingRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("booking_number"),
                        rs.getString("status"),
                        rs.getObject("driver_id", UUID.class),
                        rs.getObject("vehicle_id", UUID.class),
                        rs.getObject("vehicle_category_id", UUID.class),
                        rs.getObject("service_zone_id", UUID.class),
                        rs.getBigDecimal("estimated_weight_kg")
                ),
                bookingId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
        return rows.getFirst();
    }

    private Map<UUID, DriverRow> lockDriversInUuidOrder(UUID firstId, UUID secondId) {
        List<UUID> ordered = distinctOrderedUuids(firstId, secondId);
        Map<UUID, DriverRow> map = new LinkedHashMap<>();
        for (UUID id : ordered) {
            map.put(id, lockDriver(id));
        }
        return map;
    }

    private Map<UUID, VehicleRow> lockVehiclesInUuidOrder(UUID firstId, UUID secondId) {
        List<UUID> ordered = distinctOrderedUuids(firstId, secondId);
        Map<UUID, VehicleRow> map = new LinkedHashMap<>();
        for (UUID id : ordered) {
            map.put(id, lockVehicle(id));
        }
        return map;
    }

    private static List<UUID> distinctOrderedUuids(UUID a, UUID b) {
        if (a == null && b == null) return List.of();
        if (a == null) return List.of(b);
        if (b == null || a.equals(b)) return List.of(a);
        return a.compareTo(b) <= 0 ? List.of(a, b) : List.of(b, a);
    }

    private DriverRow lockDriver(UUID driverId) {
        List<DriverRow> rows = jdbc.query(
                "SELECT id, kyc_status::TEXT AS kyc_status, availability_status::TEXT AS availability_status, is_active " +
                "FROM public.driver_profiles WHERE id = ? FOR UPDATE",
                (rs, i) -> new DriverRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("kyc_status"),
                        rs.getString("availability_status"),
                        rs.getBoolean("is_active")
                ),
                driverId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Driver profile not found: " + driverId);
        }
        return rows.getFirst();
    }

    private VehicleRow lockVehicle(UUID vehicleId) {
        List<VehicleRow> rows = jdbc.query(
                "SELECT id, driver_id, category_id, payload_capacity_kg, compliance_status::TEXT AS compliance_status, " +
                "is_available, is_active FROM public.vehicles WHERE id = ? FOR UPDATE",
                (rs, i) -> new VehicleRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getObject("category_id", UUID.class),
                        rs.getBigDecimal("payload_capacity_kg"),
                        rs.getString("compliance_status"),
                        rs.getBoolean("is_available"),
                        rs.getBoolean("is_active")
                ),
                vehicleId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Vehicle not found: " + vehicleId);
        }
        return rows.getFirst();
    }

    private AssignmentRow lockAssignment(UUID assignmentId) {
        List<AssignmentRow> rows = jdbc.query(
                "SELECT id, booking_id, driver_id, vehicle_id, assignment_status, " +
                "(expires_at IS NOT NULL AND expires_at <= NOW()) AS expired " +
                "FROM public.driver_assignments WHERE id = ? FOR UPDATE",
                (rs, i) -> new AssignmentRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getObject("vehicle_id", UUID.class),
                        rs.getString("assignment_status"),
                        rs.getBoolean("expired")
                ),
                assignmentId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Driver assignment not found: " + assignmentId);
        }
        return rows.getFirst();
    }

    private void recordDispatchEvent(
            UUID bookingId,
            UUID assignmentId,
            String eventType,
            Map<String, Object> payload,
            UUID createdBy
    ) {
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            json = "{}";
        }
        jdbc.update(
                "INSERT INTO public.dispatch_events (booking_id, assignment_id, event_type, payload, created_by) " +
                "VALUES (?, ?, ?, ?::jsonb, ?)",
                bookingId,
                assignmentId,
                eventType,
                json,
                createdBy
        );
    }

    private String offerSelectSql(String whereClause) {
        return "SELECT da.id AS assignment_id, da.booking_id, b.booking_number, da.assignment_status, " +
                "da.vehicle_id, vc.code AS vehicle_category, b.estimated_weight_kg, b.estimated_distance_km, " +
                "b.estimated_duration_min, b.quoted_amount_inr, b.currency, da.offered_at, da.expires_at " +
                "FROM public.driver_assignments da " +
                "JOIN public.bookings b ON b.id = da.booking_id " +
                "JOIN public.vehicle_categories vc ON vc.id = b.vehicle_category_id " + whereClause;
    }

    private DriverOfferResponse mapOfferHeader(ResultSet rs, int i) throws SQLException {
        return new DriverOfferResponse(
                rs.getObject("assignment_id", UUID.class),
                rs.getObject("booking_id", UUID.class),
                rs.getString("booking_number"),
                rs.getString("assignment_status"),
                rs.getObject("vehicle_id", UUID.class),
                rs.getString("vehicle_category"),
                rs.getBigDecimal("estimated_weight_kg"),
                rs.getBigDecimal("estimated_distance_km"),
                (Integer) rs.getObject("estimated_duration_min"),
                rs.getBigDecimal("quoted_amount_inr"),
                rs.getString("currency"),
                null,
                null,
                toInstant(rs.getTimestamp("offered_at")),
                toInstant(rs.getTimestamp("expires_at"))
        );
    }

    private DriverOfferResponse enrichOfferStops(DriverOfferResponse header) {
        List<StopRow> stops = jdbc.query(
                "SELECT stop_type::TEXT AS stop_type, address_line, landmark, latitude, longitude " +
                "FROM public.booking_stops WHERE booking_id = ? ORDER BY sequence_order ASC",
                (rs, i) -> new StopRow(
                        rs.getString("stop_type"),
                        rs.getString("address_line"),
                        rs.getString("landmark"),
                        rs.getDouble("latitude"),
                        rs.getDouble("longitude")
                ),
                header.bookingId()
        );
        OfferStopSummary pickup = null;
        OfferStopSummary drop = null;
        for (StopRow stop : stops) {
            OfferStopSummary summary = new OfferStopSummary(
                    stop.addressLine(), stop.landmark(), stop.latitude(), stop.longitude()
            );
            if ("PICKUP".equals(stop.stopType())) {
                pickup = summary;
            } else if ("DROP".equals(stop.stopType())) {
                drop = summary;
            }
        }
        return new DriverOfferResponse(
                header.assignmentId(),
                header.bookingId(),
                header.bookingNumber(),
                header.assignmentStatus(),
                header.vehicleId(),
                header.vehicleCategory(),
                header.estimatedWeightKg(),
                header.estimatedDistanceKm(),
                header.estimatedDurationMin(),
                header.quotedAmountInr(),
                header.currency(),
                pickup,
                drop,
                header.offeredAt(),
                header.expiresAt()
        );
    }

    private void validateCashJobsAllowed(UUID driverId, UUID bookingId) {
        List<Boolean> blockedRows;
        try {
            blockedRows = jdbc.query(
                    "SELECT cash_jobs_blocked FROM public.driver_profiles WHERE id = ?",
                    (rs, i) -> rs.getBoolean("cash_jobs_blocked"),
                    driverId
            );
        } catch (BadSqlGrammarException ex) {
            throw rethrowIfMissingMigration14Column("cash_jobs_blocked", ex);
        }
        boolean cashJobsBlocked = !blockedRows.isEmpty() && Boolean.TRUE.equals(blockedRows.getFirst());
        if (!cashJobsBlocked) {
            return;
        }
        if (isCodBooking(bookingId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "CASH_JOBS_BLOCKED",
                    "Cash-on-delivery orders are blocked until unpaid cash commission is settled."
            );
        }
    }

    private boolean isCodBooking(UUID bookingId) {
        List<String> methods = jdbc.query(
                "SELECT payment_method::TEXT AS payment_method " +
                "FROM public.payments WHERE booking_id = ? ORDER BY created_at DESC LIMIT 1",
                (rs, i) -> rs.getString("payment_method"),
                bookingId
        );
        return !methods.isEmpty() && "CASH_ON_DELIVERY".equals(methods.getFirst());
    }

    private void notifyCustomerPickupOtp(UUID bookingId, String bookingNumber, String pickupOtp) {
        List<UUID> customerUserIds = jdbc.query(
                "SELECT cp.user_id FROM public.bookings b " +
                "JOIN public.customer_profiles cp ON cp.id = b.customer_id " +
                "WHERE b.id = ?",
                (rs, i) -> rs.getObject("user_id", UUID.class),
                bookingId
        );
        if (customerUserIds.isEmpty() || customerUserIds.getFirst() == null) {
            return;
        }
        UUID customerUserId = customerUserIds.getFirst();
        String bookingRef = bookingNumber != null ? bookingNumber : bookingId.toString();
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(Map.of(
                    "bookingNumber", bookingRef,
                    "pickupOtp", pickupOtp
            ));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize pickup OTP notification metadata.", ex);
        }
        jdbc.update(
                "INSERT INTO public.notifications (" +
                "recipient_id, booking_id, channel, category, title, body, metadata" +
                ") VALUES (?, ?, 'IN_APP', 'PICKUP_OTP', ?, ?, ?::jsonb)",
                customerUserId,
                bookingId,
                "Pickup verification code for " + bookingRef,
                "Share Pickup Code " + pickupOtp + " with your delivery partner when they arrive at pickup.",
                payloadJson
        );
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
            log.warn("Missing Migration 14 column '{}' detected during dispatch operation.", columnName, cause);
            return new ApiException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "SCHEMA_MIGRATION_REQUIRED",
                    "Required database schema column is missing (" + columnName + "). Apply canonical Migration 14 before enabling dispatch acceptance."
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

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private record BookingDiscovery(UUID id, UUID driverId, UUID vehicleId) {
    }

    private record AssignmentDiscovery(UUID id, UUID bookingId, UUID driverId, UUID vehicleId) {
    }

    private record BookingRow(
            UUID id,
            String bookingNumber,
            String status,
            UUID driverId,
            UUID vehicleId,
            UUID vehicleCategoryId,
            UUID serviceZoneId,
            BigDecimal estimatedWeightKg
    ) {
    }

    private record DriverRow(UUID id, String kycStatus, String availabilityStatus, boolean isActive) {
    }

    private record VehicleRow(
            UUID id,
            UUID driverId,
            UUID categoryId,
            BigDecimal payloadCapacityKg,
            String complianceStatus,
            boolean isAvailable,
            boolean isActive
    ) {
    }

    private record AssignmentRow(
            UUID id,
            UUID bookingId,
            UUID driverId,
            UUID vehicleId,
            String status,
            boolean expired
    ) {
    }

    private record CandidatePair(UUID driverId, UUID vehicleId) {
    }

    private record ExpiredOfferCandidate(UUID assignmentId, UUID bookingId) {
    }

    private record StopRow(String stopType, String addressLine, String landmark, double latitude, double longitude) {
    }
}
