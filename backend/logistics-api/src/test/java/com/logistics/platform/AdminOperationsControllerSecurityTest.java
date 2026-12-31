package com.logistics.platform;

import com.logistics.platform.admin.dto.AdminOpsDtos.DashboardOverviewDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PayoutSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.SystemHealthDto;
import com.logistics.platform.admin.service.AdminOperationsService;
import com.logistics.platform.admin.service.AdminFinanceService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.PageResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Security, RBAC, and validation tests for all extended Super Admin Control Centre endpoints.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class AdminOperationsControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminOperationsService adminOperationsService;

    @MockitoBean
    private AdminFinanceService adminFinanceService;

    private static <T> PageResponse<T> emptyPage() {
        return new PageResponse<>(List.of(), 0, 20, 0L, 0, false, false);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/admin/dashboard/overview",
            "/admin/users",
            "/admin/agents",
            "/admin/live-tracking",
            "/admin/payments",
            "/admin/refunds",
            "/admin/pricing-rules",
            "/admin/payouts/summary",
            "/admin/payouts/agents",
            "/admin/payouts",
            "/admin/announcements",
            "/admin/reports",
            "/admin/audit-logs/search",
            "/admin/system/health"
            ,"/admin/finance/cod", "/admin/finance/bank-accounts", "/admin/finance/payouts"
    })
    void unauthenticatedRequestsAreRejectedWith401(String path) throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + path))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/admin/dashboard/overview",
            "/admin/users",
            "/admin/agents",
            "/admin/live-tracking",
            "/admin/payments",
            "/admin/pricing-rules",
            "/admin/payouts/summary",
            "/admin/reports",
            "/admin/system/health"
            ,"/admin/finance/cod", "/admin/finance/bank-accounts", "/admin/finance/payouts"
    })
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotAccessSuperAdminEndpoints(String path) throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + path))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(roles = "DRIVER")
    void driverCannotAccessPaymentsOrPricing() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/payments"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/pricing-rules"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminCanReachFinanceEndpoints() throws Exception {
        when(adminFinanceService.listCodDrivers(anyString(), anyInt(), anyInt())).thenReturn(emptyPage());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/finance/cod"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminCanLoadAllControlCentreModules() throws Exception {
        when(adminOperationsService.getDashboardOverview(anyInt())).thenReturn(new DashboardOverviewDto(
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO,
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()
        ));
        when(adminOperationsService.listUsers(any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.listAgents(any(), any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.getLiveTracking(any(), any())).thenReturn(List.of());
        when(adminOperationsService.listPayments(any(), any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.listRefunds(any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.listPricingRules(any(), any())).thenReturn(List.of());
        when(adminOperationsService.getPayoutSummary()).thenReturn(new PayoutSummaryDto(
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false
        ));
        when(adminOperationsService.listAgentEarnings(any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.listPayouts(any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.listAnnouncements(anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.searchAuditLogs(any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.getSystemHealth()).thenReturn(new SystemHealthDto("dev", false, Instant.now(), List.of()));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalVehicles").value(0))
                .andExpect(jsonPath("$.data.availableAgents").value(0))
                .andExpect(jsonPath("$.data.successfulPayments").value(0));
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/users"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/agents"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/live-tracking"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/payments"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/refunds"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/pricing-rules"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/payouts/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.realPayoutProviderConfigured").value(false));
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/audit-logs/search"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/system/health"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void validationRejectsBadRefundAndCancelAndRolePayloads() throws Exception {
        UUID id = UUID.randomUUID();
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/admin/payments/" + id + "/refund")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountInr\":0,\"reason\":\"x\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/admin/bookings/" + id + "/cancel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put(ApiConstants.API_V1_PREFIX + "/admin/users/" + id + "/role")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"HACKER\",\"reason\":\"bad role test\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch(ApiConstants.API_V1_PREFIX + "/admin/agents/" + id + "/availability")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"availabilityStatus\":\"FLYING\",\"reason\":\"invalid\"}"))
                .andExpect(status().isBadRequest());
    }
}
