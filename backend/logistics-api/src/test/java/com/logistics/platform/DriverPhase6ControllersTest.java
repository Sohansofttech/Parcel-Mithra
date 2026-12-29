package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.DriverEarningsSummaryDto;
import com.logistics.platform.driver.dto.DriverNotificationDto;
import com.logistics.platform.driver.dto.DriverPayoutDto;
import com.logistics.platform.driver.dto.DriverSupportTicketDto;
import com.logistics.platform.driver.service.DriverEarningsService;
import com.logistics.platform.driver.service.DriverNotificationService;
import com.logistics.platform.driver.service.DriverSupportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class DriverPhase6ControllersTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DriverEarningsService driverEarningsService;

    @MockitoBean
    private DriverNotificationService driverNotificationService;

    @MockitoBean
    private DriverSupportService driverSupportService;

    @Test
    void unauthenticatedRequestsReturn401AndCustomerGets403() throws Exception {
        for (String path : List.of(
                "/driver/earnings/summary",
                "/driver/earnings",
                "/driver/payouts",
                "/drivers/notifications",
                "/driver/support/tickets"
        )) {
            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + path))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));

            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + path)
                            .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                    .authorities(() -> "ROLE_CUSTOMER")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
        }
    }

    @Test
    void earningsSummaryAndPayoutsReturn200ForDriver() throws Exception {
        UUID userId = UUID.randomUUID();
        when(driverEarningsService.getEarningsSummary(userId, "week", "ALL"))
                .thenReturn(new DriverEarningsSummaryDto(
                        "INR",
                        new BigDecimal("365.00"),
                        new BigDecimal("-54.75"),
                        new BigDecimal("150.00"),
                        BigDecimal.ZERO,
                        new BigDecimal("-250.00"),
                        new BigDecimal("460.25"),
                        new BigDecimal("252.00"),
                        new BigDecimal("208.25"),
                        5,
                        new BigDecimal("185.00"),
                        new BigDecimal("1500.00"),
                        false
                ));
        when(driverEarningsService.listPayouts(userId)).thenReturn(List.of(
                new DriverPayoutDto(
                        UUID.randomUUID(), "UTR-HDFC-881", new BigDecimal("250.00"),
                        "INR", "XXXXXXXX7412", "HDFC0001234", "PROCESSED",
                        Instant.parse("2026-12-22T23:00:00Z"), Instant.parse("2026-12-22T23:10:00Z")
                )
        ));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/driver/earnings/summary")
                        .param("period", "week")
                        .param("entryType", "ALL")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.netEarningsInr").value(460.25))
                .andExpect(jsonPath("$.data.cashDueLimitInr").value(1500.00));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/driver/payouts")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].referenceNumber").value("UTR-HDFC-881"))
                .andExpect(jsonPath("$.data[0].status").value("PROCESSED"));
    }

    @Test
    void markNotificationReadReturns404ForAnotherUserAnd200ForOwner() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID notifId = UUID.randomUUID();

        when(driverNotificationService.markAsRead(userId, notifId))
                .thenThrow(new ResourceNotFoundException("Notification not found: " + notifId))
                .thenReturn(new DriverNotificationDto(
                        notifId, userId, null, "IN_APP", "SYSTEM",
                        "KYC Update", "Your document is queued.", Map.of("doc", "rc"),
                        true, Instant.parse("2026-12-28T08:00:00Z"), Instant.parse("2026-12-28T07:00:00Z")
                ));

        mockMvc.perform(patch(ApiConstants.API_V1_PREFIX + "/drivers/notifications/" + notifId + "/read")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errors[0].code").value("RESOURCE_NOT_FOUND"));

        mockMvc.perform(patch(ApiConstants.API_V1_PREFIX + "/drivers/notifications/" + notifId + "/read")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRead").value(true));
    }

    @Test
    void createSupportTicketValidatesLengthAndReturns201() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/driver/support/tickets")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "PAYOUT_OR_CASH",
                                  "subject": "Hi",
                                  "description": "Short"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));

        when(driverSupportService.createTicket(eq(userId), any()))
                .thenReturn(new DriverSupportTicketDto(
                        ticketId, "PM-TKT-20261228-AB12CD", "PAYOUT_OR_CASH",
                        null, null, "Weekly payout query", "Confirming NEFT payout reference for Dec 28.",
                        "MEDIUM", "OPEN", null, null, Instant.parse("2026-12-28T08:05:00Z")
                ));

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/driver/support/tickets")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "PAYOUT_OR_CASH",
                                  "subject": "Weekly payout query",
                                  "description": "Confirming NEFT payout reference for Dec 28."
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andExpect(jsonPath("$.data.priority").value("MEDIUM"));
    }
}
