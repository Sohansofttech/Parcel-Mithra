package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.dispatch.dto.DispatchResultResponse;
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

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class AdminDispatchControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DispatchService dispatchService;

    @Test
    @WithMockUser(roles = "DRIVER")
    void driverRoleCannotTriggerAdminDispatch() throws Exception {
        UUID bookingId = UUID.randomUUID();
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/admin/bookings/" + bookingId + "/dispatch"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    void superAdminCanManuallyAssignDriver() throws Exception {
        UUID adminUserId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();

        when(dispatchService.adminAssignOrReassign(eq(bookingId), any(), eq(adminUserId))).thenReturn(
                new DispatchResultResponse(
                        bookingId, "PM-20261229-ADM", "DRIVER_ASSIGNED", assignmentId,
                        driverId, vehicleId, "ACCEPTED", "ADMIN_ASSIGNED", Instant.now()
                )
        );

        String body = """
                {
                  "driverId": "%s",
                  "vehicleId": "%s",
                  "reason": "Priority dispatch"
                }
                """.formatted(driverId, vehicleId);

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/admin/bookings/" + bookingId + "/assign")
                        .with(jwt().jwt(j -> j.subject(adminUserId.toString())).authorities(() -> "ROLE_SUPER_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.eventType").value("ADMIN_ASSIGNED"))
                .andExpect(jsonPath("$.data.driverId").value(driverId.toString()));
    }
}
