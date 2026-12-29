package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.dispatch.dto.DispatchResultResponse;
import com.logistics.platform.dispatch.dto.DriverOfferResponse;
import com.logistics.platform.dispatch.service.DispatchService;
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
class DriverOfferControllerTest {

    private static final String OFFERS_PATH = ApiConstants.API_V1_PREFIX + "/drivers/offers";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DispatchService dispatchService;

    @Test
    void unauthenticatedRequestReturns401() throws Exception {
        mockMvc.perform(get(OFFERS_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerRoleIsForbidden() throws Exception {
        mockMvc.perform(get(OFFERS_PATH))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminIsDeniedDriverOfferEndpoint() throws Exception {
        mockMvc.perform(get(OFFERS_PATH))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    void authenticatedDriverCanListAndAcceptOffers() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();

        when(dispatchService.listDriverOffers(eq(userId), eq("OFFERED"))).thenReturn(List.of(
                new DriverOfferResponse(
                        assignmentId, bookingId, "PM-20261229-XYZ", "OFFERED", vehicleId, "SCOOTER",
                        new BigDecimal("5.00"), new BigDecimal("4.20"), 15, new BigDecimal("72.00"),
                        "INR", null, null, Instant.now(), Instant.now().plusSeconds(60)
                )
        ));
        when(dispatchService.acceptOffer(eq(assignmentId), eq(userId))).thenReturn(
                new DispatchResultResponse(
                        bookingId, "PM-20261229-XYZ", "DRIVER_ASSIGNED", assignmentId,
                        driverId, vehicleId, "ACCEPTED", "OFFER_ACCEPTED", Instant.now()
                )
        );

        mockMvc.perform(get(OFFERS_PATH)
                        .param("status", "OFFERED")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].assignmentId").value(assignmentId.toString()));

        mockMvc.perform(post(OFFERS_PATH + "/" + assignmentId + "/accept")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bookingStatus").value("DRIVER_ASSIGNED"))
                .andExpect(jsonPath("$.data.eventType").value("OFFER_ACCEPTED"));
    }
}
