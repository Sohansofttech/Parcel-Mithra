package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.tracking.dto.DriverActiveTripResponse;
import com.logistics.platform.tracking.dto.LocationAckResponse;
import com.logistics.platform.tracking.service.TrackingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
}
