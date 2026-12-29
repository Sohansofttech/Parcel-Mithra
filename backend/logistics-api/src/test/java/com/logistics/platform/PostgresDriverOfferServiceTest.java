package com.logistics.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.DeclineOfferRequest;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverOfferDto;
import com.logistics.platform.driver.dto.DriverOfferStopDto;
import com.logistics.platform.driver.service.PostgresDriverOfferService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostgresDriverOfferServiceTest {

    private JdbcTemplate jdbc;
    private ObjectMapper objectMapper;
    private PostgresDriverOfferService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID jobId = UUID.randomUUID();
    private final UUID bookingId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        service = new PostgresDriverOfferService(jdbc, objectMapper);
    }

    @Test
    void listOffersMapsAssignmentStatusesAndTreatsPastDueAsExpired() throws Exception {
        stubDriverLookup();
        UUID expiredJobId = UUID.randomUUID();
        UUID declinedJobId = UUID.randomUUID();

        when(jdbc.query(contains("FROM public.driver_assignments da"), anyRowMapper(), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    return List.of(
                            mapper.mapRow(mockOfferResultSet(jobId, "OFFERED", false, "RAZORPAY_UPI"), 0),
                            mapper.mapRow(mockOfferResultSet(expiredJobId, "OFFERED", true, "RAZORPAY_UPI"), 1),
                            mapper.mapRow(mockOfferResultSet(declinedJobId, "REJECTED", false, "CASH_ON_DELIVERY"), 2)
                    );
                });
        stubStops();

        List<DriverOfferDto> allOffers = service.listOffers(userId, null);
        assertEquals(3, allOffers.size());
        assertEquals("AVAILABLE", allOffers.get(0).offerStatus());
        assertEquals("EXPIRED", allOffers.get(1).offerStatus());
        assertEquals("DECLINED", allOffers.get(2).offerStatus());

        List<DriverOfferDto> expiredOnly = service.listOffers(userId, "EXPIRED");
        assertEquals(1, expiredOnly.size());
        assertEquals(expiredJobId, expiredOnly.getFirst().id());
    }

    @Test
    void getOfferThrows404WhenNotOwnedByDriver() {
        stubDriverLookup();
        when(jdbc.query(contains("WHERE da.id = ? AND da.driver_id = ?"), anyRowMapper(), eq(jobId), eq(driverId)))
                .thenReturn(List.of());

        assertThrows(ResourceNotFoundException.class, () -> service.getOffer(userId, jobId));
    }

    @Test
    void acceptOfferRejectsOfflineOrOnTripDriverWith409() {
        stubDriverLock("APPROVED", "OFFLINE", false);
        ApiException offlineEx = assertThrows(ApiException.class, () -> service.acceptOffer(userId, jobId));
        assertEquals(HttpStatus.CONFLICT, offlineEx.getStatus());
        assertEquals("DRIVER_NOT_ONLINE", offlineEx.getErrorCode());

        stubDriverLock("APPROVED", "ON_TRIP", false);
        ApiException onTripEx = assertThrows(ApiException.class, () -> service.acceptOffer(userId, jobId));
        assertEquals(HttpStatus.CONFLICT, onTripEx.getStatus());
        assertEquals("DRIVER_NOT_ONLINE", onTripEx.getErrorCode());
    }

    @Test
    void acceptOfferRejectsCashJobsBlockedDriverOnCodBooking() {
        stubDriverLock("APPROVED", "ONLINE", true);
        when(jdbc.queryForObject(contains("FROM public.bookings WHERE driver_id"), eq(Long.class), eq(driverId)))
                .thenReturn(0L);
        stubAssignmentLock("OFFERED", false);
        stubBookingLock("SEARCHING_DRIVER", null);
        when(jdbc.query(contains("FROM public.payments WHERE booking_id"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of("CASH_ON_DELIVERY"));

        ApiException ex = assertThrows(ApiException.class, () -> service.acceptOffer(userId, jobId));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("CASH_JOBS_BLOCKED", ex.getErrorCode());
    }

    @Test
    void acceptOfferRejectsExpiredOfferWith409() {
        stubDriverLock("APPROVED", "ONLINE", false);
        when(jdbc.queryForObject(contains("FROM public.bookings WHERE driver_id"), eq(Long.class), eq(driverId)))
                .thenReturn(0L);
        stubAssignmentLock("OFFERED", true);

        ApiException ex = assertThrows(ApiException.class, () -> service.acceptOffer(userId, jobId));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("OFFER_EXPIRED", ex.getErrorCode());
    }

    @Test
    void acceptOfferRejectsAlreadyAssignedBookingRaceWith409() {
        stubDriverLock("APPROVED", "ONLINE", false);
        when(jdbc.queryForObject(contains("FROM public.bookings WHERE driver_id"), eq(Long.class), eq(driverId)))
                .thenReturn(0L);
        stubAssignmentLock("OFFERED", false);
        stubBookingLock("DRIVER_ASSIGNED", UUID.randomUUID());

        ApiException ex = assertThrows(ApiException.class, () -> service.acceptOffer(userId, jobId));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("BOOKING_ALREADY_ASSIGNED", ex.getErrorCode());
    }

    @Test
    void acceptOfferAtomicallyAssignsBookingHashesOtpSetsOnTripAndExpiresCompetingOffers() throws Exception {
        stubDriverLock("APPROVED", "ONLINE", false);
        when(jdbc.queryForObject(contains("FROM public.bookings WHERE driver_id"), eq(Long.class), eq(driverId)))
                .thenReturn(0L);
        stubAssignmentLock("OFFERED", false);
        stubBookingLock("SEARCHING_DRIVER", null);
        when(jdbc.query(contains("FROM public.payments WHERE booking_id"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of("RAZORPAY_UPI"));

        when(jdbc.query(contains("WHERE b.id = ? AND b.driver_id = ?"), anyRowMapper(), eq(bookingId), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    return List.of(mapper.mapRow(mockOfferResultSet(jobId, "ACCEPTED", false, "RAZORPAY_UPI"), 0));
                });
        stubStops();

        DriverActiveTripDto trip = service.acceptOffer(userId, jobId);

        assertEquals(bookingId, trip.id());
        assertEquals("DRIVER_ASSIGNED", trip.status());
        assertTrue(trip.allowedTransitions().contains("HEADING_TO_PICKUP"));
        assertTrue(trip.allowedTransitions().contains("DRIVER_ARRIVED_PICKUP"));
        assertEquals(new BigDecimal("127.50"), trip.driverPayoutInr());

        verify(jdbc).update(contains("SET assignment_status = 'ACCEPTED'"), eq(vehicleId), eq(jobId));
        verify(jdbc).update(contains("SET assignment_status = 'EXPIRED'"), eq(bookingId), eq(jobId));
        verify(jdbc).update(contains("UPDATE public.bookings SET driver_id = ?"), eq(driverId), eq(vehicleId), anyString(), eq(bookingId));
        verify(jdbc).update(contains("SET availability_status = 'ON_TRIP'::public.driver_availability"), eq(driverId));
        verify(jdbc).update(contains("INSERT INTO public.booking_status_history"), eq(bookingId), eq("SEARCHING_DRIVER"), eq(userId), anyString());
        verify(jdbc).update(contains("INSERT INTO public.dispatch_events"), eq(bookingId), eq(jobId), anyString(), eq(userId));
        verify(jdbc).update(contains("INSERT INTO public.notifications"), any(UUID.class), eq(bookingId), contains("Pickup verification code"), contains("Share Pickup Code"), anyString());
    }

    @Test
    void declineOfferMarksRejectedAndInsertsDispatchEvent() throws Exception {
        stubDriverLookup();
        stubAssignmentLock("OFFERED", false);
        when(jdbc.query(contains("WHERE da.id = ? AND da.driver_id = ?"), anyRowMapper(), eq(jobId), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    return List.of(mapper.mapRow(mockOfferResultSet(jobId, "REJECTED", false, "RAZORPAY_UPI"), 0));
                });
        stubStops();

        DriverOfferDto declined = service.declineOffer(userId, jobId, new DeclineOfferRequest("Too far from Indiranagar"));

        assertEquals("DECLINED", declined.offerStatus());
        assertNotEquals("AVAILABLE", declined.offerStatus());
        verify(jdbc).update(contains("SET assignment_status = 'REJECTED'"), eq("Too far from Indiranagar"), eq(jobId));
        verify(jdbc).update(contains("INSERT INTO public.dispatch_events"), eq(bookingId), eq(jobId), anyString(), eq(userId));
    }

    private void stubDriverLookup() {
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ?"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(driverId));
    }

    private void stubDriverLock(String kycStatus, String availabilityStatus, boolean cashBlocked) {
        when(jdbc.query(contains("FROM public.driver_profiles WHERE user_id = ? FOR UPDATE"), anyRowMapper(), eq(userId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(driverId);
                    when(rs.getString("kyc_status")).thenReturn(kycStatus);
                    when(rs.getString("availability_status")).thenReturn(availabilityStatus);
                    when(rs.getBoolean("cash_jobs_blocked")).thenReturn(cashBlocked);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubAssignmentLock(String assignmentStatus, boolean expired) {
        when(jdbc.query(contains("FROM public.driver_assignments WHERE id = ? AND driver_id = ? FOR UPDATE"), anyRowMapper(), eq(jobId), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(jobId);
                    when(rs.getObject("booking_id", UUID.class)).thenReturn(bookingId);
                    when(rs.getObject("vehicle_id", UUID.class)).thenReturn(vehicleId);
                    when(rs.getString("assignment_status")).thenReturn(assignmentStatus);
                    when(rs.getBoolean("expired")).thenReturn(expired);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubBookingLock(String bookingStatus, UUID assignedDriverId) {
        UUID customerUserId = UUID.randomUUID();
        when(jdbc.query(contains("FROM public.bookings b"), anyRowMapper(), eq(bookingId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bookingId);
                    when(rs.getObject("customer_user_id", UUID.class)).thenReturn(customerUserId);
                    when(rs.getString("booking_number")).thenReturn("PM-BLR-9012");
                    when(rs.getString("status")).thenReturn(bookingStatus);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(assignedDriverId);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private ResultSet mockOfferResultSet(UUID assignmentId, String assignmentStatus, boolean expired, String paymentMethod) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getObject("assignment_id", UUID.class)).thenReturn(assignmentId);
        when(rs.getString("assignment_status")).thenReturn(assignmentStatus);
        when(rs.getBoolean("offer_expired")).thenReturn(expired);
        when(rs.getTimestamp("expires_at")).thenReturn(Timestamp.from(Instant.now().plusSeconds(expired ? -60 : 300)));
        when(rs.getTimestamp("offered_at")).thenReturn(Timestamp.from(Instant.now().minusSeconds(30)));
        when(rs.getString("notes")).thenReturn("Too far from Indiranagar");
        when(rs.getObject("booking_id", UUID.class)).thenReturn(bookingId);
        when(rs.getString("booking_number")).thenReturn("PM-BLR-9012");
        when(rs.getString("booking_status")).thenReturn("ACCEPTED".equals(assignmentStatus) ? "DRIVER_ASSIGNED" : "SEARCHING_DRIVER");
        when(rs.getString("two_wheeler_type")).thenReturn("ELECTRIC_TWO_WHEELER");
        when(rs.getString("city")).thenReturn("Bengaluru");
        when(rs.getString("goods_description")).thenReturn("Sealed parcel");
        when(rs.getBigDecimal("estimated_weight_kg")).thenReturn(new BigDecimal("4.50"));
        when(rs.getBigDecimal("estimated_distance_km")).thenReturn(new BigDecimal("6.40"));
        when(rs.getObject("estimated_duration_min")).thenReturn(24);
        when(rs.getBigDecimal("estimated_fare_inr")).thenReturn(new BigDecimal("150.00"));
        when(rs.getBigDecimal("platform_commission_pct")).thenReturn(new BigDecimal("15.00"));
        when(rs.getString("payment_method")).thenReturn(paymentMethod);
        when(rs.getBigDecimal("payment_amount_inr")).thenReturn(new BigDecimal("150.00"));
        when(rs.getString("currency")).thenReturn("INR");
        when(rs.getTimestamp("started_at")).thenReturn(Timestamp.from(Instant.now()));
        when(rs.getTimestamp("pickup_otp_verified_at")).thenReturn(null);
        return rs;
    }

    private void stubStops() {
        when(jdbc.query(contains("FROM public.booking_stops"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of(
                        new DriverOfferStopDto(UUID.randomUUID(), "PICKUP", 0, "100ft Rd Indiranagar", "Indiranagar", "Asha", "+919800001111", 12.97, 77.64, null, null),
                        new DriverOfferStopDto(UUID.randomUUID(), "DROP", 1, "80ft Rd Koramangala", "Koramangala", "Vikram", "+919800002222", 12.93, 77.62, null, null)
                ));
    }

    @SuppressWarnings("unchecked")
    private <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }
}
