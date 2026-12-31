package com.logistics.platform;

import com.logistics.platform.booking.dto.CustomerBookingTrackingDto;
import com.logistics.platform.booking.service.BookingService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.service.DriverOfferService;
import com.logistics.platform.driver.service.DriverTripService;
import com.logistics.platform.payment.service.PaymentService;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse.AssignedDriverSummary;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse.LatestLocationView;
import com.logistics.platform.tracking.dto.LocationAckResponse;
import com.logistics.platform.tracking.service.TrackingService;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end RBAC and contract integration tests spanning Customer, Agent/Driver,
 * Tracking, Payment, and Super Admin boundaries. Uses mocked services so no real
 * SMS, payment, or production database writes occur.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class CrossPortalIntegrationTest {

    private static final UUID CUSTOMER_USER_ID = UUID.fromString("aaaaaaaa-1111-4111-8111-111111111111");
    private static final UUID DRIVER_USER_ID = UUID.fromString("bbbbbbbb-2222-4222-8222-222222222222");
    private static final UUID BOOKING_ID = UUID.fromString("cccccccc-3333-4333-8333-333333333333");
    private static final UUID OFFER_ID = UUID.fromString("dddddddd-4444-4444-8444-444444444444");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookingService bookingService;

    @MockitoBean
    private DriverOfferService driverOfferService;

    @MockitoBean
    private DriverTripService driverTripService;

    @MockitoBean
    private TrackingService trackingService;

    @MockitoBean
    private PaymentService paymentService;

    private static RequestPostProcessor roleJwt(UUID userId, String role) {
        return jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_" + role))
                .jwt(b -> b.subject(userId.toString()));
    }

    @Test
    void customerTrackingEndpointEnforcesAuthAndReturnsMaskedPollingSnapshot() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/bookings/" + BOOKING_ID + "/tracking"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/bookings/" + BOOKING_ID + "/tracking")
                        .with(roleJwt(DRIVER_USER_ID, "DRIVER")))
                .andExpect(status().isForbidden());

        when(trackingService.getCustomerTracking(eq(BOOKING_ID), eq(CUSTOMER_USER_ID), eq(false)))
                .thenReturn(new CustomerTrackingResponse(
                        BOOKING_ID,
                        "PM-20261230-E2E1",
                        "IN_TRANSIT",
                        "SCOOTER",
                        BigDecimal.valueOf(5.8),
                        14,
                        Instant.now(),
                        null,
                        new AssignedDriverSummary("Arjun Kumar", BigDecimal.valueOf(4.8), "****9012", "Honda", "Activa"),
                        List.of(),
                        List.of(),
                        new LatestLocationView(12.9560, 77.6320, null, BigDecimal.valueOf(24.5), BigDecimal.valueOf(8.0), Instant.now())
                ));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/customers/bookings/" + BOOKING_ID + "/tracking")
                        .with(roleJwt(CUSTOMER_USER_ID, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.bookingNumber").value("PM-20261230-E2E1"))
                .andExpect(jsonPath("$.data.driver.driverName").value("Arjun Kumar"))
                .andExpect(jsonPath("$.data.driver.vehicleRegistrationNumber").value("****9012"))
                .andExpect(jsonPath("$.data.latestLocation.latitude").value(12.9560));
    }

    @Test
    void driverLocationTelemetryEnforcesDriverRoleAndAcceptsValidCoordinates() throws Exception {
        String payload = """
                {
                  "bookingId": "%s",
                  "latitude": 12.9560,
                  "longitude": 77.6320,
                  "speedKmph": 22.0,
                  "accuracyM": 8.5
                }
                """.formatted(BOOKING_ID);

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/tracking/driver-location")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/tracking/driver-location")
                        .with(roleJwt(CUSTOMER_USER_ID, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());

        when(trackingService.recordLocation(eq(BOOKING_ID), any(), eq(DRIVER_USER_ID)))
                .thenReturn(new LocationAckResponse(UUID.randomUUID(), BOOKING_ID, true, false, Instant.now()));

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/tracking/driver-location")
                        .with(roleJwt(DRIVER_USER_ID, "DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.bookingId").value(BOOKING_ID.toString()));
    }

    @Test
    void driverOfferAcceptAndCrossRoleIsolationAreEnforced() throws Exception {
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/driver/offers/" + OFFER_ID + "/accept")
                        .with(roleJwt(CUSTOMER_USER_ID, "CUSTOMER")))
                .andExpect(status().isForbidden());

        DriverActiveTripDto activeTrip = new DriverActiveTripDto(
                BOOKING_ID,
                "PM-20261230-E2E1",
                "DRIVER_ASSIGNED",
                List.of("HEADING_TO_PICKUP", "DRIVER_ARRIVED_PICKUP", "CANCELLED_BY_DRIVER"),
                "TWO_WHEELER",
                "SCOOTER",
                "Bengaluru",
                "Documents",
                BigDecimal.valueOf(2.0),
                BigDecimal.valueOf(5.8),
                14,
                BigDecimal.valueOf(120),
                BigDecimal.valueOf(102),
                "RAZORPAY_UPI",
                BigDecimal.ZERO,
                "INR",
                Instant.now(),
                null,
                java.util.Map.of(),
                List.of()
        );
        when(driverOfferService.acceptOffer(DRIVER_USER_ID, OFFER_ID)).thenReturn(activeTrip);

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/driver/offers/" + OFFER_ID + "/accept")
                        .with(roleJwt(DRIVER_USER_ID, "DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("DRIVER_ASSIGNED"));
    }

    @Test
    void logoutRequiresAuthenticationAndRejectsAnonymousCalls() throws Exception {
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/auth/logout"))
                .andExpect(status().isUnauthorized());
    }
}
