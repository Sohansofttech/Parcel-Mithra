package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto.PodSummaryDto;
import com.logistics.platform.driver.service.DriverTripService;
import com.logistics.platform.tracking.dto.LocationAckResponse;
import com.logistics.platform.tracking.service.TrackingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class DriverTripAndTrackingControllerTest {

    private static final String TRIPS_BASE = ApiConstants.API_V1_PREFIX + "/driver/trips";
    private static final String TRACKING_URL = ApiConstants.API_V1_PREFIX + "/tracking/driver-location";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DriverTripService driverTripService;

    @MockitoBean
    private TrackingService trackingService;

    @Test
    void unauthenticatedTripAndTrackingEndpointsReturn401() throws Exception {
        mockMvc.perform(get(TRIPS_BASE + "/active"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));

        mockMvc.perform(post(TRACKING_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + UUID.randomUUID() + "\",\"latitude\":12.97,\"longitude\":77.59}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    void customerJwtGets403OnDriverTripsAndTracking() throws Exception {
        mockMvc.perform(get(TRIPS_BASE + "/active")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                .authorities(() -> "ROLE_CUSTOMER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));

        mockMvc.perform(post(TRACKING_URL)
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                .authorities(() -> "ROLE_CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + UUID.randomUUID() + "\",\"latitude\":12.97,\"longitude\":77.59}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    void transitionReturns409OnInvalidStageAnd400OnInvalidOtp() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();

        when(driverTripService.transitionTrip(eq(userId), eq(tripId), any()))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "INVALID_TRIP_TRANSITION", "Skipped stage"))
                .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PICKUP_OTP", "Wrong OTP"));

        mockMvc.perform(post(TRIPS_BASE + "/" + tripId + "/transition")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nextStatus\":\"IN_TRANSIT\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].code").value("INVALID_TRIP_TRANSITION"));

        mockMvc.perform(post(TRIPS_BASE + "/" + tripId + "/transition")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nextStatus\":\"LOADING\",\"pickupCode\":\"0000\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("INVALID_PICKUP_OTP"));
    }

    @Test
    void submitPodValidatesPayloadEnforcesCodAndCompletesTrip() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();

        mockMvc.perform(post(TRIPS_BASE + "/" + tripId + "/pod")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientName\":\"Vikram\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));

        when(driverTripService.submitProofOfDelivery(eq(userId), eq(tripId), any()))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "COD_CASH_CONFIRMATION_REQUIRED", "Confirm COD cash"))
                .thenReturn(new DriverTripHistoryItemDto(
                        tripId, "PM-BLR-9012", "COMPLETED", "TWO_WHEELER", "Bengaluru",
                        "Indiranagar", "Koramangala", "Parcel",
                        new BigDecimal("3.00"), new BigDecimal("6.00"),
                        new BigDecimal("200.00"), new BigDecimal("170.00"),
                        "CASH_ON_DELIVERY", new BigDecimal("200.00"), "INR",
                        Instant.parse("2026-12-28T07:30:00Z"), null,
                        new PodSummaryDto("Vikram", "POD-9012", "photo.jpg", userId + "/pod.jpg", null, true, new BigDecimal("200.00"), Instant.parse("2026-12-28T07:30:00Z"))
                ));

        mockMvc.perform(post(TRIPS_BASE + "/" + tripId + "/pod")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientName\":\"Vikram\",\"handoverReference\":\"POD-9012\",\"photoName\":\"photo.jpg\",\"cashCollectedConfirmed\":false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].code").value("COD_CASH_CONFIRMATION_REQUIRED"));

        mockMvc.perform(post(TRIPS_BASE + "/" + tripId + "/pod")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientName\":\"Vikram\",\"handoverReference\":\"POD-9012\",\"photoName\":\"photo.jpg\",\"cashCollectedConfirmed\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.pod.cashCollectedConfirmed").value(true));
    }

    @Test
    void driverLocationValidatesCoordinatesAndRecordsTelemetry() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID locationId = UUID.randomUUID();

        mockMvc.perform(post(TRACKING_URL)
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + bookingId + "\",\"latitude\":120.0,\"longitude\":77.59}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));

        mockMvc.perform(post(TRACKING_URL)
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9716,\"longitude\":77.5946}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));

        Instant persistedAt = Instant.parse("2026-12-28T07:35:00Z");
        when(trackingService.recordLocation(eq(bookingId), any(), eq(userId)))
                .thenReturn(new LocationAckResponse(locationId, bookingId, true, false, persistedAt));

        mockMvc.perform(post(TRACKING_URL)
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + bookingId + "\",\"latitude\":12.9716,\"longitude\":77.5946,\"headingDeg\":90.0,\"speedKmph\":28.5,\"accuracyM\":12.0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Driver location recorded"))
                .andExpect(jsonPath("$.data.id").value(locationId.toString()))
                .andExpect(jsonPath("$.data.bookingId").value(bookingId.toString()))
                .andExpect(jsonPath("$.data.recordedAt").value(persistedAt.toString()));

        when(trackingService.recordLocation(eq(bookingId), any(), eq(userId)))
                .thenReturn(new LocationAckResponse(locationId, bookingId, false, true, persistedAt));

        mockMvc.perform(post(TRACKING_URL)
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + bookingId + "\",\"latitude\":12.9716,\"longitude\":77.5946}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Driver location throttled"))
                .andExpect(jsonPath("$.data.id").value(locationId.toString()))
                .andExpect(jsonPath("$.data.bookingId").value(bookingId.toString()));
    }

    @Test
    void podUploadUrlEndpointIssuesSignedUploadPayload() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        String objectPath = userId + "/pod-" + tripId + "-photo-abc.jpg";

        when(driverTripService.createPodUploadUrl(eq(userId), eq(tripId), any()))
                .thenReturn(new DocumentUploadUrlResponse(
                        null,
                        "PHOTO",
                        "PHOTO",
                        "booking-attachments",
                        objectPath,
                        "https://nhhfccgxdngwkgklyfhh.supabase.co/storage/v1/object/upload/sign/booking-attachments/" + objectPath,
                        "signed-token",
                        300,
                        "pod-photo.jpg",
                        "image/jpeg",
                        204800L,
                        "READY",
                        Instant.parse("2026-12-28T07:40:00Z"),
                        null
                ));

        mockMvc.perform(post(TRIPS_BASE + "/" + tripId + "/pod/upload-url")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"artifactType\":\"PHOTO\",\"fileName\":\"pod.jpg\",\"mimeType\":\"image/jpeg\",\"sizeBytes\":204800}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.storageBucket").value("booking-attachments"))
                .andExpect(jsonPath("$.data.storagePath").value(objectPath))
                .andExpect(jsonPath("$.data.uploadUrl").isNotEmpty());
    }
}
