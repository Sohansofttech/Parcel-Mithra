package com.logistics.platform;

import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverOfferStopDto;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.PodUploadUrlRequest;
import com.logistics.platform.driver.dto.SubmitPodRequest;
import com.logistics.platform.driver.dto.TripTransitionRequest;
import com.logistics.platform.driver.service.PostgresDriverTripService;
import com.logistics.platform.tracking.dto.DriverActiveTripResponse;
import com.logistics.platform.tracking.exception.PickupOtpRejectedException;
import com.logistics.platform.tracking.service.PodService;
import com.logistics.platform.tracking.service.TrackingService;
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
    private TrackingService trackingService;
    private PodService podService;
    private PostgresDriverTripService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();
    private final UUID tripId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        trackingService = mock(TrackingService.class);
        podService = mock(PodService.class);
        service = new PostgresDriverTripService(jdbc, trackingService, podService);
    }

    @Test
    void getActiveTripReturnsNullWhenNoneActive() {
        stubDriverLookup();
        when(jdbc.query(contains("AND b.status IN"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of());

        assertNull(service.getActiveTrip(userId));
    }

    @Test
    void transitionTripPropagatesCanonicalForbiddenException() {
        when(trackingService.transitionTrip(eq(tripId), any(), eq(userId)))
                .thenThrow(new ForbiddenException("You are not the assigned driver for this booking."));

        assertThrows(ForbiddenException.class, () ->
                service.transitionTrip(userId, tripId, new TripTransitionRequest("HEADING_TO_PICKUP", null, null, null, null)));
    }

    @Test
    void transitionToLoadingDelegatesToTrackingServiceAndProjectsDto() throws Exception {
        stubDriverLookup();
        when(trackingService.transitionTrip(eq(tripId), any(), eq(userId)))
                .thenThrow(new PickupOtpRejectedException(HttpStatus.BAD_REQUEST, "INVALID_PICKUP_OTP", "Invalid OTP"))
                .thenReturn(new DriverActiveTripResponse(
                        tripId, "PM-BLR-9012", "LOADING", List.of("IN_TRANSIT"),
                        UUID.randomUUID(), "SCOOTER", "Parcel", new BigDecimal("2.00"),
                        new BigDecimal("5.00"), 15, new BigDecimal("200.00"), "INR", Instant.now(), List.of()
                ));

        PickupOtpRejectedException badOtp = assertThrows(PickupOtpRejectedException.class, () ->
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
        verify(trackingService).transitionTrip(
                eq(tripId),
                eq(new com.logistics.platform.tracking.dto.TripTransitionRequest("LOADING", "4821", null, 12.97, 77.64)),
                eq(userId)
        );
    }

    @Test
    void transitionToLoadingPropagatesLockoutExceptionFromTrackingService() {
        when(trackingService.transitionTrip(eq(tripId), any(), eq(userId)))
                .thenThrow(new PickupOtpRejectedException(HttpStatus.TOO_MANY_REQUESTS, "PICKUP_OTP_ATTEMPTS_EXCEEDED", "Locked"));

        PickupOtpRejectedException locked = assertThrows(PickupOtpRejectedException.class, () ->
                service.transitionTrip(userId, tripId, new TripTransitionRequest("LOADING", "4821", null, null, null)));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, locked.getStatus());
        assertEquals("PICKUP_OTP_ATTEMPTS_EXCEEDED", locked.getErrorCode());
    }

    @Test
    void createPodUploadUrlDelegatesToCanonicalPodService() {
        PodUploadUrlRequest req = new PodUploadUrlRequest("SIGNATURE", "signature.png", "image/png", 1024L);
        DocumentUploadUrlResponse expected = new DocumentUploadUrlResponse(
                null, "SIGNATURE", "SIGNATURE", "booking-attachments", userId + "/pod.png",
                "https://storage.example/upload/pod", "tok-1", 300, "signature.png", "image/png",
                1024L, "READY", null, null);
        when(podService.createPodUploadUrl(userId, tripId, req)).thenReturn(expected);

        DocumentUploadUrlResponse res = service.createPodUploadUrl(userId, tripId, req);

        assertEquals(expected, res);
        verify(podService).createPodUploadUrl(userId, tripId, req);
    }

    @Test
    void transitionToCancelledByDriverDelegatesToTrackingService() throws Exception {
        stubDriverLookup();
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
        verify(trackingService).transitionTrip(
                eq(tripId),
                eq(new com.logistics.platform.tracking.dto.TripTransitionRequest(
                        "CANCELLED_BY_DRIVER", null, "Customer unreachable", null, null)),
                eq(userId)
        );
    }

    @Test
    void submitProofOfDeliveryDelegatesToCanonicalPodService() {
        SubmitPodRequest req = new SubmitPodRequest("Vikram", "POD-901", "handover.jpg", null, null, null, false);
        DriverTripHistoryItemDto expected = new DriverTripHistoryItemDto(
                tripId, "PM-101", "COMPLETED", "TWO_WHEELER", "Bengaluru", "Koramangala", "Indiranagar",
                "Parcels", new BigDecimal("5.00"), new BigDecimal("5.20"), new BigDecimal("200.00"),
                new BigDecimal("170.00"), "RAZORPAY_UPI", BigDecimal.ZERO, "INR", Instant.now(), null,
                new DriverTripHistoryItemDto.PodSummaryDto(
                        "Vikram", "POD-901", "handover.jpg", null, null, false, BigDecimal.ZERO, Instant.now())
        );
        when(podService.submitProofOfDelivery(userId, tripId, req)).thenReturn(expected);

        DriverTripHistoryItemDto actual = service.submitProofOfDelivery(userId, tripId, req);

        assertEquals(expected, actual);
        verify(podService).submitProofOfDelivery(userId, tripId, req);
    }

    private void stubDriverLookup() {
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ?"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(driverId));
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

    private void stubStops() {
        when(jdbc.query(contains("FROM public.booking_stops WHERE booking_id"), anyRowMapper(), eq(tripId)))
                .thenReturn(List.of(
                        new DriverOfferStopDto(UUID.randomUUID(), "PICKUP", 0, "Indiranagar", "Indiranagar", "Asha", "+919800001111", 12.97, 77.64, null, null),
                        new DriverOfferStopDto(UUID.randomUUID(), "DROP", 1, "Koramangala", "Koramangala", "Vikram", "+919800002222", 12.93, 77.62, null, null)
                ));
    }

    @SuppressWarnings("unchecked")
    private <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }
}
