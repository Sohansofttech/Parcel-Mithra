package com.logistics.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.dispatch.dto.AdminAssignDriverRequest;
import com.logistics.platform.dispatch.dto.DispatchResultResponse;
import com.logistics.platform.dispatch.service.PostgresDispatchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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

class PostgresDispatchServiceTest {

    private JdbcTemplate jdbc;
    private TransactionTemplate txTemplate;
    private PostgresDispatchService service;

    private final UUID adminUserId = UUID.randomUUID();
    private final UUID driverUserId = UUID.randomUUID();
    private final UUID otherDriverUserId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();
    private final UUID otherDriverId = UUID.randomUUID();
    private final UUID newDriverId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID newVehicleId = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();
    private final UUID zoneId = UUID.randomUUID();
    private final UUID bookingId = UUID.randomUUID();
    private final UUID assignmentId = UUID.randomUUID();
    private final UUID nextAssignmentId = UUID.randomUUID();

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        txTemplate = mock(TransactionTemplate.class);
        when(txTemplate.execute(any(TransactionCallback.class))).thenAnswer(inv -> {
            TransactionCallback<?> cb = inv.getArgument(0);
            return cb.doInTransaction(mock(TransactionStatus.class));
        });
        service = new PostgresDispatchService(jdbc, new ObjectMapper(), txTemplate);
    }

    @Test
    void dispatchBookingRejectsMissingServiceZone() {
        stubLockBooking(bookingId, "REQUESTED", null, null, null);

        ApiException ex = assertThrows(ApiException.class, () -> service.dispatchBooking(bookingId, adminUserId));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("BOOKING_SERVICE_ZONE_REQUIRED", ex.getErrorCode());
    }

    @Test
    void dispatchBookingRejectsDuplicateActiveOffer() {
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        when(jdbc.query(contains("AND assignment_status = 'OFFERED' AND expires_at <= NOW() FOR UPDATE"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("AND assignment_status = 'OFFERED' AND expires_at > NOW()"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of(assignmentId));

        ApiException ex = assertThrows(ApiException.class, () -> service.dispatchBooking(bookingId, adminUserId));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("OFFER_ALREADY_ACTIVE", ex.getErrorCode());
    }

    @Test
    void dispatchBookingCreatesOfferForEligibleCandidate() {
        stubLockBooking(bookingId, "REQUESTED", null, null, zoneId);
        when(jdbc.query(contains("AND assignment_status = 'OFFERED' AND expires_at <= NOW() FOR UPDATE"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("AND assignment_status = 'OFFERED' AND expires_at > NOW()"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT city FROM public.service_zones"), anyRowMapper(), eq(zoneId)))
                .thenReturn(List.of("Bengaluru"));
        stubCandidateMatch(driverId, vehicleId);
        stubLockDriver(driverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(vehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.queryForObject(contains("INSERT INTO public.driver_assignments"), eq(UUID.class), eq(bookingId), eq(driverId), eq(vehicleId)))
                .thenReturn(assignmentId);

        DispatchResultResponse result = service.dispatchBooking(bookingId, adminUserId);

        assertEquals("SEARCHING_DRIVER", result.bookingStatus());
        assertEquals(assignmentId, result.assignmentId());
        assertEquals("OFFERED", result.assignmentStatus());
        assertEquals("OFFER_CREATED", result.eventType());
        verify(jdbc).update(contains("SET status = 'SEARCHING_DRIVER'"), eq(bookingId));
        verify(jdbc).update(contains("INSERT INTO public.dispatch_events"), eq(bookingId), eq(assignmentId), eq("OFFER_CREATED"), anyString(), eq(adminUserId));
    }

    @Test
    void dispatchBookingReturnsNoCandidatesFoundWhenNoneEligible() {
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        when(jdbc.query(contains("AND assignment_status = 'OFFERED' AND expires_at <= NOW() FOR UPDATE"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("AND assignment_status = 'OFFERED' AND expires_at > NOW()"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT city FROM public.service_zones"), anyRowMapper(), eq(zoneId)))
                .thenReturn(List.of("Bengaluru"));
        when(jdbc.query(contains("FROM public.driver_profiles dp"), anyRowMapper(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());

        DispatchResultResponse result = service.dispatchBooking(bookingId, adminUserId);

        assertNull(result.assignmentId());
        assertEquals("NO_CANDIDATES_FOUND", result.eventType());
    }

    @Test
    void acceptOfferRejectsNonOwnerDriver() {
        stubDriverProfileLookup(otherDriverUserId, otherDriverId);
        stubAssignmentDiscovery(assignmentId, bookingId, driverId, vehicleId);

        assertThrows(ForbiddenException.class, () -> service.acceptOffer(assignmentId, otherDriverUserId));
    }

    @Test
    void acceptOfferRejectsExpiredOffer() {
        stubDriverProfileLookup(driverUserId, driverId);
        stubAssignmentDiscovery(assignmentId, bookingId, driverId, vehicleId);
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        stubLockDriver(driverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(vehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        stubLockAssignment(assignmentId, bookingId, driverId, vehicleId, "OFFERED", true);

        ApiException ex = assertThrows(ApiException.class, () -> service.acceptOffer(assignmentId, driverUserId));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("OFFER_EXPIRED", ex.getErrorCode());
    }

    @Test
    void acceptOfferRejectsAlreadyAssignedBooking() {
        stubDriverProfileLookup(driverUserId, driverId);
        stubAssignmentDiscovery(assignmentId, bookingId, driverId, vehicleId);
        stubLockBooking(bookingId, "DRIVER_ASSIGNED", otherDriverId, UUID.randomUUID(), zoneId);
        stubLockDriver(driverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(vehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        stubLockAssignment(assignmentId, bookingId, driverId, vehicleId, "OFFERED", false);

        ApiException ex = assertThrows(ApiException.class, () -> service.acceptOffer(assignmentId, driverUserId));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("BOOKING_ALREADY_ASSIGNED", ex.getErrorCode());
    }

    @Test
    void acceptOfferRejectsDriverAlreadyOnTrip() {
        stubDriverProfileLookup(driverUserId, driverId);
        stubAssignmentDiscovery(assignmentId, bookingId, driverId, vehicleId);
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        stubLockDriver(driverId, "APPROVED", "ON_TRIP", true);
        stubLockVehicle(vehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        stubLockAssignment(assignmentId, bookingId, driverId, vehicleId, "OFFERED", false);

        ApiException ex = assertThrows(ApiException.class, () -> service.acceptOffer(assignmentId, driverUserId));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("DRIVER_NOT_AVAILABLE", ex.getErrorCode());
    }

    @Test
    void acceptOfferUpdatesBookingDriverVehicleAndExpiresCompetingOffers() {
        UUID customerUserId = UUID.randomUUID();
        stubDriverProfileLookup(driverUserId, driverId);
        stubAssignmentDiscovery(assignmentId, bookingId, driverId, vehicleId);
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        stubLockDriver(driverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(vehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        stubLockAssignment(assignmentId, bookingId, driverId, vehicleId, "OFFERED", false);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT cash_jobs_blocked FROM public.driver_profiles"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of(false));
        when(jdbc.query(contains("SELECT cp.user_id FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of(customerUserId));

        DispatchResultResponse result = service.acceptOffer(assignmentId, driverUserId);

        assertEquals("DRIVER_ASSIGNED", result.bookingStatus());
        assertEquals("ACCEPTED", result.assignmentStatus());
        assertEquals("OFFER_ACCEPTED", result.eventType());
        verify(jdbc).update(contains("SET assignment_status = 'ACCEPTED'"), any(), eq(assignmentId));
        verify(jdbc).update(contains("SET assignment_status = 'EXPIRED'"), eq(bookingId), eq(assignmentId));
        verify(jdbc).update(
                contains("SET driver_id = ?, vehicle_id = ?, status = 'DRIVER_ASSIGNED'::public.booking_status, pickup_otp_hash = ?, started_at = COALESCE(started_at, NOW())"),
                eq(driverId),
                eq(vehicleId),
                anyString(),
                eq(bookingId)
        );
        verify(jdbc).update(contains("SET availability_status = 'ON_TRIP'"), eq(driverId));
        verify(jdbc).update(contains("SET is_available = FALSE"), eq(vehicleId));
        verify(jdbc).update(
                contains("INSERT INTO public.notifications"),
                eq(customerUserId),
                eq(bookingId),
                contains("Pickup verification code"),
                contains("Share Pickup Code"),
                anyString()
        );
    }

    @Test
    void acceptOfferRejectsCashJobsBlockedDriverOnCodBooking() {
        stubDriverProfileLookup(driverUserId, driverId);
        stubAssignmentDiscovery(assignmentId, bookingId, driverId, vehicleId);
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        stubLockDriver(driverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(vehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        stubLockAssignment(assignmentId, bookingId, driverId, vehicleId, "OFFERED", false);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT cash_jobs_blocked FROM public.driver_profiles"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of(true));
        when(jdbc.query(contains("FROM public.payments WHERE booking_id = ?"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of("CASH_ON_DELIVERY"));

        ApiException ex = assertThrows(ApiException.class, () -> service.acceptOffer(assignmentId, driverUserId));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("CASH_JOBS_BLOCKED", ex.getErrorCode());
        verify(jdbc, never()).update(contains("SET assignment_status = 'ACCEPTED'"), any(), any());
    }

    @Test
    void acceptOfferAllowsCashJobsBlockedDriverOnNonCodBookingAndSkipsMissingCustomerNotification() {
        stubDriverProfileLookup(driverUserId, driverId);
        stubAssignmentDiscovery(assignmentId, bookingId, driverId, vehicleId);
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        stubLockDriver(driverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(vehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        stubLockAssignment(assignmentId, bookingId, driverId, vehicleId, "OFFERED", false);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT cash_jobs_blocked FROM public.driver_profiles"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of(true));
        when(jdbc.query(contains("FROM public.payments WHERE booking_id = ?"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of("RAZORPAY_UPI"));
        when(jdbc.query(contains("SELECT cp.user_id FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());

        DispatchResultResponse result = service.acceptOffer(assignmentId, driverUserId);

        assertEquals("DRIVER_ASSIGNED", result.bookingStatus());
        verify(jdbc, never()).update(contains("INSERT INTO public.notifications"), any(), any(), any(), any(), any());
    }

    @Test
    void acceptOfferFailsSafelyWhenMigration14ColumnsMissing() {
        stubDriverProfileLookup(driverUserId, driverId);
        stubAssignmentDiscovery(assignmentId, bookingId, driverId, vehicleId);
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        stubLockDriver(driverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(vehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        stubLockAssignment(assignmentId, bookingId, driverId, vehicleId, "OFFERED", false);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT cash_jobs_blocked FROM public.driver_profiles"), anyRowMapper(), eq(driverId)))
                .thenThrow(new BadSqlGrammarException("cash_jobs_blocked", "SELECT",
                        new java.sql.SQLException("column cash_jobs_blocked does not exist", "42703")));

        ApiException ex = assertThrows(ApiException.class, () -> service.acceptOffer(assignmentId, driverUserId));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, ex.getStatus());
        assertEquals("SCHEMA_MIGRATION_REQUIRED", ex.getErrorCode());
    }

    @Test
    void acceptOfferRethrowsUnrelatedBadSqlGrammarExceptionWithoutMisclassification() {
        stubDriverProfileLookup(driverUserId, driverId);
        stubAssignmentDiscovery(assignmentId, bookingId, driverId, vehicleId);
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        stubLockDriver(driverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(vehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        stubLockAssignment(assignmentId, bookingId, driverId, vehicleId, "OFFERED", false);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT cash_jobs_blocked FROM public.driver_profiles"), anyRowMapper(), eq(driverId)))
                .thenThrow(new BadSqlGrammarException("syntax", "SELECT",
                        new java.sql.SQLException("syntax error near FROM", "42601")));

        assertThrows(BadSqlGrammarException.class, () -> service.acceptOffer(assignmentId, driverUserId));
    }

    @Test
    void acceptOfferPropagatesNotificationInsertFailureForTransactionRollback() {
        UUID customerUserId = UUID.randomUUID();
        stubDriverProfileLookup(driverUserId, driverId);
        stubAssignmentDiscovery(assignmentId, bookingId, driverId, vehicleId);
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        stubLockDriver(driverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(vehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        stubLockAssignment(assignmentId, bookingId, driverId, vehicleId, "OFFERED", false);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT cash_jobs_blocked FROM public.driver_profiles"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of(false));
        when(jdbc.query(contains("SELECT cp.user_id FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of(customerUserId));
        when(jdbc.update(contains("INSERT INTO public.notifications"), any(), any(), any(), any(), any()))
                .thenThrow(new RuntimeException("Notification constraint violation"));

        assertThrows(RuntimeException.class, () -> service.acceptOffer(assignmentId, driverUserId));
    }

    @Test
    void declineOfferMarksRejectedAndOffersNextCandidate() {
        stubDriverProfileLookup(driverUserId, driverId);
        stubAssignmentDiscovery(assignmentId, bookingId, driverId, vehicleId);
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        stubLockAssignment(assignmentId, bookingId, driverId, vehicleId, "OFFERED", false);
        when(jdbc.query(contains("SELECT city FROM public.service_zones"), anyRowMapper(), eq(zoneId)))
                .thenReturn(List.of("Bengaluru"));
        stubCandidateMatch(newDriverId, newVehicleId);
        stubLockDriver(newDriverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(newVehicleId, newDriverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(newDriverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.queryForObject(contains("INSERT INTO public.driver_assignments"), eq(UUID.class), eq(bookingId), eq(newDriverId), eq(newVehicleId)))
                .thenReturn(nextAssignmentId);

        DispatchResultResponse result = service.declineOffer(assignmentId, "Too far", driverUserId);

        assertEquals("REJECTED", result.assignmentStatus());
        assertEquals("OFFER_DECLINED", result.eventType());
        verify(jdbc).update(contains("SET assignment_status = 'REJECTED'"), any(), eq("Too far"), eq(assignmentId));
        verify(jdbc).queryForObject(contains("INSERT INTO public.driver_assignments"), eq(UUID.class), eq(bookingId), eq(newDriverId), eq(newVehicleId));
    }

    @Test
    void expireStaleOffersIsIdempotentAndRetriesNextCandidate() {
        when(jdbc.query(contains("WHERE assignment_status = 'OFFERED' AND expires_at <= NOW()"), anyRowMapper(), eq(50)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(assignmentId);
                    when(rs.getObject("booking_id", UUID.class)).thenReturn(bookingId);
                    return List.of(mapper.mapRow(rs, 0));
                });
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        stubLockAssignment(assignmentId, bookingId, driverId, vehicleId, "OFFERED", true);
        when(jdbc.query(contains("AND assignment_status = 'OFFERED' AND expires_at > NOW()"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT city FROM public.service_zones"), anyRowMapper(), eq(zoneId)))
                .thenReturn(List.of("Bengaluru"));
        stubCandidateMatch(newDriverId, newVehicleId);
        stubLockDriver(newDriverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(newVehicleId, newDriverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(newDriverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.queryForObject(contains("INSERT INTO public.driver_assignments"), eq(UUID.class), eq(bookingId), eq(newDriverId), eq(newVehicleId)))
                .thenReturn(nextAssignmentId);

        int count = service.expireStaleOffers();

        assertEquals(1, count);
        verify(jdbc).update(contains("SET assignment_status = 'EXPIRED'"), eq(assignmentId));
    }

    @Test
    void adminReassignReleasesPreviousDriverAndVehicleSafely() throws Exception {
        UUID customerUserId = UUID.randomUUID();
        when(jdbc.query(contains("SELECT id, driver_id, vehicle_id FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bookingId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(driverId);
                    when(rs.getObject("vehicle_id", UUID.class)).thenReturn(vehicleId);
                    return List.of(mapper.mapRow(rs, 0));
                });
        stubLockBooking(bookingId, "DRIVER_ASSIGNED", driverId, vehicleId, zoneId);
        stubLockDriver(driverId, "APPROVED", "ON_TRIP", true);
        stubLockDriver(newDriverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(vehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", false, true);
        stubLockVehicle(newVehicleId, newDriverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(newDriverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE vehicle_id = ?"), anyRowMapper(), eq(vehicleId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT cash_jobs_blocked FROM public.driver_profiles"), anyRowMapper(), eq(newDriverId)))
                .thenReturn(List.of(false));
        when(jdbc.query(contains("SELECT cp.user_id FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of(customerUserId));
        when(jdbc.queryForObject(contains("INSERT INTO public.driver_assignments"), eq(UUID.class),
                eq(bookingId), eq(newDriverId), eq(newVehicleId), any(), any(), eq("Driver breakdown")))
                .thenReturn(nextAssignmentId);

        DispatchResultResponse result = service.adminAssignOrReassign(
                bookingId,
                new AdminAssignDriverRequest(newDriverId, newVehicleId, "Driver breakdown"),
                adminUserId
        );

        assertEquals("ADMIN_REASSIGNED", result.eventType());
        assertEquals(newDriverId, result.driverId());
        verify(jdbc).update(contains("SET assignment_status = 'UNASSIGNED'"), eq("Driver breakdown"), eq(bookingId));
        verify(jdbc).update(contains("SET availability_status = 'ONLINE'"), eq(driverId));
        verify(jdbc).update(contains("SET is_available = TRUE"), eq(vehicleId));
        verify(jdbc).update(contains("SET availability_status = 'ON_TRIP'"), eq(newDriverId));
        verify(jdbc).update(contains("SET is_available = FALSE"), eq(newVehicleId));

        ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(
                contains("pickup_otp_hash = ?, started_at = COALESCE(started_at, NOW())"),
                eq(newDriverId),
                eq(newVehicleId),
                hashCaptor.capture(),
                eq(bookingId)
        );

        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> metadataCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(
                contains("INSERT INTO public.notifications"),
                eq(customerUserId),
                eq(bookingId),
                contains("Pickup verification code"),
                bodyCaptor.capture(),
                metadataCaptor.capture()
        );

        String otp = extractPickupOtp(metadataCaptor.getValue());
        assertTrue(otp.matches("^\\d{4}$"));
        assertTrue(bodyCaptor.getValue().contains(otp));
        assertEquals(sha256Hex(otp), hashCaptor.getValue());
        assertFalse(result.toString().contains(otp));
    }

    @Test
    void adminInitialAssignCreatesOtpHashAndCustomerNotification() throws Exception {
        UUID customerUserId = UUID.randomUUID();
        when(jdbc.query(contains("SELECT id, driver_id, vehicle_id FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bookingId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(null);
                    when(rs.getObject("vehicle_id", UUID.class)).thenReturn(null);
                    return List.of(mapper.mapRow(rs, 0));
                });
        stubLockBooking(bookingId, "REQUESTED", null, null, zoneId);
        stubLockDriver(newDriverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(newVehicleId, newDriverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(newDriverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT cash_jobs_blocked FROM public.driver_profiles"), anyRowMapper(), eq(newDriverId)))
                .thenReturn(List.of(false));
        when(jdbc.query(contains("SELECT cp.user_id FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of(customerUserId));
        when(jdbc.queryForObject(contains("INSERT INTO public.driver_assignments"), eq(UUID.class),
                eq(bookingId), eq(newDriverId), eq(newVehicleId), any(), any(), eq("Priority assign")))
                .thenReturn(nextAssignmentId);

        DispatchResultResponse result = service.adminAssignOrReassign(
                bookingId,
                new AdminAssignDriverRequest(newDriverId, newVehicleId, "Priority assign"),
                adminUserId
        );

        assertEquals("ADMIN_ASSIGNED", result.eventType());
        ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(
                contains("pickup_otp_hash = ?, started_at = COALESCE(started_at, NOW())"),
                eq(newDriverId),
                eq(newVehicleId),
                hashCaptor.capture(),
                eq(bookingId)
        );
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> metadataCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(
                contains("INSERT INTO public.notifications"),
                eq(customerUserId),
                eq(bookingId),
                contains("Pickup verification code"),
                bodyCaptor.capture(),
                metadataCaptor.capture()
        );

        String otp = extractPickupOtp(metadataCaptor.getValue());
        assertTrue(otp.matches("^\\d{4}$"));
        assertTrue(bodyCaptor.getValue().contains(otp));
        assertEquals(sha256Hex(otp), hashCaptor.getValue());
        assertFalse(result.toString().contains(otp));
    }

    @Test
    void adminVehicleOnlyReassignmentDoesNotReleaseDriverOrRegenerateOtp() {
        when(jdbc.query(contains("SELECT id, driver_id, vehicle_id FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bookingId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(driverId);
                    when(rs.getObject("vehicle_id", UUID.class)).thenReturn(vehicleId);
                    return List.of(mapper.mapRow(rs, 0));
                });
        stubLockBooking(bookingId, "DRIVER_ASSIGNED", driverId, vehicleId, zoneId);
        stubLockDriver(driverId, "APPROVED", "ON_TRIP", true);
        stubLockVehicle(vehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", false, true);
        stubLockVehicle(newVehicleId, driverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE vehicle_id = ?"), anyRowMapper(), eq(vehicleId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.queryForObject(contains("INSERT INTO public.driver_assignments"), eq(UUID.class),
                eq(bookingId), eq(driverId), eq(newVehicleId), any(), any(), eq("Vehicle swap")))
                .thenReturn(nextAssignmentId);

        DispatchResultResponse result = service.adminAssignOrReassign(
                bookingId,
                new AdminAssignDriverRequest(driverId, newVehicleId, "Vehicle swap"),
                adminUserId
        );

        assertEquals("ADMIN_REASSIGNED", result.eventType());
        verify(jdbc, never()).update(contains("SET availability_status = 'ONLINE'"), eq(driverId));
        verify(jdbc).update(contains("SET is_available = TRUE"), eq(vehicleId));
        verify(jdbc).update(contains("SET is_available = FALSE"), eq(newVehicleId));
        verify(jdbc, never()).update(contains("pickup_otp_hash"), any(), any(), any(), any());
        verify(jdbc, never()).update(contains("INSERT INTO public.notifications"), any(), any(), any(), any(), any());
    }

    @Test
    void adminAssignBlocksCodForCashBlockedDriver() {
        when(jdbc.query(contains("SELECT id, driver_id, vehicle_id FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bookingId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(null);
                    when(rs.getObject("vehicle_id", UUID.class)).thenReturn(null);
                    return List.of(mapper.mapRow(rs, 0));
                });
        stubLockBooking(bookingId, "REQUESTED", null, null, zoneId);
        stubLockDriver(newDriverId, "APPROVED", "ONLINE", true);
        stubLockVehicle(newVehicleId, newDriverId, categoryId, new BigDecimal("30.00"), "APPROVED", true, true);
        when(jdbc.query(contains("SELECT id FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(newDriverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT cash_jobs_blocked FROM public.driver_profiles"), anyRowMapper(), eq(newDriverId)))
                .thenReturn(List.of(true));
        when(jdbc.query(contains("FROM public.payments WHERE booking_id = ?"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of("CASH_ON_DELIVERY"));

        ApiException ex = assertThrows(ApiException.class, () -> service.adminAssignOrReassign(
                bookingId,
                new AdminAssignDriverRequest(newDriverId, newVehicleId, "Manual assign"),
                adminUserId
        ));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("CASH_JOBS_BLOCKED", ex.getErrorCode());
    }

    @Test
    void dispatchBookingFiltersCashBlockedDriversForCodBookings() {
        stubLockBooking(bookingId, "SEARCHING_DRIVER", null, null, zoneId);
        when(jdbc.query(contains("AND assignment_status = 'OFFERED' AND expires_at <= NOW() FOR UPDATE"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("AND assignment_status = 'OFFERED' AND expires_at > NOW()"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("SELECT city FROM public.service_zones"), anyRowMapper(), eq(zoneId)))
                .thenReturn(List.of("Bengaluru"));
        when(jdbc.query(contains("FROM public.payments WHERE booking_id = ?"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of("CASH_ON_DELIVERY"));
        when(jdbc.query(contains("dp.cash_jobs_blocked = FALSE"), anyRowMapper(),
                eq("Bengaluru"), eq(categoryId), any(), any(), eq(bookingId)))
                .thenReturn(List.of());

        DispatchResultResponse result = service.dispatchBooking(bookingId, adminUserId);

        assertEquals("NO_CANDIDATES_FOUND", result.eventType());
        verify(jdbc).query(contains("dp.cash_jobs_blocked = FALSE"), anyRowMapper(),
                eq("Bengaluru"), eq(categoryId), any(), any(), eq(bookingId));
    }

    @Test
    void adminAssignOrReassignRejectsConcurrentStateChangeBetweenDiscoveryAndLock() {
        when(jdbc.query(contains("SELECT id, driver_id, vehicle_id FROM public.bookings"), anyRowMapper(), eq(bookingId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bookingId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(null);
                    when(rs.getObject("vehicle_id", UUID.class)).thenReturn(null);
                    return List.of(mapper.mapRow(rs, 0));
                });
        // Concurrent driver accepted between unlocked discovery and FOR UPDATE lock
        stubLockBooking(bookingId, "DRIVER_ASSIGNED", otherDriverId, UUID.randomUUID(), zoneId);

        ApiException ex = assertThrows(ApiException.class, () -> service.adminAssignOrReassign(
                bookingId,
                new AdminAssignDriverRequest(newDriverId, newVehicleId, "Manual assign"),
                adminUserId
        ));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("BOOKING_STATE_CHANGED", ex.getErrorCode());
        verify(jdbc, never()).update(anyString(), any(), any());
        verify(jdbc, never()).update(anyString(), (Object[]) any());
        verify(jdbc, never()).queryForObject(contains("INSERT INTO public.driver_assignments"), eq(UUID.class), any(), any(), any(), any(), any(), any());
    }

    private void stubDriverProfileLookup(UUID userId, UUID resolvedDriverId) {
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ?"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(resolvedDriverId));
    }

    private void stubAssignmentDiscovery(UUID aId, UUID bId, UUID dId, UUID vId) {
        when(jdbc.query(contains("SELECT id, booking_id, driver_id, vehicle_id FROM public.driver_assignments WHERE id = ?"), anyRowMapper(), eq(aId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(aId);
                    when(rs.getObject("booking_id", UUID.class)).thenReturn(bId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(dId);
                    when(rs.getObject("vehicle_id", UUID.class)).thenReturn(vId);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubLockBooking(UUID bId, String status, UUID dId, UUID vId, UUID szId) {
        when(jdbc.query(contains("FROM public.bookings WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(bId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bId);
                    when(rs.getString("booking_number")).thenReturn("PM-20261229-ABC123");
                    when(rs.getString("status")).thenReturn(status);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(dId);
                    when(rs.getObject("vehicle_id", UUID.class)).thenReturn(vId);
                    when(rs.getObject("vehicle_category_id", UUID.class)).thenReturn(categoryId);
                    when(rs.getObject("service_zone_id", UUID.class)).thenReturn(szId);
                    when(rs.getBigDecimal("estimated_weight_kg")).thenReturn(new BigDecimal("10.00"));
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubLockDriver(UUID dId, String kyc, String avail, boolean active) {
        when(jdbc.query(contains("FROM public.driver_profiles WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(dId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(dId);
                    when(rs.getString("kyc_status")).thenReturn(kyc);
                    when(rs.getString("availability_status")).thenReturn(avail);
                    when(rs.getBoolean("is_active")).thenReturn(active);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubLockVehicle(UUID vId, UUID dId, UUID catId, BigDecimal cap, String compliance, boolean avail, boolean active) {
        when(jdbc.query(contains("FROM public.vehicles WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(vId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(vId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(dId);
                    when(rs.getObject("category_id", UUID.class)).thenReturn(catId);
                    when(rs.getBigDecimal("payload_capacity_kg")).thenReturn(cap);
                    when(rs.getString("compliance_status")).thenReturn(compliance);
                    when(rs.getBoolean("is_available")).thenReturn(avail);
                    when(rs.getBoolean("is_active")).thenReturn(active);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubLockAssignment(UUID aId, UUID bId, UUID dId, UUID vId, String status, boolean expired) {
        when(jdbc.query(contains("FROM public.driver_assignments WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(aId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(aId);
                    when(rs.getObject("booking_id", UUID.class)).thenReturn(bId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(dId);
                    when(rs.getObject("vehicle_id", UUID.class)).thenReturn(vId);
                    when(rs.getString("assignment_status")).thenReturn(status);
                    when(rs.getBoolean("expired")).thenReturn(expired);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubCandidateMatch(UUID dId, UUID vId) {
        when(jdbc.query(contains("FROM public.driver_profiles dp"), anyRowMapper(),
                eq("Bengaluru"), eq(categoryId), any(), any(), eq(bookingId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(dId);
                    when(rs.getObject("vehicle_id", UUID.class)).thenReturn(vId);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    @SuppressWarnings("unchecked")
    private String extractPickupOtp(String metadataJson) throws Exception {
        Map<String, Object> parsed = new ObjectMapper().readValue(metadataJson, Map.class);
        return String.valueOf(parsed.get("pickupOtp"));
    }

    private String sha256Hex(String value) throws Exception {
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
