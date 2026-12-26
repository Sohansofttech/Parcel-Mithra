package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class AdminSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void unauthenticatedAdminRequestReturns401() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/customers"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotAccessAdminDashboard() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(roles = "DRIVER")
    void driverCannotAccessKycQueue() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/kyc"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminReceivesHonest503WhenDatabaseNotConfigured() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("DATABASE_NOT_CONFIGURED"));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void kycRejectRequiresMandatoryReason() throws Exception {
        UUID docId = UUID.randomUUID();
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/admin/kyc/" + docId + "/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Request validation failed"));
    }
}
