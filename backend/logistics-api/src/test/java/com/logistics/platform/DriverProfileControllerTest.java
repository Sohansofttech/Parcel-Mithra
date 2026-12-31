package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.ApplyDriverRequest;
import com.logistics.platform.driver.dto.DriverBankDetailsDto;
import com.logistics.platform.driver.dto.DriverPortalProfileResponse;
import com.logistics.platform.driver.dto.DriverReviewDto;
import com.logistics.platform.driver.service.DriverProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class DriverProfileControllerTest {

    private static final String DRIVERS_BASE = ApiConstants.API_V1_PREFIX + "/driver";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DriverProfileService driverProfileService;

    @Test
    void unauthenticatedGetProfileReturns401() throws Exception {
        mockMvc.perform(get(DRIVERS_BASE + "/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    void customerJwtGets403OnDriversMe() throws Exception {
        mockMvc.perform(get(DRIVERS_BASE + "/me")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                .authorities(() -> "ROLE_CUSTOMER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("FORBIDDEN"));
    }

    @Test
    void customerJwtGets403OnDriverAndVehicleMatchers() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/driver/onboarding")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                .authorities(() -> "ROLE_CUSTOMER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/vehicles/me")
                        .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                .authorities(() -> "ROLE_CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void driverJwtGets200WithExpectedProfileFields() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();
        DriverPortalProfileResponse response = sampleProfile(driverId, userId, "APPROVED", "ONLINE");

        when(driverProfileService.getProfile(userId)).thenReturn(response);

        mockMvc.perform(get(DRIVERS_BASE + "/me")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(driverId.toString()))
                .andExpect(jsonPath("$.data.profileId").value(userId.toString()))
                .andExpect(jsonPath("$.data.fullName").value("Karthik Gowda"))
                .andExpect(jsonPath("$.data.phoneE164").value("+919845012345"))
                .andExpect(jsonPath("$.data.operatingCity").value("Bengaluru"))
                .andExpect(jsonPath("$.data.kycStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.availabilityStatus").value("ONLINE"))
                .andExpect(jsonPath("$.data.serviceAreas[0]").value("Indiranagar"))
                .andExpect(jsonPath("$.data.serviceRadiusKm").value(8))
                .andExpect(jsonPath("$.data.cashDueLimitInr").value(1500.00))
                .andExpect(jsonPath("$.data.cashJobsBlocked").value(false))
                .andExpect(jsonPath("$.data.bankDetails.ifscCode").value("HDFC0001234"));
    }

    @Test
    void updateProfileRejectsMatchingEmergencyContactAndNonBengaluruCity() throws Exception {
        UUID userId = UUID.randomUUID();
        String invalidBody = """
                {
                  "fullName": "Karthik Gowda",
                  "phoneE164": "+919845012345",
                  "emergencyContact": "+919845012345",
                  "operatingCity": "Mumbai",
                  "preferredLanguage": "English / Kannada"
                }
                """;

        mockMvc.perform(put(DRIVERS_BASE + "/me")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));
    }

    @Test
    void updateAvailabilityReturns409WhenKycNotApproved() throws Exception {
        UUID userId = UUID.randomUUID();
        when(driverProfileService.updateAvailability(eq(userId), any()))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "KYC_NOT_APPROVED", "KYC must be APPROVED before going ONLINE."));

        mockMvc.perform(put(DRIVERS_BASE + "/availability")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"availabilityStatus\":\"ONLINE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("KYC_NOT_APPROVED"));
    }

    @Test
    void updateAvailabilityReturns409WhenOfflineRequestedDuringActiveTrip() throws Exception {
        UUID userId = UUID.randomUUID();
        when(driverProfileService.updateAvailability(eq(userId), any()))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "ACTIVE_TRIP_IN_PROGRESS", "Cannot go OFFLINE during active trip."));

        mockMvc.perform(put(DRIVERS_BASE + "/availability")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"availabilityStatus\":\"OFFLINE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("ACTIVE_TRIP_IN_PROGRESS"));
    }

    @Test
    void updateServiceAreasValidatesRadiusAndBengaluruZones() throws Exception {
        UUID userId = UUID.randomUUID();

        mockMvc.perform(put(DRIVERS_BASE + "/service-areas")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceAreas\":[\"Indiranagar\"],\"serviceRadiusKm\":45}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));
    }

    @Test
    void updateBankDetailsValidatesIfscAndReturnsPendingStatus() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();

        mockMvc.perform(put(DRIVERS_BASE + "/bank-details")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountHolderName": "Karthik Gowda",
                                  "bankName": "HDFC Bank",
                                  "accountNumberMasked": "XXXXXXXX7412",
                                  "ifscCode": "BADIFSC",
                                  "upiId": "karthik@okhdfcbank"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));

        when(driverProfileService.updateBankDetails(eq(userId), any()))
                .thenReturn(sampleProfile(driverId, userId, "APPROVED", "ONLINE"));

        mockMvc.perform(put(DRIVERS_BASE + "/bank-details")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountHolderName": "Karthik Gowda",
                                  "bankName": "HDFC Bank",
                                  "accountNumberMasked": "XXXXXXXX7412",
                                  "ifscCode": "HDFC0001234",
                                  "upiId": "karthik@okhdfcbank"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.bankDetails.verificationStatus").value("PENDING"));
    }

    @Test
    void unauthenticatedApplyReturns401() throws Exception {
        mockMvc.perform(post(DRIVERS_BASE + "/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Karthik Gowda",
                                  "phoneE164": "+919845012345",
                                  "operatingCity": "Bengaluru",
                                  "twoWheelerOnlyAccepted": true
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
    }

    @Test
    void customerJwtCanApplyAsDriverAndGetsNotSubmittedProfile() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();
        DriverPortalProfileResponse response = sampleProfile(driverId, userId, "NOT_SUBMITTED", "OFFLINE");

        when(driverProfileService.applyAsDriver(eq(userId), any(ApplyDriverRequest.class))).thenReturn(response);

        mockMvc.perform(post(DRIVERS_BASE + "/apply")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Karthik Gowda",
                                  "phoneE164": "+919845012345",
                                  "operatingCity": "Bengaluru",
                                  "preferredLanguage": "English / Kannada",
                                  "serviceAreas": ["Indiranagar", "Koramangala"],
                                  "twoWheelerOnlyAccepted": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.kycStatus").value("NOT_SUBMITTED"))
                .andExpect(jsonPath("$.data.availabilityStatus").value("OFFLINE"));
    }

    @Test
    void applyRejectsMissingTwoWheelerDeclarationAndUnsupportedCity() throws Exception {
        UUID userId = UUID.randomUUID();
        mockMvc.perform(post(DRIVERS_BASE + "/apply")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Karthik Gowda",
                                  "phoneE164": "+919845012345",
                                  "operatingCity": "Delhi",
                                  "twoWheelerOnlyAccepted": false
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("VALIDATION_ERROR"));
    }

    @Test
    void getReviewsReturnsDriverReviews() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID reviewId = UUID.randomUUID();
        when(driverProfileService.getReviews(userId)).thenReturn(List.of(
                new DriverReviewDto(reviewId, "PM-20261223-8790", 5, "Prompt pickup", Instant.parse("2026-12-23T14:30:00Z"))
        ));

        mockMvc.perform(get(DRIVERS_BASE + "/reviews")
                        .with(jwt().jwt(j -> j.subject(userId.toString()))
                                .authorities(() -> "ROLE_DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].bookingNumber").value("PM-20261223-8790"))
                .andExpect(jsonPath("$.data[0].rating").value(5));
    }

    private DriverPortalProfileResponse sampleProfile(UUID driverId, UUID userId, String kycStatus, String availability) {
        return new DriverPortalProfileResponse(
                driverId,
                userId,
                "Karthik Gowda",
                "karthik@parcelmithra.example",
                "+919845012345",
                "+919845099887",
                "Bengaluru",
                "English / Kannada",
                "DRIVER",
                "ACTIVE",
                kycStatus,
                "KA0320210045812",
                LocalDate.of(2031, 8, 14),
                availability,
                new BigDecimal("4.86"),
                148,
                List.of("Indiranagar", "Koramangala"),
                8,
                new BigDecimal("185.00"),
                new BigDecimal("1500.00"),
                false,
                new DriverBankDetailsDto(
                        "Karthik Gowda",
                        "HDFC Bank",
                        "XXXXXXXX7412",
                        "HDFC0001234",
                        "karthik@okhdfcbank",
                        "PENDING",
                        null,
                        null
                )
        );
    }
}
