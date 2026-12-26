package com.logistics.platform;

import com.logistics.platform.booking.dto.BookingResponse;
import com.logistics.platform.booking.dto.BookingResponse.BookingStopView;
import com.logistics.platform.booking.dto.BookingResponse.FareBreakdownView;
import com.logistics.platform.booking.service.BookingService;
import com.logistics.platform.booking.service.BookingService.BookingCreationResult;
import com.logistics.platform.common.constants.ApiConstants;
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
import java.util.List;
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
class CustomerBookingControllerTest {

    private static final String BOOKINGS_PATH = ApiConstants.API_V1_PREFIX + "/customers/bookings";
    private static final String VALID_BODY = """
            {
              "quoteId": "11111111-1111-1111-1111-111111111111",
              "pickup": {
                "addressLine": "MG Road, Bengaluru",
                "latitude": 12.9716,
                "longitude": 77.5946
              },
              "drop": {
                "addressLine": "Koramangala, Bengaluru",
                "latitude": 12.9352,
                "longitude": 77.6245
              },
              "estimatedWeightKg": 2.50,
              "idempotencyKey": "idem-123"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookingService bookingService;

    @Test
    void unauthenticatedCreateBookingReturns401() throws Exception {
        mockMvc.perform(post(BOOKINGS_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    @WithMockUser(roles = "DRIVER")
    void driverRoleIsForbiddenFromCustomerBookings() throws Exception {
        mockMvc.perform(post(BOOKINGS_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void weightAbove50KgReturns400ValidationError() throws Exception {
        String heavyBody = VALID_BODY.replace("2.50", "55.00");
        mockMvc.perform(post(BOOKINGS_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(heavyBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));
    }

    @Test
    void authenticatedCustomerCreatesBookingWith201AndEnvelope() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID quoteId = UUID.fromString("11111111-1111-1111-1111-111111111111");

        BookingResponse response = new BookingResponse(
                bookingId,
                "PM-20261226-ABCD1234",
                "REQUESTED",
                quoteId,
                "SCOOTER",
                UUID.randomUUID(),
                null,
                new BigDecimal("2.50"),
                new BigDecimal("3.00"),
                14,
                new BigDecimal("50.40"),
                "INR",
                null,
                List.of(
                        new BookingStopView(UUID.randomUUID(), "PICKUP", 0, "MG Road, Bengaluru", null, null, null, 12.9716, 77.5946, null),
                        new BookingStopView(UUID.randomUUID(), "DROP", 1, "Koramangala, Bengaluru", null, null, null, 12.9352, 77.6245, null)
                ),
                new FareBreakdownView(
                        new BigDecimal("30.00"), new BigDecimal("10.00"), new BigDecimal("0.00"),
                        new BigDecimal("0.00"), new BigDecimal("5.00"), new BigDecimal("0.00"),
                        new BigDecimal("5.40"), new BigDecimal("50.40"), "INR"
                ),
                Instant.parse("2026-12-26T07:05:00Z")
        );

        when(bookingService.createBooking(any(), eq(userId)))
                .thenReturn(new BookingCreationResult(201, response));

        mockMvc.perform(post(BOOKINGS_PATH)
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.bookingId").value(bookingId.toString()))
                .andExpect(jsonPath("$.data.status").value("REQUESTED"))
                .andExpect(jsonPath("$.data.quotedAmountInr").value(50.40));
    }
}
