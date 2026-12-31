package com.logistics.platform;

import com.logistics.platform.booking.service.BookingService;
import com.logistics.platform.booking.service.BookingService.PickupOtpIssuedResponse;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.support.dto.PortalSupportDtos.CreateTicketRequest;
import com.logistics.platform.support.dto.PortalSupportDtos.Ticket;
import com.logistics.platform.support.service.PortalSupportService;
import com.logistics.platform.payment.service.PaymentService;
import com.logistics.platform.payment.service.PaymentService.PaymentView;
import com.logistics.platform.review.service.ReviewService;
import com.logistics.platform.review.service.ReviewService.CreateReviewRequest;
import com.logistics.platform.review.service.ReviewService.ReviewResponse;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class Phase3And4ControllersTest {

    private static final UUID CUSTOMER_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID DRIVER_ID = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID BOOKING_ID = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private BookingService bookingService;

    @MockitoBean
    private ReviewService reviewService;

    @MockitoBean
    private PortalSupportService portalSupportService;

    private static RequestPostProcessor roleJwt(UUID userId, String role) {
        return jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_" + role))
                .jwt(b -> b.subject(userId.toString()));
    }

    @Test
    void codPaymentEndpointEnforcesAuthAndReturnsPaymentView() throws Exception {
        String body = "{\"bookingId\":\"" + BOOKING_ID + "\"}";

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/payments/cod")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/payments/cod")
                        .with(roleJwt(DRIVER_ID, "DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        UUID paymentId = UUID.randomUUID();
        when(paymentService.recordCodPayment(BOOKING_ID, CUSTOMER_ID))
                .thenReturn(new PaymentView(
                        paymentId, BOOKING_ID, "PM-COD-101", new BigDecimal("140.00"),
                        "INR", "CASH_ON_DELIVERY", "PENDING", null, null, false, null, null, Instant.now()
                ));

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/payments/cod")
                        .with(roleJwt(CUSTOMER_ID, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.paymentMethod").value("CASH_ON_DELIVERY"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void pickupOtpEndpointEnforcesCustomerRoleAndReturnsFourDigitCode() throws Exception {
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/bookings/" + BOOKING_ID + "/pickup-otp"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/bookings/" + BOOKING_ID + "/pickup-otp")
                        .with(roleJwt(DRIVER_ID, "DRIVER")))
                .andExpect(status().isForbidden());

        when(bookingService.generatePickupOtp(BOOKING_ID, CUSTOMER_ID))
                .thenReturn(new PickupOtpIssuedResponse(BOOKING_ID, "PM-PKP-101", "PICKUP", "4829", null));

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/bookings/" + BOOKING_ID + "/pickup-otp")
                        .with(roleJwt(CUSTOMER_ID, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.otpType").value("PICKUP"))
                .andExpect(jsonPath("$.data.otp").value("4829"));
    }

    @Test
    void reviewsEndpointsEnforceCustomerRoleAndContract() throws Exception {
        String body = "{\"bookingId\":\"" + BOOKING_ID + "\",\"rating\":5,\"comment\":\"On time\"}";

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/reviews")
                        .with(roleJwt(DRIVER_ID, "DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        ReviewResponse review = new ReviewResponse(
                UUID.randomUUID(), BOOKING_ID, DRIVER_ID, 5, "On time", Instant.now()
        );
        when(reviewService.submitReview(eq(CUSTOMER_ID), eq(new CreateReviewRequest(BOOKING_ID, 5, "On time"))))
                .thenReturn(review);
        when(reviewService.getByBookingId(CUSTOMER_ID, BOOKING_ID))
                .thenReturn(review);

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/reviews")
                        .with(roleJwt(CUSTOMER_ID, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rating").value(5))
                .andExpect(jsonPath("$.data.comment").value("On time"));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/reviews/booking/" + BOOKING_ID)
                        .with(roleJwt(CUSTOMER_ID, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rating").value(5));
    }

    @Test
    void customerSupportTicketsEndpointsEnforceRoleAndPersistContract() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/support/tickets"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/support/tickets")
                        .with(roleJwt(DRIVER_ID, "DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"BOOKING\",\"subject\":\"Driver issue\",\"description\":\"Driver issue details here\"}"))
                .andExpect(status().isForbidden());

        Ticket dto = new Ticket(
                UUID.randomUUID(), "PM-SUP-20261231-0001", "CUSTOMER", "Test Customer",
                "PM-BOOK-1", "BOOKING", "Booking Support Request", "Need receipt PDF copy",
                "MEDIUM", "OPEN", Instant.now(), List.of()
        );
        when(portalSupportService.create(
                eq(CUSTOMER_ID),
                eq("CUSTOMER"),
                eq(new CreateTicketRequest("BOOKING", "PM-BOOK-1", "Booking Support Request", "Need receipt PDF copy"))
        )).thenReturn(dto);
        when(portalSupportService.list(CUSTOMER_ID, "CUSTOMER")).thenReturn(List.of(dto));

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/support/tickets")
                        .with(roleJwt(CUSTOMER_ID, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"BOOKING\",\"bookingNumber\":\"PM-BOOK-1\",\"subject\":\"Booking Support Request\",\"description\":\"Need receipt PDF copy\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.ticketNumber").value("PM-SUP-20261231-0001"))
                .andExpect(jsonPath("$.data.status").value("OPEN"));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/support/tickets")
                        .with(roleJwt(CUSTOMER_ID, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].ticketNumber").value("PM-SUP-20261231-0001"));
    }
}
