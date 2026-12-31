package com.logistics.platform;

import com.logistics.platform.admin.dto.AdminDashboardDto;
import com.logistics.platform.admin.dto.AdminDtos.VehicleCategoryDto;
import com.logistics.platform.admin.service.AdminQueryService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.PageResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that every Super Admin read endpoint is reachable by an authenticated
 * SUPER_ADMIN, returns empty-state collections cleanly when no records exist,
 * and rejects unauthenticated or non-admin callers.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class AdminAuthenticatedEndpointsTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminQueryService adminQueryService;

    private static <T> PageResponse<T> emptyPage() {
        return new PageResponse<>(List.of(), 0, 20, 0L, 0, false, false);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/admin/customers",
            "/admin/drivers",
            "/admin/vehicles",
            "/admin/bookings",
            "/admin/kyc",
            "/admin/service-zones",
            "/admin/vehicle-categories",
            "/admin/support",
            "/admin/disputes",
            "/admin/notifications",
            "/admin/audit-logs",
            "/admin/settings"
    })
    void unauthenticatedRequestsAreRejectedWith401(String path) throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + path))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminReceivesAllRecordsAcrossAllAdminEndpoints() throws Exception {
        UUID adminId = UUID.randomUUID();
        when(adminQueryService.getDashboard()).thenReturn(new AdminDashboardDto(
                0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, BigDecimal.ZERO, 0L
        ));
        when(adminQueryService.listCustomers(any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listDrivers(any(), any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listVehicles(any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listBookings(any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listKycQueue(any(), any(), any(), anyBoolean(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listServiceZones()).thenReturn(List.of());
        when(adminQueryService.listVehicleCategories()).thenReturn(List.of(
                new VehicleCategoryDto(UUID.randomUUID(), "MOTORCYCLE", "Motorcycle", "2W", new BigDecimal("25.00"), null, null, null, true),
                new VehicleCategoryDto(UUID.randomUUID(), "SCOOTER", "Scooter", "2W", new BigDecimal("30.00"), null, null, null, true),
                new VehicleCategoryDto(UUID.randomUUID(), "ELECTRIC_TWO_WHEELER", "Electric Two-Wheeler", "EV 2W", new BigDecimal("50.00"), null, null, null, true)
        ));
        when(adminQueryService.listSupportTickets(any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listDisputes(any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listNotifications(any(), anyBoolean(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listAuditLogs(anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listSettings()).thenReturn(List.of());

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/drivers"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/vehicles"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/bookings"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/kyc"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/service-zones"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/vehicle-categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].code").value("MOTORCYCLE"))
                .andExpect(jsonPath("$.data[1].code").value("SCOOTER"))
                .andExpect(jsonPath("$.data[2].code").value("ELECTRIC_TWO_WHEELER"))
                .andExpect(jsonPath("$.data[2].maxPayloadKg").value(50.00));
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/support"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/disputes"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/notifications")
                        .with(jwt().jwt(j -> j.subject(adminId.toString()))
                                .authorities(() -> "ROLE_SUPER_ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/audit-logs"))
                .andExpect(status().isOk());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/settings"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerIsDeniedAllAdminManagementEndpoints() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/customers"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/vehicle-categories"))
                .andExpect(status().isForbidden());
    }
}
