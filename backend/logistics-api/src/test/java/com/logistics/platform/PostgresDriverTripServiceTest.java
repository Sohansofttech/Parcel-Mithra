package com.logistics.platform;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverOfferStopDto;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.PodUploadUrlRequest;
import com.logistics.platform.driver.dto.SubmitPodRequest;
import com.logistics.platform.driver.dto.TripTransitionRequest;
import com.logistics.platform.driver.service.PostgresDriverTripService;
import com.logistics.platform.driver.service.StorageSignedUrlService;
import com.logistics.platform.driver.service.StorageSignedUrlService.SignedUploadUrl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostgresDriverTripServiceTest {

    private JdbcTemplate jdbc;
    private StorageSignedUrlService storageSignedUrlService;
    private PostgresDriverTripService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();
    private final UUID otherDriverId = UUID.randomUUID();
    private final UUID tripId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        storageSignedUrlService = mock(StorageSignedUrlService.class);
        service = new PostgresDriverTripService(jdbc, storageSignedUrlService);
    }

    @Test
    void getActiveTripReturnsNullWhenNoneActive() {
        stubDriverLookup();
        when(jdbc.query(contains("AND b.status IN"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of());

        assertNull(service.getActiveTrip(userId));
    }

    @Test
    void transitionTripRejectsCrossDriverOwnershipWith403() {
        stubDriverLookup();
        stubBookingLock(otherDriverId, "DRIVER_ASSIGNED", null);

        ApiException ex = assertThrows(ApiException.class, () ->
                service.transitionTrip(userId, tripId, new TripTransitionRequest("HEADING_TO_PICKUP", null, null, null, null)));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("TRIP_OWNERSHIP_FORBIDDEN", ex.getErrorCode());
    }

    @Test
    void transitionToLoadingRejectsWrongOtpAndAcceptsMatchingOtp() throws Exception {
        stubDriverLookup();
        String expectedHash = sha256("4821");
        stubBookingLock(driverId, "DRIVER_ARRIVED_PICKUP", expectedHash);

        ApiException badOtp = assertThrows(ApiException.class, () ->
                service.transitionTrip(userId, tripId, new TripTransitionRequest("LOADING", "9999", null, null, null)));
        assertEquals(HttpStatus.BAD_REQUEST, badOtp.getStatus());
        assertEquals("INVALID_PICKUP_OTP", badOtp.getErrorCode());

        stubTripHeader("LOADING", "RAZORPAY_UPI", new BigDecimal("200.00"));
        stubStops();
        when(jdbc.query(contains("FROM public.booking_status_history"), anyRowMapper(), eq(tripId))).thenReturn(List.of());
        when(jdbc.query(contains("FROM public.trip_tracking_events"), anyRowMapper(), eq(tripId))).thenReturn(List.of());

        DriverActiveTripDto updated = service.transitionTrip(
                userId,
                tripId,
                new TripTransitionRequest("LOADING", "4821", null, 12.97, 77.64)
        );

        assertEquals("LOADING", updated.status());
        assertEquals(List.of("IN_TRANSIT"), updated.allowedTransitions());
        verify(jdbc).update(contains("pickup_otp_verified_at = NOW()"), eq(tripId));
    }

    @Test
    void transitionToLoadingLocksOutAfterMaxFailedPickupOtpAttempts() throws Exception {
        stubDriverLookup();
        String expectedHash = sha256("4821");
        stubBookingLock(driverId, "DRIVER_ARRIVED_PICKUP", expectedHash);
        when(jdbc.queryForObject(contains("FROM public.trip_tracking_events"), eq(Long.class), eq(tripId), eq("PICKUP_OTP_FAILED")))
                .thenReturn((long) PostgresDriverTripService.MAX_PICKUP_OTP_ATTEMPTS - 1L,
                        (long) PostgresDriverTripService.MAX_PICKUP_OTP_ATTEMPTS);

        ApiException fifthFailure = assertThrows(ApiException.class, () ->
                service.transitionTrip(userId, tripId, new TripTransitionRequest("LOADING", "0000", null, null, null)));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, fifthFailure.getStatus());
        assertEquals("PICKUP_OTP_ATTEMPTS_EXCEEDED", fifthFailure.getErrorCode());

        ApiException lockedEvenWithValidOtp = assertThrows(ApiException.class, () ->
                service.transitionTrip(userId, tripId, new TripTransitionRequest("LOADING", "4821", null, null, null)));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, lockedEvenWithValidOtp.getStatus());
        assertEquals("PICKUP_OTP_ATTEMPTS_EXCEEDED", lockedEvenWithValidOtp.getErrorCode());
    }

    @Test
    void createPodUploadUrlScopesPathToUserAndValidatesStatus() throws Exception {
        stubDriverLookup();
        stubTripHeader("IN_TRANSIT", "RAZORPAY_UPI", new BigDecimal("200.00"));
        when(storageSignedUrlService.createSignedUploadUrl(eq("booking-attachments"), any(), eq("image/png")))
                .thenAnswer(inv -> {
                    String path = inv.getArgument(1);
                    return new SignedUploadUrl("https://storage.example/upload/" + path, "tok-1", "booking-attachments", path, 300);
                });

        DocumentUploadUrlResponse res = service.createPodUploadUrl(
                userId,
                tripId,
                new PodUploadUrlRequest("SIGNATURE", "signature.png", "image/png", 1024L)
        );

        assertEquals("booking-attachments", res.storageBucket());
        assertEquals(true, res.storagePath().startsWith(userId + "/pod-" + tripId + "-signature-"));
        assertEquals("READY", res.status());
    }

    @Test
    void submitPodRejectsCrossDriverStoragePathWith403() throws Exception {
        stubDriverPodLock(new BigDecimal("0.00"), new BigDecimal("1500.00"));
        stubBookingLock(driverId, "IN_TRANSIT", null);
        stubTripHeader("IN_TRANSIT", "RAZORPAY_UPI", new BigDecimal("200.00"));

        UUID otherUserId = UUID.randomUUID();
        ApiException ex = assertThrows(ApiException.class, () ->
                service.submitProofOfDelivery(
                        userId,
                        tripId,
                        new SubmitPodRequest("Vikram", "POD-123", "photo.jpg", otherUserId + "/pod.jpg", null, null, false)
                ));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("STORAGE_PATH_FORBIDDEN", ex.getErrorCode());
    }

    @Test
    void transitionToCancelledByDriverReleasesDriverBackOnline() throws Exception {
        stubDriverLookup();
        stubBookingLock(driverId, "DRIVER_ASSIGNED", null);
        when(jdbc.queryForObject(contains("FROM public.trip_tracking_events"), eq(Long.class), eq(tripId), eq("HEADING_TO_PICKUP")))
                .thenReturn(0L);
        stubTripHeader("CANCELLED_BY_DRIVER", "RAZORPAY_UPI", new BigDecimal("150.00"));
        stubStops();
        when(jdbc.query(contains("FROM public.booking_status_history"), anyRowMapper(), eq(tripId))).thenReturn(List.of());
        when(jdbc.query(contains("FROM public.trip_tracking_events"), anyRowMapper(), eq(tripId))).thenReturn(List.of());

        DriverActiveTripDto cancelled = service.transitionTrip(
                userId,
                tripId,
                new TripTransitionRequest("CANCELLED_BY_DRIVER", null, "Customer unreachable", null, null)
        );

        assertEquals("CANCELLED_BY_DRIVER", cancelled.status());
        verify(jdbc).update(contains("availability_status = 'ONLINE'::public.driver_availability"), eq(driverId));
        verify(jdbc).update(contains("assignment_status = 'UNASSIGNED'"), eq("Customer unreachable"), eq(tripId), eq(driverId));
    }

    @Test
    void submitPodEnforcesCodCashConfirmation() throws Exception {
        stubDriverPodLock(new BigDecimal("100.00"), new BigDecimal("1500.00"));
        stubBookingLock(driverId, "IN_TRANSIT", null);
        stubTripHeader("IN_TRANSIT", "CASH_ON_DELIVERY", new BigDecimal("200.00"));

        ApiException ex = assertThrows(ApiException.class, () ->
                service.submitProofOfDelivery(
                        userId,
                        tripId,
                        new SubmitPodRequest("Vikram", "POD-123", "photo.jpg", null, null, null, false)
                ));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("COD_CASH_CONFIRMATION_REQUIRED", ex.getErrorCode());
    }

    @Test
    void submitPodForPrepaidAppendsTripPayoutAndCommissionLedgerEntries() throws Exception {
        stubDriverPodLock(new BigDecimal("0.00"), new BigDecimal("1500.00"));
        stubBookingLock(driverId, "IN_TRANSIT", null);
        stubTripHeader("IN_TRANSIT", "RAZORPAY_UPI", new BigDecimal("200.00"));
        stubHistoryHeader("RAZORPAY_UPI", new BigDecimal("200.00"));
        stubStops();

        DriverTripHistoryItemDto completed = service.submitProofOfDelivery(
                userId,
                tripId,
                new SubmitPodRequest("Vikram", "POD-901", "handover.jpg", null, null, null, false)
        );

        assertEquals("COMPLETED", completed.status());
        verify(jdbc).update(
                contains("'TRIP_PAYOUT'::public.earning_entry_type"),
                eq(driverId),
                eq(tripId),
                eq(new BigDecimal("200.00")),
                any()
        );
        verify(jdbc).update(
                contains("'PLATFORM_COMMISSION'::public.earning_entry_type"),
                eq(driverId),
                eq(tripId),
                eq(new BigDecimal("-30.00")),
                any()
        );
        verify(jdbc).update(contains("completed_trips_count = completed_trips_count + 1"), eq(driverId));
    }

    @Test
    void submitPodForCodUpdatesCashDueAndTriggersBlockWhenLimitReached() throws Exception {
        stubDriverPodLock(new BigDecimal("1475.00"), new BigDecimal("1500.00"));
        stubBookingLock(driverId, "IN_TRANSIT", null);
        stubTripHeader("IN_TRANSIT", "CASH_ON_DELIVERY", new BigDecimal("200.00"));
        stubHistoryHeader("CASH_ON_DELIVERY", new BigDecimal("200.00"));
        stubStops();

        DriverTripHistoryItemDto completed = service.submitProofOfDelivery(
                userId,
                tripId,
                new SubmitPodRequest("Vikram", "POD-COD", "handover.jpg", null, null, null, true)
        );

        assertEquals("COMPLETED", completed.status());
        verify(jdbc).update(
                contains("'PLATFORM_COMMISSION'::public.earning_entry_type"),
                eq(driverId),
                eq(tripId),
                eq(new BigDecimal("-30.00")),
                any()
        );
        verify(jdbc).update(
                contains("cash_due_inr = ?, cash_jobs_blocked = ?"),
                eq(new BigDecimal("1505.00")),
                eq(true),
                eq(driverId)
        );
    }

    private void stubDriverLookup() {
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ?"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(driverId));
    }

    private void stubDriverPodLock(BigDecimal cashDue, BigDecimal cashLimit) {
        when(jdbc.query(contains("SELECT id, cash_due_inr, cash_due_limit_inr FROM public.driver_profiles WHERE user_id = ? FOR UPDATE"), anyRowMapper(), eq(userId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(driverId);
                    when(rs.getBigDecimal("cash_due_inr")).thenReturn(cashDue);
                    when(rs.getBigDecimal("cash_due_limit_inr")).thenReturn(cashLimit);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubBookingLock(UUID ownerDriverId, String status, String otpHash) {
        when(jdbc.query(contains("SELECT id, driver_id, status::TEXT AS status, pickup_otp_hash"), anyRowMapper(), eq(tripId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(tripId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(ownerDriverId);
                    when(rs.getString("status")).thenReturn(status);
                    when(rs.getString("pickup_otp_hash")).thenReturn(otpHash);
                    when(rs.getTimestamp("started_at")).thenReturn(Timestamp.from(Instant.now()));
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubTripHeader(String status, String paymentMethod, BigDecimal fareInr) throws Exception {
        when(jdbc.query(contains("b.pickup_otp_verified_at"), anyRowMapper(), eq(tripId), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("booking_id", UUID.class)).thenReturn(tripId);
                    when(rs.getString("booking_number")).thenReturn("PM-BLR-9012");
                    when(rs.getString("booking_status")).thenReturn(status);
                    when(rs.getString("two_wheeler_type")).thenReturn("ELECTRIC_TWO_WHEELER");
                    when(rs.getString("city")).thenReturn("Bengaluru");
                    when(rs.getString("goods_description")).thenReturn("Parcel");
                    when(rs.getBigDecimal("estimated_weight_kg")).thenReturn(new BigDecimal("3.00"));
                    when(rs.getBigDecimal("estimated_distance_km")).thenReturn(new BigDecimal("6.00"));
                    when(rs.getObject("estimated_duration_min")).thenReturn(20);
                    when(rs.getBigDecimal("estimated_fare_inr")).thenReturn(fareInr);
                    when(rs.getBigDecimal("platform_commission_pct")).thenReturn(new BigDecimal("15.00"));
                    when(rs.getString("payment_method")).thenReturn(paymentMethod);
                    when(rs.getBigDecimal("payment_amount_inr")).thenReturn(fareInr);
                    when(rs.getString("currency")).thenReturn("INR");
                    when(rs.getTimestamp("started_at")).thenReturn(Timestamp.from(Instant.now()));
                    when(rs.getTimestamp("pickup_otp_verified_at")).thenReturn(Timestamp.from(Instant.now()));
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubHistoryHeader(String paymentMethod, BigDecimal fareInr) throws Exception {
        when(jdbc.query(contains("LEFT JOIN public.delivery_proofs dpod"), anyRowMapper(), eq(tripId), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("booking_id", UUID.class)).thenReturn(tripId);
                    when(rs.getString("booking_number")).thenReturn("PM-BLR-9012");
                    when(rs.getString("booking_status")).thenReturn("COMPLETED");
                    when(rs.getString("city")).thenReturn("Bengaluru");
                    when(rs.getString("goods_description")).thenReturn("Parcel");
                    when(rs.getBigDecimal("estimated_weight_kg")).thenReturn(new BigDecimal("3.00"));
                    when(rs.getBigDecimal("estimated_distance_km")).thenReturn(new BigDecimal("6.00"));
                    when(rs.getBigDecimal("final_fare_inr")).thenReturn(fareInr);
                    when(rs.getBigDecimal("platform_commission_pct")).thenReturn(new BigDecimal("15.00"));
                    when(rs.getString("payment_method")).thenReturn(paymentMethod);
                    when(rs.getBigDecimal("payment_amount_inr")).thenReturn(fareInr);
                    when(rs.getString("currency")).thenReturn("INR");
                    when(rs.getTimestamp("completed_at")).thenReturn(Timestamp.from(Instant.now()));
                    when(rs.getString("cancellation_reason")).thenReturn(null);
                    when(rs.getString("pod_recipient_name")).thenReturn("Vikram");
                    when(rs.getString("pod_handover_reference")).thenReturn("POD-901");
                    when(rs.getString("pod_photo_path")).thenReturn(userId + "/pod-photo.jpg");
                    when(rs.getString("pod_signature_path")).thenReturn(null);
                    when(rs.getObject("pod_cash_confirmed")).thenReturn("CASH_ON_DELIVERY".equals(paymentMethod));
                    when(rs.getBigDecimal("pod_cash_collected_inr")).thenReturn("CASH_ON_DELIVERY".equals(paymentMethod) ? fareInr : BigDecimal.ZERO);
                    when(rs.getTimestamp("pod_delivered_at")).thenReturn(Timestamp.from(Instant.now()));
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubStops() {
        when(jdbc.query(contains("FROM public.booking_stops WHERE booking_id"), anyRowMapper(), eq(tripId)))
                .thenReturn(List.of(
                        new DriverOfferStopDto(UUID.randomUUID(), "PICKUP", 0, "Indiranagar", "Indiranagar", "Asha", "+919800001111", 12.97, 77.64, null, null),
                        new DriverOfferStopDto(UUID.randomUUID(), "DROP", 1, "Koramangala", "Koramangala", "Vikram", "+919800002222", 12.93, 77.62, null, null)
                ));
    }

    private static String sha256(String input) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
    }

    @SuppressWarnings("unchecked")
    private <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }
}
