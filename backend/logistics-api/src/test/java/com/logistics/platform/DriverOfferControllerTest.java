package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.dispatch.dto.DispatchResultResponse;
import com.logistics.platform.dispatch.dto.DriverOfferResponse;
import com.logistics.platform.dispatch.service.DispatchService;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverOfferDto;
import com.logistics.platform.driver.dto.DriverOfferStopDto;
import com.logistics.platform.driver.service.DriverOfferService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class DriverOfferControllerTest {

    private static final String OFFERS_PATH = ApiConstants.API_V1_PREFIX + "/drivers/offers";
    private static final String OFFERS_BASE = ApiConstants.API_V1_PREFIX + "/driver/offers";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DispatchService dispatchService;

    @MockitoBean
    private DriverOfferService driverOfferService;

    @Test
    void unauthenticatedRequestReturns401() throws Exception {
        mockMvc.perform(get(OFFERS_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerRoleIsForbidden() throws Exception {
        mockMvc.perform(get(OFFERS_PATH))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminIsDeniedDriverOfferEndpoint() throws Exception {
        mockMvc.perform(get(OFFERS_PATH))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    void authenticatedDriverCanListAndAcceptOffers() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();

        when(dispatchService.listDriverOffers(eq(userId), eq("OFFERED"))).thenReturn(List.of(
                new DriverOfferResponse(
                        assignmentId, bookingId, "PM-20261229-XYZ", "OFFERED", vehicleId, "SCOOTER",
                        new BigDecimal("5.00"), new BigDecimal("4.20"), 15, new BigDecimal("72.00"),
                        "INR", null, null, Instant.now(), Instant.now().plusSeconds(60)
                )
        ));
        when(dispatchService.acceptOffer(eq(assignmentId), eq(userId))).thenReturn(
                new DispatchResultResponse(
                        bookingId, "PM-20261229-XYZ", "DRIVER_ASSIGNED", assignmentId,
                        driverId, vehicleId, "ACCEPTED", "OFFER_ACCEPTED", Instant.now()
                )
        );

        mockMvc.perform(get(OFFERS_PATH)
                        .param("status", "OFFERED")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].assignmentId").value(assignmentId.toString()));

        mockMvc.perform(post(OFFERS_PATH + "/" + assignmentId + "/accept")
                        .with(jwt().jwt(j -> j.subject(userId.toString())).authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bookingStatus").value("DRIVER_ASSIGNED"))
                .andExpect(jsonPath("$.data.eventType").value("OFFER_ACCEPTED"));
    }

    @Test
    void unauthenticatedListOffersReturns401() throws Exception {
        mockMvc.perform(get(OFFERS_BASE))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    void customerJwtGets403OnDriverOffers() throws Exception {
        mockMvc.perform(get(OFFERS_BASE)
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                .authorities(() -> "ROLE_CUSTOMER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    void crossDriverOfferLookupReturns404() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();

        when(driverOfferService.getOffer(userId, jobId))
                .thenThrow(new ResourceNotFoundException("Job offer not found: " + jobId));

        mockMvc.perform(get(OFFERS_BASE + "/" + jobId)
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errors[0].code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void acceptOfferReturns409OnExpiredDoubleAcceptOfflineOrCashBlocked() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();

        when(driverOfferService.acceptOffer(userId, jobId))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "OFFER_EXPIRED", "Expired"))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "BOOKING_ALREADY_ASSIGNED", "Already assigned"))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "DRIVER_NOT_ONLINE", "Driver offline"))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "CASH_JOBS_BLOCKED", "COD blocked"));

        for (String expectedCode : List.of("OFFER_EXPIRED", "BOOKING_ALREADY_ASSIGNED", "DRIVER_NOT_ONLINE", "CASH_JOBS_BLOCKED")) {
            mockMvc.perform(post(OFFERS_BASE + "/" + jobId + "/accept")
                            .with(jwt().jwt(j -> j.subject(userId.toString()))
                                    .authorities(() -> "ROLE_DRIVER")))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.errors[0].code").value(expectedCode));
        }
    }

    @Test
    void acceptOfferReturns200WithActiveTripAndAllowedTransitions() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        DriverActiveTripDto trip = new DriverActiveTripDto(
                bookingId,
                "PM-BLR-9012",
                "DRIVER_ASSIGNED",
                List.of("HEADING_TO_PICKUP", "DRIVER_ARRIVED_PICKUP", "CANCELLED_BY_DRIVER"),
                "TWO_WHEELER",
                "ELECTRIC_TWO_WHEELER",
                "Bengaluru",
                "Sealed parcel",
                new BigDecimal("4.50"),
                new BigDecimal("6.40"),
                24,
                new BigDecimal("150.00"),
                new BigDecimal("127.50"),
                "RAZORPAY_UPI",
                BigDecimal.ZERO,
                "INR",
                Instant.parse("2026-12-28T07:00:00Z"),
                null,
                Map.of("acceptedAt", Instant.parse("2026-12-28T07:00:00Z")),
                List.of(
                        new DriverOfferStopDto(UUID.randomUUID(), "PICKUP", 0, "Indiranagar", "CMH Gate", "Asha", "+919800001111", 12.97, 77.64, null, null),
                        new DriverOfferStopDto(UUID.randomUUID(), "DROP", 1, "Koramangala", "Sony World", "Vikram", "+919800002222", 12.93, 77.62, null, null)
                )
        );
        when(driverOfferService.acceptOffer(userId, jobId)).thenReturn(trip);

        mockMvc.perform(post(OFFERS_BASE + "/" + jobId + "/accept")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(bookingId.toString()))
                .andExpect(jsonPath("$.data.status").value("DRIVER_ASSIGNED"))
                .andExpect(jsonPath("$.data.allowedTransitions[0]").value("HEADING_TO_PICKUP"));
    }

    @Test
    void declineOfferReturns200WithDeclinedStatus() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        DriverOfferDto declined = new DriverOfferDto(
                jobId, bookingId, "PM-BLR-9012", "SEARCHING_DRIVER", "DECLINED",
                "TWO_WHEELER", "SCOOTER", "Bengaluru", "Indiranagar", "Koramangala",
                null, null, List.of(), "Parcel", new BigDecimal("2.00"), new BigDecimal("5.00"),
                20, new BigDecimal("120.00"), new BigDecimal("102.00"),
                "RAZORPAY_UPI", BigDecimal.ZERO, "INR",
                Instant.now().plusSeconds(120), Instant.now(), "Too far"
        );
        when(driverOfferService.declineOffer(eq(userId), eq(jobId), any())).thenReturn(declined);

        mockMvc.perform(post(OFFERS_BASE + "/" + jobId + "/decline")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Too far\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.offerStatus").value("DECLINED"))
                .andExpect(jsonPath("$.data.declineReason").value("Too far"));
    }
}
