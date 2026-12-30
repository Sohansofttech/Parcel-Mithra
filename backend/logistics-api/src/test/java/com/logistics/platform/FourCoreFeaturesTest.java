package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.PageResponse;
import com.logistics.platform.delivery.service.DeliveryCompletionOtpService;
import com.logistics.platform.delivery.service.DeliveryCompletionOtpService.DeliveryOtpIssuedResponse;
import com.logistics.platform.delivery.service.DeliveryCompletionOtpService.DeliveryOtpVerifyResult;
import com.logistics.platform.dispatch.service.DispatchService;
import com.logistics.platform.notification.service.CustomerNotificationService;
import com.logistics.platform.notification.service.CustomerNotificationService.MarkAllReadResponse;
import com.logistics.platform.notification.service.CustomerNotificationService.NotificationItemDto;
import com.logistics.platform.notification.service.CustomerNotificationService.UnreadCountDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for Delivery Completion OTP, Customer Notifications, and Dispatch proximity math.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class FourCoreFeaturesTest {

    private static final UUID CUSTOMER_ID = UUID.fromString("10101010-1010-4010-8010-101010101010");
    private static final UUID DRIVER_ID = UUID.fromString("20202020-2020-4020-8020-202020202020");
    private static final UUID BOOKING_ID = UUID.fromString("30303030-3030-4030-8030-303030303030");
    private static final UUID NOTIF_ID = UUID.fromString("40404040-4040-4040-8040-404040404040");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DeliveryCompletionOtpService deliveryOtpService;

    @MockitoBean
    private CustomerNotificationService customerNotificationService;

    private static RequestPostProcessor roleJwt(UUID userId, String role) {
        return jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_" + role))
                .jwt(b -> b.subject(userId.toString()));
    }

    @Test
    void dispatchHaversineDistanceMatchesBengaluruCoordinates() {
        assertEquals(0.0, DispatchService.haversineKm(12.9784, 77.6408, 12.9784, 77.6408), 0.001);
        double km = DispatchService.haversineKm(12.9784, 77.6408, 12.9352, 77.6245);
        assertTrue(km > 4.5 && km < 5.8, "Expected ~5.1 km between Indiranagar and Koramangala, got " + km);
    }

    @Test
    void deliveryCompletionOtpEndpointsEnforceRolesAndContracts() throws Exception {
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/bookings/" + BOOKING_ID + "/delivery-otp"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/bookings/" + BOOKING_ID + "/delivery-otp")
                        .with(roleJwt(DRIVER_ID, "DRIVER")))
                .andExpect(status().isForbidden());

        when(deliveryOtpService.generateForCustomer(BOOKING_ID, CUSTOMER_ID))
                .thenReturn(new DeliveryOtpIssuedResponse(BOOKING_ID, "PM-OTP-1", "654321", Instant.now().plusSeconds(900), 5, "IN_APP"));

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/bookings/" + BOOKING_ID + "/delivery-otp")
                        .with(roleJwt(CUSTOMER_ID, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.otp").value("654321"))
                .andExpect(jsonPath("$.data.channel").value("IN_APP"));

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/driver/trips/" + BOOKING_ID + "/verify-delivery-otp")
                        .with(roleJwt(CUSTOMER_ID, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otp\":\"654321\"}"))
                .andExpect(status().isForbidden());

        when(deliveryOtpService.verifyForDriver(eq(BOOKING_ID), eq(DRIVER_ID), eq("654321")))
                .thenReturn(new DeliveryOtpVerifyResult(BOOKING_ID, true, Instant.now()));

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/driver/trips/" + BOOKING_ID + "/verify-delivery-otp")
                        .with(roleJwt(DRIVER_ID, "DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otp\":\"654321\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").value(true));
    }

    @Test
    void customerNotificationEndpointsEnforceOwnershipRolesAndPagination() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/notifications"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/notifications")
                        .with(roleJwt(DRIVER_ID, "DRIVER")))
                .andExpect(status().isForbidden());

        NotificationItemDto item = new NotificationItemDto(
                NOTIF_ID, BOOKING_ID, "IN_APP", "BOOKING", "Booking Created", "We are searching for a partner.",
                false, null, Instant.now()
        );
        when(customerNotificationService.listForUser(CUSTOMER_ID, false, 0, 20))
                .thenReturn(new PageResponse<>(List.of(item), 0, 20, 1L, 1, false, false));
        when(customerNotificationService.countUnread(CUSTOMER_ID)).thenReturn(new UnreadCountDto(1L));
        when(customerNotificationService.markAsRead(CUSTOMER_ID, NOTIF_ID))
                .thenReturn(new NotificationItemDto(
                        NOTIF_ID, BOOKING_ID, "IN_APP", "BOOKING", "Booking Created", "We are searching for a partner.",
                        true, Instant.now(), Instant.now()
                ));
        when(customerNotificationService.markAllAsRead(CUSTOMER_ID)).thenReturn(new MarkAllReadResponse(1));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/notifications")
                        .with(roleJwt(CUSTOMER_ID, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].title").value("Booking Created"));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/notifications/unread-count")
                        .with(roleJwt(CUSTOMER_ID, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1));

        mockMvc.perform(patch(ApiConstants.API_V1_PREFIX + "/customers/notifications/" + NOTIF_ID + "/read")
                        .with(roleJwt(CUSTOMER_ID, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true));

        mockMvc.perform(patch(ApiConstants.API_V1_PREFIX + "/customers/notifications/read-all")
                        .with(roleJwt(CUSTOMER_ID, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedCount").value(1));
    }
}
