package com.logistics.platform;

import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse;
import com.logistics.platform.tracking.dto.DriverActiveTripResponse;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest;
import com.logistics.platform.tracking.dto.LocationAckResponse;
import com.logistics.platform.tracking.dto.TripTransitionRequest;
import com.logistics.platform.tracking.exception.PickupOtpRejectedException;
import com.logistics.platform.tracking.service.PostgresTrackingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostgresTrackingServiceTest {

    private JdbcTemplate jdbc;
    private PostgresTrackingService service;

    private final UUID driverUserId = UUID.randomUUID();
    private final UUID otherDriverUserId = UUID.randomUUID();
    private final UUID customerUserId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();
    private final UUID otherDriverId = UUID.randomUUID();
    private final UUID customerProfileId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID bookingId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        service = new PostgresTrackingService(jdbc);
    }

    @Test
    void getActiveTripReturnsNullWhenDriverHasNoActiveBooking() {
        stubDriverLookup(driverUserId, driverId);
        when(jdbc.query(contains("WHERE b.driver_id = ? AND b.status IN"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of());

        assertNull(service.getActiveTrip(driverUserId));
    }

    @Test
    void getActiveTripReturnsMostRecentWhenMultipleActiveBookingsExist() {
        stubDriverLookup(driverUserId, driverId);
        UUID secondBookingId = UUID.randomUUID();
        when(jdbc.query(contains("WHERE b.driver_id = ? AND b.status IN"), anyRowMapper(), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    return List.of(
                            mockBookingRow(mapper, "IN_TRANSIT", driverId, vehicleId),
                            mockBookingRowWithId(mapper, secondBookingId, "DRIVER_ASSIGNED")
                    );
                });
        when(jdbc.query(contains("FROM public.booking_stops"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());

        DriverActiveTripResponse active = service.getActiveTrip(driverUserId);

        assertNotNull(active);
        assertEquals(bookingId, active.bookingId());
        assertEquals("IN_TRANSIT", active.status());
    }

    @Test
    void truncatesOnlyTripEventDescriptionAt300CharsWhilePreservingFullReasonInHistoryAndBooking() {
        for (int length : List.of(300, 301, 500)) {
            String reason = "R".repeat(length);
            String expectedEventDesc = reason.substring(0, Math.min(length, 300));

            stubDriverLookup(driverUserId, driverId);
            stubLockBooking(bookingId, "LOADING", driverId, vehicleId);
            stubLockDriverAndVehicle();
            when(jdbc.query(contains("FROM public.driver_assignments"), anyRowMapper(), eq(bookingId), eq(driverId)))
                    .thenReturn(List.of(UUID.randomUUID()));
            when(jdbc.query(contains("FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                    .thenReturn(List.of());
            when(jdbc.query(contains("FROM public.bookings WHERE vehicle_id = ?"), anyRowMapper(), eq(vehicleId), eq(bookingId)))
                    .thenReturn(List.of());
            stubBookingReload(bookingId, "CANCELLED_BY_DRIVER");
            when(jdbc.query(contains("FROM public.booking_stops"), anyRowMapper(), eq(bookingId)))
                    .thenReturn(List.of());

            service.transitionTrip(
                    bookingId,
                    new TripTransitionRequest(BookingStatus.CANCELLED_BY_DRIVER, reason, 12.97, 77.59),
                    driverUserId
            );

            verify(jdbc).update(contains("SET status = 'CANCELLED_BY_DRIVER'::public.booking_status"), eq(reason), eq(bookingId));
            verify(jdbc).update(contains("INSERT INTO public.booking_status_history"), eq(bookingId), eq("LOADING"), eq("CANCELLED_BY_DRIVER"), eq(driverUserId), eq(reason));
            verify(jdbc).update(contains("INSERT INTO public.trip_tracking_events"), eq(bookingId), eq(driverId), eq("CANCELLED_BY_DRIVER"), eq(expectedEventDesc), eq(12.97), eq(77.59));
            org.mockito.Mockito.reset(jdbc);
        }
    }

    @Test
    void transitionTripRejectsNonAssignedDriver() {
        stubDriverLookup(otherDriverUserId, otherDriverId);
        stubLockBooking(bookingId, "DRIVER_ASSIGNED", driverId, vehicleId);

        assertThrows(ForbiddenException.class, () -> service.transitionTrip(
                bookingId,
                new TripTransitionRequest(BookingStatus.DRIVER_ARRIVED_PICKUP, null, 12.97, 77.59),
                otherDriverUserId
        ));
    }

    @Test
    void transitionTripRejectsInvalidJumpAndDuplicateTransition() {
        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "DRIVER_ASSIGNED", driverId, vehicleId);

        ApiException jumpEx = assertThrows(ApiException.class, () -> service.transitionTrip(
                bookingId,
                new TripTransitionRequest(BookingStatus.IN_TRANSIT, null, null, null),
                driverUserId
        ));
        assertEquals(HttpStatus.CONFLICT, jumpEx.getStatus());
        assertEquals("INVALID_TRIP_TRANSITION", jumpEx.getErrorCode());

        stubLockBooking(bookingId, "LOADING", driverId, vehicleId);
        ApiException dupEx = assertThrows(ApiException.class, () -> service.transitionTrip(
                bookingId,
                new TripTransitionRequest(BookingStatus.LOADING, null, null, null),
                driverUserId
        ));
        assertEquals(HttpStatus.CONFLICT, dupEx.getStatus());
        assertEquals("INVALID_TRIP_TRANSITION", dupEx.getErrorCode());
    }

    @Test
    void transitionTripRejectsCancellationOnceInTransit() {
        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "IN_TRANSIT", driverId, vehicleId);

        ApiException ex = assertThrows(ApiException.class, () -> service.transitionTrip(
                bookingId,
                new TripTransitionRequest(BookingStatus.CANCELLED_BY_DRIVER, "Flat tire", null, null),
                driverUserId
        ));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("INVALID_TRIP_TRANSITION", ex.getErrorCode());
    }

    @Test
    void transitionToCompletedRejectsDirectCompletionWithPodRequired() {
        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "ARRIVED_DROP", driverId, vehicleId);

        ApiException ex = assertThrows(ApiException.class, () -> service.transitionTrip(
                bookingId,
                new TripTransitionRequest(BookingStatus.COMPLETED, null, 12.9352, 77.6245),
                driverUserId
        ));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("POD_REQUIRED", ex.getErrorCode());
        verify(jdbc, never()).update(contains("SET status = 'COMPLETED'::public.booking_status"), (Object[]) any());
        verify(jdbc, never()).update(contains("INSERT INTO public.booking_status_history"), any(), any(), any(), any(), any());
    }

    @Test
    void transitionToHeadingToPickupRecordsVirtualMilestoneWithoutMutatingBookingStatus() {
        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "DRIVER_ASSIGNED", driverId, vehicleId);
        when(jdbc.queryForObject(contains("event_type = ?"), eq(Long.class), eq(bookingId), eq("HEADING_TO_PICKUP")))
                .thenReturn(0L);
        when(jdbc.query(contains("FROM public.booking_stops"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());

        DriverActiveTripResponse res = service.transitionTrip(
                bookingId,
                new TripTransitionRequest("HEADING_TO_PICKUP", null, null, 12.97, 77.59),
                driverUserId
        );

        assertEquals("HEADING_TO_PICKUP", res.status());
        assertEquals(List.of("DRIVER_ARRIVED_PICKUP", "CANCELLED_BY_DRIVER"), res.allowedTransitions());
        verify(jdbc).update(contains("INSERT INTO public.trip_tracking_events"), eq(bookingId), eq(driverId), eq("HEADING_TO_PICKUP"), anyString(), eq(12.97), eq(77.59));
        verify(jdbc, never()).update(contains("UPDATE public.bookings SET status"), any(), any());
    }

    @Test
    void transitionToLoadingAcceptsValidOtpAndSetsVerificationTimestamp() throws Exception {
        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "DRIVER_ARRIVED_PICKUP", driverId, vehicleId);
        when(jdbc.query(contains("SELECT pickup_otp_hash FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of(sha256Hex("4821")));
        when(jdbc.queryForObject(contains("FROM public.trip_tracking_events"), eq(Long.class), eq(bookingId), eq("PICKUP_OTP_FAILED")))
                .thenReturn(0L);
        stubLockDriverAndVehicle();
        stubBookingReload(bookingId, "LOADING");
        when(jdbc.query(contains("FROM public.booking_stops"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());

        DriverActiveTripResponse res = service.transitionTrip(
                bookingId,
                new TripTransitionRequest("LOADING", "4821", null, 12.97, 77.64),
                driverUserId
        );

        assertEquals("LOADING", res.status());
        verify(jdbc).update(contains("pickup_otp_verified_at = NOW()"), eq(bookingId));
        verify(jdbc).update(contains("INSERT INTO public.booking_status_history"), eq(bookingId), eq("DRIVER_ARRIVED_PICKUP"), eq("LOADING"), eq(driverUserId), anyString());
    }

    @Test
    void transitionToLoadingRejectsMalformedOtpWithoutRecordingFailureEvent() throws Exception {
        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "DRIVER_ARRIVED_PICKUP", driverId, vehicleId);
        when(jdbc.query(contains("SELECT pickup_otp_hash FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of(sha256Hex("4821")));
        when(jdbc.queryForObject(contains("FROM public.trip_tracking_events"), eq(Long.class), eq(bookingId), eq("PICKUP_OTP_FAILED")))
                .thenReturn(0L);

        ApiException ex = assertThrows(ApiException.class, () -> service.transitionTrip(
                bookingId,
                new TripTransitionRequest("LOADING", "12", null, null, null),
                driverUserId
        ));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("INVALID_PICKUP_OTP", ex.getErrorCode());
        assertFalse(ex instanceof PickupOtpRejectedException);
        verify(jdbc, never()).update(contains("INSERT INTO public.trip_tracking_events"), any(), any(), any(), any(), any(), any());
        verify(jdbc, never()).update(contains("UPDATE public.bookings"), (Object[]) any());
    }

    @Test
    void transitionToLoadingRecordsFailureEventOnWrongOtpWithoutMutatingBusinessState() throws Exception {
        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "DRIVER_ARRIVED_PICKUP", driverId, vehicleId);
        when(jdbc.query(contains("SELECT pickup_otp_hash FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of(sha256Hex("4821")));
        when(jdbc.queryForObject(contains("FROM public.trip_tracking_events"), eq(Long.class), eq(bookingId), eq("PICKUP_OTP_FAILED")))
                .thenReturn(0L);

        PickupOtpRejectedException ex = assertThrows(PickupOtpRejectedException.class, () -> service.transitionTrip(
                bookingId,
                new TripTransitionRequest("LOADING", "9999", null, 12.97, 77.64),
                driverUserId
        ));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("INVALID_PICKUP_OTP", ex.getErrorCode());
        verify(jdbc).update(contains("INSERT INTO public.trip_tracking_events"), eq(bookingId), eq(driverId), eq("PICKUP_OTP_FAILED"), anyString(), eq(12.97), eq(77.64));
        verify(jdbc, never()).update(contains("UPDATE public.bookings"), (Object[]) any());
        verify(jdbc, never()).update(contains("INSERT INTO public.booking_status_history"), any(), any(), any(), any(), any());
    }

    @Test
    void transitionToLoadingLocksOutOnFifthFailureAndSixthDoesNotInsertEvent() throws Exception {
        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "DRIVER_ARRIVED_PICKUP", driverId, vehicleId);
        when(jdbc.query(contains("SELECT pickup_otp_hash FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of(sha256Hex("4821")));
        when(jdbc.queryForObject(contains("FROM public.trip_tracking_events"), eq(Long.class), eq(bookingId), eq("PICKUP_OTP_FAILED")))
                .thenReturn(4L, 5L);

        PickupOtpRejectedException fifth = assertThrows(PickupOtpRejectedException.class, () -> service.transitionTrip(
                bookingId,
                new TripTransitionRequest("LOADING", "0000", null, null, null),
                driverUserId
        ));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, fifth.getStatus());
        assertEquals("PICKUP_OTP_ATTEMPTS_EXCEEDED", fifth.getErrorCode());
        verify(jdbc).update(contains("INSERT INTO public.trip_tracking_events"), eq(bookingId), eq(driverId), eq("PICKUP_OTP_FAILED"), anyString(), any(), any());

        PickupOtpRejectedException sixth = assertThrows(PickupOtpRejectedException.class, () -> service.transitionTrip(
                bookingId,
                new TripTransitionRequest("LOADING", "4821", null, null, null),
                driverUserId
        ));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, sixth.getStatus());
        assertEquals("PICKUP_OTP_ATTEMPTS_EXCEEDED", sixth.getErrorCode());
        verify(jdbc).update(contains("INSERT INTO public.trip_tracking_events"), eq(bookingId), eq(driverId), eq("PICKUP_OTP_FAILED"), anyString(), any(), any());
    }

    @Test
    void transitionToLoadingFailsSafelyWhenMigration14OtpColumnMissing() {
        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "DRIVER_ARRIVED_PICKUP", driverId, vehicleId);
        when(jdbc.query(contains("SELECT pickup_otp_hash FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenThrow(new BadSqlGrammarException("pickup_otp_hash", "SELECT",
                        new SQLException("column pickup_otp_hash does not exist", "42703")));

        ApiException ex = assertThrows(ApiException.class, () -> service.transitionTrip(
                bookingId,
                new TripTransitionRequest("LOADING", "4821", null, null, null),
                driverUserId
        ));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, ex.getStatus());
        assertEquals("SCHEMA_MIGRATION_REQUIRED", ex.getErrorCode());
    }

    @Test
    void transitionTripNoRollbackAppliesOnlyToPickupOtpRejectedException() throws Exception {
        Method method = PostgresTrackingService.class.getMethod(
                "transitionTrip", UUID.class, TripTransitionRequest.class, UUID.class);
        Transactional tx = method.getAnnotation(Transactional.class);
        assertNotNull(tx);
        assertEquals(1, tx.noRollbackFor().length);
        assertEquals(PickupOtpRejectedException.class, tx.noRollbackFor()[0]);
    }

    @Test
    void cancelByDriverBeforeTransitDoesNotReleaseResourcesIfAnotherBookingActive() {
        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "LOADING", driverId, vehicleId);
        stubLockDriverAndVehicle();
        when(jdbc.query(contains("FROM public.driver_assignments"), anyRowMapper(), eq(bookingId), eq(driverId)))
                .thenReturn(List.of(UUID.randomUUID()));
        when(jdbc.query(contains("FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                .thenReturn(List.of(UUID.randomUUID()));
        when(jdbc.query(contains("FROM public.bookings WHERE vehicle_id = ?"), anyRowMapper(), eq(vehicleId), eq(bookingId)))
                .thenReturn(List.of(UUID.randomUUID()));
        stubBookingReload(bookingId, "CANCELLED_BY_DRIVER");
        when(jdbc.query(contains("FROM public.booking_stops"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());

        DriverActiveTripResponse res = service.transitionTrip(
                bookingId,
                new TripTransitionRequest(BookingStatus.CANCELLED_BY_DRIVER, "Vehicle issue", null, null),
                driverUserId
        );

        assertEquals("CANCELLED_BY_DRIVER", res.status());
        verify(jdbc).update(contains("SET assignment_status = 'UNASSIGNED'"), eq("Vehicle issue"), eq(bookingId), eq(driverId));
        verify(jdbc, never()).update(contains("SET availability_status = 'ONLINE'"), (Object[]) any());
        verify(jdbc, never()).update(contains("SET is_available = TRUE"), (Object[]) any());
    }

    @Test
    void recordLocationRejectsNonAssignedDriverAndInactiveTrip() {
        stubDriverLookup(otherDriverUserId, otherDriverId);
        stubLockBooking(bookingId, "IN_TRANSIT", driverId, vehicleId);
        DriverLocationUpdateRequest req = new DriverLocationUpdateRequest(12.95, 77.60, null, null, null);

        assertThrows(ForbiddenException.class, () -> service.recordLocation(bookingId, req, otherDriverUserId));

        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "COMPLETED", driverId, vehicleId);

        ApiException inactiveEx = assertThrows(ApiException.class, () -> service.recordLocation(bookingId, req, driverUserId));
        assertEquals(HttpStatus.CONFLICT, inactiveEx.getStatus());
        assertEquals("TRIP_NOT_ACTIVE", inactiveEx.getErrorCode());
    }

    @Test
    void recordLocationThrows404WhenDriverProfileMissing() {
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ?"), anyRowMapper(), eq(driverUserId)))
                .thenReturn(List.of());
        DriverLocationUpdateRequest req = new DriverLocationUpdateRequest(12.95, 77.60, null, null, null);

        assertThrows(ResourceNotFoundException.class, () -> service.recordLocation(bookingId, req, driverUserId));
    }

    @Test
    void recordLocationThrottlesWritesWithinFiveSeconds() {
        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "IN_TRANSIT", driverId, vehicleId);
        UUID existingLocationId = UUID.randomUUID();
        Instant lastTs = Instant.parse("2026-12-29T09:30:00Z");

        when(jdbc.query(contains("recorded_at > NOW() - INTERVAL '5 seconds'"), anyRowMapper(), eq(bookingId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(existingLocationId);
                    when(rs.getBoolean("throttled")).thenReturn(true);
                    when(rs.getTimestamp("recorded_at")).thenReturn(Timestamp.from(lastTs));
                    return List.of(mapper.mapRow(rs, 0));
                });

        LocationAckResponse ack = service.recordLocation(
                bookingId,
                new DriverLocationUpdateRequest(12.95, 77.60, new BigDecimal("180.00"), new BigDecimal("25.50"), new BigDecimal("8.00")),
                driverUserId
        );

        assertFalse(ack.persisted());
        assertTrue(ack.throttled());
        assertEquals(existingLocationId, ack.locationId());
        assertEquals(lastTs, ack.recordedAt());
        verify(jdbc).query(contains("FOR UPDATE OF b"), anyRowMapper(), eq(bookingId));
        verify(jdbc, never()).queryForObject(contains("INSERT INTO public.trip_locations"), anyRowMapper(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void recordLocationPersistsWhenOutsideThrottleWindow() {
        stubDriverLookup(driverUserId, driverId);
        stubLockBooking(bookingId, "IN_TRANSIT", driverId, vehicleId);
        UUID insertedLocationId = UUID.randomUUID();
        Instant insertedTs = Instant.parse("2026-12-29T09:30:10Z");

        when(jdbc.query(contains("recorded_at > NOW() - INTERVAL '5 seconds'"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.queryForObject(contains("INSERT INTO public.trip_locations"), anyRowMapper(),
                eq(bookingId), eq(driverId), eq(12.95), eq(77.60), any(), any(), any()))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(insertedLocationId);
                    when(rs.getTimestamp("recorded_at")).thenReturn(Timestamp.from(insertedTs));
                    return mapper.mapRow(rs, 0);
                });

        LocationAckResponse ack = service.recordLocation(
                bookingId,
                new DriverLocationUpdateRequest(12.95, 77.60, null, null, null),
                driverUserId
        );

        assertTrue(ack.persisted());
        assertFalse(ack.throttled());
        assertEquals(insertedLocationId, ack.locationId());
        assertEquals(insertedTs, ack.recordedAt());
        verify(jdbc).query(contains("FOR UPDATE OF b"), anyRowMapper(), eq(bookingId));
    }

    @Test
    void customerTrackingEnforcesOwnershipAndHidesLocationAfterCompletion() {
        when(jdbc.query(contains("FROM public.customer_profiles"), anyRowMapper(), eq(customerUserId)))
                .thenReturn(List.of(customerProfileId));
        when(jdbc.query(contains("WHERE b.id = ? AND b.customer_id = ?"), anyRowMapper(), eq(bookingId), eq(customerProfileId)))
                .thenReturn(List.of());

        assertThrows(ResourceNotFoundException.class, () -> service.getCustomerTracking(bookingId, customerUserId, false));

        // Active trip returns latestLocation
        when(jdbc.query(contains("WHERE b.id = ? AND b.customer_id = ?"), anyRowMapper(), eq(bookingId), eq(customerProfileId)))
                .thenAnswer(inv -> List.of(mockBookingRow(inv.getArgument(1), "IN_TRANSIT")));
        when(jdbc.query(contains("FROM public.booking_stops"), anyRowMapper(), eq(bookingId))).thenReturn(List.of());
        when(jdbc.query(contains("FROM public.driver_profiles dp"), anyRowMapper(), eq(vehicleId), eq(driverId))).thenReturn(List.of());
        when(jdbc.query(contains("FROM public.trip_tracking_events"), anyRowMapper(), eq(bookingId))).thenReturn(List.of());
        when(jdbc.query(contains("FROM public.trip_locations"), anyRowMapper(), eq(bookingId), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getDouble("latitude")).thenReturn(12.95);
                    when(rs.getDouble("longitude")).thenReturn(77.60);
                    when(rs.getTimestamp("recorded_at")).thenReturn(Timestamp.from(Instant.now()));
                    return List.of(mapper.mapRow(rs, 0));
                });

        CustomerTrackingResponse active = service.getCustomerTracking(bookingId, customerUserId, false);
        assertNotNull(active.latestLocation());

        // Completed trip hides latestLocation
        when(jdbc.query(contains("WHERE b.id = ? AND b.customer_id = ?"), anyRowMapper(), eq(bookingId), eq(customerProfileId)))
                .thenAnswer(inv -> List.of(mockBookingRow(inv.getArgument(1), "COMPLETED")));
        CustomerTrackingResponse completed = service.getCustomerTracking(bookingId, customerUserId, false);
        assertNull(completed.latestLocation());
    }

    private void stubDriverLookup(UUID userId, UUID resolvedDriverId) {
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ?"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(resolvedDriverId));
    }

    private void stubLockBooking(UUID bId, String status, UUID dId, UUID vId) {
        when(jdbc.query(contains("WHERE b.id = ? FOR UPDATE OF b"), anyRowMapper(), eq(bId)))
                .thenAnswer(inv -> List.of(mockBookingRow(inv.getArgument(1), status, dId, vId)));
    }

    private void stubBookingReload(UUID bId, String status) {
        when(jdbc.queryForObject(contains("WHERE b.id = ?"), anyRowMapper(), eq(bId)))
                .thenAnswer(inv -> mockBookingRow(inv.getArgument(1), status, driverId, vehicleId));
    }

    private void stubLockDriverAndVehicle() {
        when(jdbc.query(contains("FROM public.driver_profiles WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of(driverId));
        when(jdbc.query(contains("FROM public.vehicles WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(vehicleId)))
                .thenReturn(List.of(vehicleId));
    }

    private Object mockBookingRow(RowMapper<?> mapper, String status) throws Exception {
        return mockBookingRow(mapper, status, driverId, vehicleId);
    }

    private Object mockBookingRow(RowMapper<?> mapper, String status, UUID dId, UUID vId) throws Exception {
        return mockBookingRowWithId(mapper, bookingId, status, dId, vId);
    }

    private Object mockBookingRowWithId(RowMapper<?> mapper, UUID id, String status) throws Exception {
        return mockBookingRowWithId(mapper, id, status, driverId, vehicleId);
    }

    private Object mockBookingRowWithId(RowMapper<?> mapper, UUID id, String status, UUID dId, UUID vId) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getObject("id", UUID.class)).thenReturn(id);
        when(rs.getString("booking_number")).thenReturn("PM-20261229-TRIP");
        when(rs.getString("status")).thenReturn(status);
        when(rs.getObject("driver_id", UUID.class)).thenReturn(dId);
        when(rs.getObject("vehicle_id", UUID.class)).thenReturn(vId);
        when(rs.getString("vehicle_category")).thenReturn("SCOOTER");
        when(rs.getBigDecimal("estimated_distance_km")).thenReturn(new BigDecimal("4.50"));
        when(rs.getObject("estimated_duration_min")).thenReturn(15);
        when(rs.getBigDecimal("quoted_amount_inr")).thenReturn(new BigDecimal("65.00"));
        when(rs.getString("currency")).thenReturn("INR");
        return mapper.mapRow(rs, 0);
    }

    private static String sha256Hex(String value) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            hex.append(String.format(Locale.ROOT, "%02x", b));
        }
        return hex.toString();
    }

    @SuppressWarnings("unchecked")
    private <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }
}
