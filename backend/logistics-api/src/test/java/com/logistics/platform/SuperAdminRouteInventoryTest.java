package com.logistics.platform;

import com.logistics.platform.admin.dto.AdminDashboardDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.DashboardOverviewDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.DeliveryVerificationDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PaymentDetailDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PaymentSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PayoutSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.ReportsSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.SystemHealthDto;
import com.logistics.platform.admin.service.AdminOperationsService;
import com.logistics.platform.admin.service.AdminQueryService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.PageResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies every Super Admin module route resolves cleanly through Spring MVC,
 * static segments are not shadowed by path variables, and error handlers distinguish
 * 404 (missing route), 405 (wrong method), and 400 (malformed UUID).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class SuperAdminRouteInventoryTest {

    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID SAMPLE_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminQueryService adminQueryService;

    @MockitoBean
    private AdminOperationsService adminOperationsService;

    private static RequestPostProcessor superAdminJwt() {
        return jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))
                .jwt(builder -> builder.subject(ADMIN_ID.toString()));
    }

    private static <T> PageResponse<T> emptyPage() {
        return new PageResponse<>(List.of(), 0, 20, 0L, 0, false, false);
    }

    @Test
    void allNineteenSuperAdminModuleEndpointsMapWithout404() throws Exception {
        // AdminQueryService stubs
        when(adminQueryService.getDashboard()).thenReturn(new AdminDashboardDto(
                0, 0, 0, 0, 0, 0, 0, 0, BigDecimal.ZERO, 0
        ));
        when(adminQueryService.listCustomers(any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listDrivers(any(), any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listKycQueue(any(), any(), any(), anyBoolean(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listVehicles(any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listBookings(any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listServiceZones()).thenReturn(List.of());
        when(adminQueryService.listVehicleCategories()).thenReturn(List.of());
        when(adminQueryService.listSupportTickets(any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listDisputes(any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listNotifications(any(), anyBoolean(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listAuditLogs(anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminQueryService.listSettings()).thenReturn(List.of());

        // AdminOperationsService stubs
        when(adminOperationsService.getDashboardOverview(anyInt())).thenReturn(new DashboardOverviewDto(
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO,
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()
        ));
        when(adminOperationsService.getLiveTracking(any(), any())).thenReturn(List.of());
        when(adminOperationsService.listUsers(any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.listAgents(any(), any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.getDeliveryVerification(any())).thenReturn(new DeliveryVerificationDto(
                SAMPLE_ID, "PM-TEST-1", true, Instant.now(), "Recipient", "REF-1",
                false, false, false, BigDecimal.ZERO, Instant.now()
        ));
        when(adminOperationsService.listPricingRules(any(), any())).thenReturn(List.of());
        when(adminOperationsService.listPayments(any(), any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.exportPaymentsCsv(any(), any())).thenReturn("id,booking_number,amount_inr\n");
        when(adminOperationsService.getPaymentDetail(SAMPLE_ID)).thenReturn(new PaymentDetailDto(
                new PaymentSummaryDto(
                        SAMPLE_ID, SAMPLE_ID, "PM-TEST-1", SAMPLE_ID, "Test Customer",
                        BigDecimal.valueOf(120), "INR", "RAZORPAY_UPI", "CAPTURED",
                        "order_test", "pay_test", true, null, Instant.now(), Instant.now()
                ),
                BigDecimal.ZERO, BigDecimal.valueOf(120), List.of()
        ));
        when(adminOperationsService.listRefunds(any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.getPayoutSummary()).thenReturn(new PayoutSummaryDto(
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false
        ));
        when(adminOperationsService.listAgentEarnings(any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.listPayouts(any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.getReportsSummary(any(), any(), any())).thenReturn(new ReportsSummaryDto(
                "DAILY", "2026-12-01", "2026-12-29", 0, 0, 0, 0.0,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                0, 0, 0.0, 0, List.of(), List.of()
        ));
        when(adminOperationsService.exportReportCsv(any(), any(), any(), any(), any())).thenReturn("period,bookings\n");
        when(adminOperationsService.listAnnouncements(anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.searchAuditLogs(any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(emptyPage());
        when(adminOperationsService.getSystemHealth()).thenReturn(new SystemHealthDto("dev", true, Instant.now(), List.of()));

        String[] jsonGetPaths = {
                "/admin/dashboard",
                "/admin/dashboard/overview",
                "/admin/live-tracking",
                "/admin/users",
                "/admin/customers",
                "/admin/agents",
                "/admin/drivers",
                "/admin/kyc",
                "/admin/vehicles",
                "/admin/bookings",
                "/admin/bookings/" + SAMPLE_ID + "/verification",
                "/admin/pricing-rules",
                "/admin/service-zones",
                "/admin/vehicle-categories",
                "/admin/payments",
                "/admin/payments/" + SAMPLE_ID,
                "/admin/refunds",
                "/admin/payouts/summary",
                "/admin/payouts/agents",
                "/admin/payouts",
                "/admin/reports",
                "/admin/support",
                "/admin/disputes",
                "/admin/notifications",
                "/admin/announcements",
                "/admin/audit-logs",
                "/admin/audit-logs/search",
                "/admin/settings",
                "/admin/system/health"
        };

        for (String path : jsonGetPaths) {
            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + path).with(superAdminJwt()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }

        // Static CSV export routes must NOT be shadowed by /{paymentId} or similar path variables
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/payments/export").with(superAdminJwt()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(containsString("id,booking_number,amount_inr")));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/reports/export").with(superAdminJwt()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(containsString("period,bookings")));
    }

    @Test
    void wrongHttpMethodReturns405MethodNotAllowedNot404() throws Exception {
        mockMvc.perform(delete(ApiConstants.API_V1_PREFIX + "/admin/audit-logs").with(superAdminJwt()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("METHOD_NOT_ALLOWED"));

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/admin/system/health").with(superAdminJwt()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.errors[0].code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void invalidUuidPathVariableReturns400InvalidParameter() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/payments/not-a-uuid").with(superAdminJwt()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("INVALID_PARAMETER"));
    }

    @Test
    void unknownAdminRouteReturns404WithPathDetail() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/does-not-exist").with(superAdminJwt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Endpoint not found"))
                .andExpect(jsonPath("$.errors[0].code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.errors[0].message").value(containsString("does-not-exist")));
    }
}
