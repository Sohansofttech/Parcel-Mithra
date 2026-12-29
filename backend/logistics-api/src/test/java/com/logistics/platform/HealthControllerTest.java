package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@TestPropertySource(properties = {
        "app.supabase.jwt.issuer=",
        "app.supabase.jwt.jwks-uri="
})
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthEndpointReturnsUpAndHonestStatus() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists(ApiConstants.CORRELATION_ID_HEADER))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.service").value("Parcel Mithra Logistics API"))
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.data.version").value("v1"))
                .andExpect(jsonPath("$.data.databaseStatus").value("NOT_CONFIGURED"))
                .andExpect(jsonPath("$.data.authStatus").value("NOT_CONFIGURED"));
    }

    @Test
    void protectedEndpointFailsClosedWhenUnauthenticated() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }
}
