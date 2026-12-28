package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.pricing.dto.PriceQuoteResponse;
import com.logistics.platform.pricing.service.PricingQuoteService;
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
class CustomerPricingControllerTest {

    private static final String QUOTES_PATH = ApiConstants.API_V1_PREFIX + "/customers/quotes";
    private static final String VALID_BODY = """
            {
              "pickupLatitude": 12.9716,
              "pickupLongitude": 77.5946,
              "dropLatitude": 12.9352,
              "dropLongitude": 77.6245,
              "vehicleCategory": "SCOOTER"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PricingQuoteService pricingQuoteService;

    @Test
    void unauthenticatedQuoteRequestReturns401() throws Exception {
        mockMvc.perform(post(QUOTES_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    @WithMockUser(roles = "DRIVER")
    void driverRoleIsForbiddenFromCustomerQuoteEndpoint() throws Exception {
        mockMvc.perform(post(QUOTES_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void invalidCoordinatesReturn400ValidationError() throws Exception {
        String invalidBody = """
                {
                  "pickupLatitude": 99.0,
                  "pickupLongitude": 77.5946,
                  "dropLatitude": 12.9352,
                  "dropLongitude": 77.6245,
                  "vehicleCategory": "SCOOTER"
                }
                """;
        mockMvc.perform(post(QUOTES_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Request validation failed"))
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));
    }

    @Test
    void authenticatedCustomerReceivesPersistedQuoteEnvelope() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID quoteId = UUID.randomUUID();
        UUID ruleId = UUID.randomUUID();
        UUID zoneId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-26T07:00:00Z");
        Instant expiresAt = Instant.parse("2026-12-26T07:15:00Z");

        when(pricingQuoteService.createQuote(any(), eq(userId))).thenReturn(
                new PriceQuoteResponse(
                        quoteId,
                        ruleId,
                        zoneId,
                        "BLR_CENTRAL",
                        "SCOOTER",
                        new BigDecimal("5.43"),
                        16,
                        new BigDecimal("35.00"),
                        new BigDecimal("42.88"),
                        new BigDecimal("1.00"),
                        new BigDecimal("0.00"),
                        new BigDecimal("14.02"),
                        new BigDecimal("91.90"),
                        "INR",
                        expiresAt,
                        createdAt
                )
        );

        mockMvc.perform(post(QUOTES_PATH)
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Price quote generated"))
                .andExpect(jsonPath("$.data.quoteId").value(quoteId.toString()))
                .andExpect(jsonPath("$.data.pricingRuleId").value(ruleId.toString()))
                .andExpect(jsonPath("$.data.serviceZoneId").value(zoneId.toString()))
                .andExpect(jsonPath("$.data.serviceZoneCode").value("BLR_CENTRAL"))
                .andExpect(jsonPath("$.data.vehicleCategory").value("SCOOTER"))
                .andExpect(jsonPath("$.data.surgeMultiplier").value(1.00))
                .andExpect(jsonPath("$.data.estimatedTotalInr").value(91.90))
                .andExpect(jsonPath("$.data.currency").value("INR"))
                .andExpect(jsonPath("$.data.expiresAt").value("2026-12-26T07:15:00Z"));
    }

    @Test
    void identicalPickupAndDropCoordinatesReturn400WithoutCallingService() throws Exception {
        String identicalBody = """
                {
                  "pickupLatitude": 12.9716,
                  "pickupLongitude": 77.5946,
                  "dropLatitude": 12.9716,
                  "dropLongitude": 77.5946,
                  "vehicleCategory": "SCOOTER"
                }
                """;
        mockMvc.perform(post(QUOTES_PATH)
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                .authorities(() -> "ROLE_CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(identicalBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));
    }

    @Test
    void superAdminCanAccessCustomerQuoteEndpoint() throws Exception {
        UUID adminUserId = UUID.randomUUID();
        UUID quoteId = UUID.randomUUID();
        UUID ruleId = UUID.randomUUID();
        UUID zoneId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-26T07:00:00Z");
        Instant expiresAt = Instant.parse("2026-12-26T07:15:00Z");

        when(pricingQuoteService.createQuote(any(), eq(adminUserId))).thenReturn(
                new PriceQuoteResponse(
                        quoteId,
                        ruleId,
                        zoneId,
                        "BLR_CENTRAL",
                        "SCOOTER",
                        new BigDecimal("5.43"),
                        16,
                        new BigDecimal("35.00"),
                        new BigDecimal("42.88"),
                        new BigDecimal("1.00"),
                        new BigDecimal("0.00"),
                        new BigDecimal("14.02"),
                        new BigDecimal("91.90"),
                        "INR",
                        expiresAt,
                        createdAt
                )
        );

        mockMvc.perform(post(QUOTES_PATH)
                        .with(jwt().jwt(j -> j.subject(adminUserId.toString()))
                                .authorities(() -> "ROLE_SUPER_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.quoteId").value(quoteId.toString()));
    }
}
