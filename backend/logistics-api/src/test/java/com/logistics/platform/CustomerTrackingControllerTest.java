package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse.AssignedDriverSummary;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse.LatestLocationView;
import com.logistics.platform.tracking.service.TrackingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class CustomerTrackingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TrackingService trackingService;

    @Test
    void unauthenticatedTrackingReturns401() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/bookings/" + UUID.randomUUID() + "/tracking"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "DRIVER")
    void driverIsForbiddenFromCustomerTrackingEndpoint() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/bookings/" + UUID.randomUUID() + "/tracking"))
                .andExpect(status().isForbidden());
    }

    @Test
    void authenticatedCustomerReceivesTrackingPayload() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        CustomerTrackingResponse response = new CustomerTrackingResponse(
                bookingId, "PM-20261229-TRK", "IN_TRANSIT", "SCOOTER",
                new BigDecimal("5.00"), 15, Instant.now(), null,
                new AssignedDriverSummary("Mahesh", new BigDecimal("4.80"), "KA01AB1234", "Honda", "Activa"),
                List.of(), List.of(),
                new LatestLocationView(12.95, 77.60, null, new BigDecimal("22.00"), new BigDecimal("6.00"), Instant.now())
        );

        when(trackingService.getCustomerTracking(eq(bookingId), eq(userId), eq(false))).thenReturn(response);

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/bookings/" + bookingId + "/tracking")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("IN_TRANSIT"))
                .andExpect(jsonPath("$.data.driver.driverName").value("Mahesh"))
                .andExpect(jsonPath("$.data.latestLocation.latitude").value(12.95));
    }
}
