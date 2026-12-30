package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.tracking.dto.DriverActiveTripResponse;
import com.logistics.platform.tracking.dto.LocationAckResponse;
import com.logistics.platform.tracking.dto.TripTransitionRequest;
import com.logistics.platform.tracking.exception.PickupOtpRejectedException;
import com.logistics.platform.tracking.service.PodService;
import com.logistics.platform.tracking.service.TrackingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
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
class DriverTripControllerTest {

    private static final String TRIPS_PATH = ApiConstants.API_V1_PREFIX + "/drivers/trips";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TrackingService trackingService;

    @MockitoBean
    private PodService podService;

    @Test
    void unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get(TRIPS_PATH + "/active"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerIsForbidden() throws Exception {
        mockMvc.perform(get(TRIPS_PATH + "/active"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminIsForbiddenFromDriverTripEndpoints() throws Exception {
        mockMvc.perform(get(TRIPS_PATH + "/active"))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidLocationPayloadReturns400ValidationError() throws Exception {
        UUID bookingId = UUID.randomUUID();
        String invalidBody = """
                {
                  "latitude": 99.0,
                  "longitude": 77.60,
                  "headingDeg": 400.0
                }
                """;
        mockMvc.perform(post(TRIPS_PATH + "/" + bookingId + "/location")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString())).authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));
    }

    @Test
    void driverCanFetchActiveTripTransitionAndSubmitLocation() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        DriverActiveTripResponse active = new DriverActiveTripResponse(
                bookingId, "PM-20261229-TRIP", "IN_TRANSIT", List.of("ARRIVED_DROP"),
                UUID.randomUUID(), "SCOOTER", "Parcels", new BigDecimal("4.00"),
                new BigDecimal("5.00"), 15, new BigDecimal("70.00"), "INR", Instant.now(), List.of()
        );

        when(trackingService.getActiveTrip(eq(userId))).thenReturn(active);
        when(trackingService.transitionTrip(eq(bookingId), any(), eq(userId))).thenReturn(active);
        when(trackingService.recordLocation(eq(bookingId), any(), eq(userId)))
                .thenReturn(new LocationAckResponse(bookingId, true, false, Instant.now()));

        mockMvc.perform(get(TRIPS_PATH + "/active")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bookingId").value(bookingId.toString()))
                .andExpect(jsonPath("$.data.status").value("IN_TRANSIT"));

        mockMvc.perform(post(TRIPS_PATH + "/" + bookingId + "/transition")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nextStatus\":\"IN_TRANSIT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_TRANSIT"));

        mockMvc.perform(post(TRIPS_PATH + "/" + bookingId + "/location")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.95,\"longitude\":77.60}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.persisted").value(true))
                .andExpect(jsonPath("$.data.throttled").value(false));
    }

    @Test
    void transitionForwardsPickupCodeAndMapsOtpAndPodErrors() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        when(trackingService.transitionTrip(
                eq(bookingId),
                eq(new TripTransitionRequest("LOADING", "4821", null, null, null)),
                eq(userId)))
                .thenReturn(new DriverActiveTripResponse(
                        bookingId, "PM-20261229-TRIP", "LOADING", List.of("IN_TRANSIT"),
                        UUID.randomUUID(), "SCOOTER", "Parcels", new BigDecimal("4.00"),
                        new BigDecimal("5.00"), 15, new BigDecimal("70.00"), "INR", Instant.now(), List.of()
                ));

        mockMvc.perform(post(TRIPS_PATH + "/" + bookingId + "/transition")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nextStatus\":\"LOADING\",\"pickupCode\":\"4821\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("LOADING"));

        when(trackingService.transitionTrip(
                eq(bookingId),
                eq(new TripTransitionRequest("COMPLETED", null, null, null, null)),
                eq(userId)))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "POD_REQUIRED", "Submit Proof of Delivery via /pod"));

        mockMvc.perform(post(TRIPS_PATH + "/" + bookingId + "/transition")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nextStatus\":\"COMPLETED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].code").value("POD_REQUIRED"));

        when(trackingService.transitionTrip(
                eq(bookingId),
                eq(new TripTransitionRequest("LOADING", "0000", null, null, null)),
                eq(userId)))
                .thenThrow(new PickupOtpRejectedException(HttpStatus.TOO_MANY_REQUESTS, "PICKUP_OTP_ATTEMPTS_EXCEEDED", "Locked"));

        mockMvc.perform(post(TRIPS_PATH + "/" + bookingId + "/transition")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nextStatus\":\"LOADING\",\"pickupCode\":\"0000\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errors[0].code").value("PICKUP_OTP_ATTEMPTS_EXCEEDED"));
    }

    @Test
    void podUploadUrlAndSubmissionDelegateToCanonicalPodService() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        when(podService.createPodUploadUrl(eq(userId), eq(bookingId), any()))
                .thenReturn(new DocumentUploadUrlResponse(
                        null, "PHOTO", "PHOTO", "booking-attachments",
                        userId + "/pod.jpg", "https://storage.example/upload", "tok", 300,
                        "pod.jpg", "image/jpeg", 1024L, "READY", Instant.now(), null
                ));

        mockMvc.perform(post(TRIPS_PATH + "/" + bookingId + "/pod/upload-url")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"artifactType\":\"PHOTO\",\"fileName\":\"pod.jpg\",\"mimeType\":\"image/jpeg\",\"sizeBytes\":1024}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.storageBucket").value("booking-attachments"));

        when(podService.submitProofOfDelivery(eq(userId), eq(bookingId), any()))
                .thenReturn(new DriverTripHistoryItemDto(
                        bookingId, "PM-20261229-TRIP", "COMPLETED", "TWO_WHEELER", "Bengaluru",
                        "Pickup", "Drop", "Parcels", new BigDecimal("4.00"), new BigDecimal("5.00"),
                        new BigDecimal("150.00"), new BigDecimal("127.50"), "RAZORPAY_UPI",
                        BigDecimal.ZERO, "INR", Instant.now(), null, null
                ));

        mockMvc.perform(post(TRIPS_PATH + "/" + bookingId + "/pod")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientName\":\"Vikram\",\"photoName\":\"pod.jpg\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }
}
