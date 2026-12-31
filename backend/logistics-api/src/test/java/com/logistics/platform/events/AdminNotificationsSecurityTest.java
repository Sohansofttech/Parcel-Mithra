package com.logistics.platform.events;

import com.logistics.platform.admin.controller.AdminController;
import com.logistics.platform.admin.dto.AdminDtos.AdminMarkAllReadDto;
import com.logistics.platform.admin.dto.AdminDtos.AdminNotificationDto;
import com.logistics.platform.admin.dto.AdminDtos.AdminUnreadCountDto;
import com.logistics.platform.admin.service.AdminQueryService;
import com.logistics.platform.common.response.PageResponse;
import com.logistics.platform.config.CorsProperties;
import com.logistics.platform.security.CurrentUserService;
import com.logistics.platform.security.RestAccessDeniedHandler;
import com.logistics.platform.security.RestAuthenticationEntryPoint;
import com.logistics.platform.security.SecurityConfig;
import com.logistics.platform.security.SupabaseJwtProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminController.class)
@Import({
        SecurityConfig.class,
        CorsProperties.class,
        SupabaseJwtProperties.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class
})
@ActiveProfiles("dev")
class AdminNotificationsSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private AdminQueryService adminService;
    @MockitoBean private CurrentUserService currentUserService;
    @MockitoBean private AdminRealtimeHub realtimeHub;
    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private com.logistics.platform.auth.service.OtpTokenService otpTokenService;
    @MockitoBean private com.logistics.platform.auth.service.PortalAccessPolicy portalAccessPolicy;

    @Test
    void unauthenticatedRequestsAreRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/v1/admin/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/notifications/unread-count")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/notifications/stream")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/admin/notifications/read-all")).andExpect(status().isUnauthorized());
    }

    @Test
    void customerAndDriverRolesCannotAccessAdminNotifications() throws Exception {
        mockMvc.perform(get("/api/v1/admin/notifications")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/notifications/unread-count")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_DRIVER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/notifications/stream")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/admin/notifications/read-all")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_DRIVER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void superAdminCanListFilterCountMarkAllReadAndStream() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID notifId = UUID.randomUUID();
        when(currentUserService.requireUserId()).thenReturn(adminId);
        when(adminService.listNotifications(eq(adminId), eq(true), eq("BOOKINGS"), eq("PM"), eq(0), eq(20)))
                .thenReturn(new PageResponse<>(
                        List.of(new AdminNotificationDto(
                                notifId, "IN_APP", "BOOKINGS", "New Booking — PM-101",
                                "Customer placed a booking", false, null, Instant.now(),
                                null, "BOOKING", null, "INFO", "/super-admin/bookings", "booking:created:1"
                        )),
                        0, 20, 1, 1, false, false
                ));
        when(adminService.countUnreadNotifications(adminId)).thenReturn(new AdminUnreadCountDto(3L));
        when(adminService.markAllNotificationsRead(adminId)).thenReturn(new AdminMarkAllReadDto(3));
        when(realtimeHub.subscribe(adminId)).thenReturn(new SseEmitter(1_000L));

        mockMvc.perform(get("/api/v1/admin/notifications")
                        .param("unreadOnly", "true")
                        .param("category", "BOOKINGS")
                        .param("search", "PM")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].category").value("BOOKINGS"))
                .andExpect(jsonPath("$.data.items[0].actionUrl").value("/super-admin/bookings"));

        mockMvc.perform(get("/api/v1/admin/notifications/unread-count")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(3));

        mockMvc.perform(patch("/api/v1/admin/notifications/read-all")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedCount").value(3));

        mockMvc.perform(get("/api/v1/admin/notifications/stream")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))))
                .andExpect(status().isOk());
    }
}
