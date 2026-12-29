package com.logistics.platform.driver.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.driver.dto.DriverPortalProfileResponse;
import com.logistics.platform.driver.dto.DriverReviewDto;
import com.logistics.platform.driver.dto.UpdateBankDetailsRequest;
import com.logistics.platform.driver.dto.UpdateDriverPortalAvailabilityRequest;
import com.logistics.platform.driver.dto.UpdateDriverPortalProfileRequest;
import com.logistics.platform.driver.dto.UpdateServiceAreasRequest;
import com.logistics.platform.driver.service.DriverProfileService;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/driver")
@PreAuthorize("hasAnyRole('DRIVER', 'SUPER_ADMIN')")
@Tag(name = "Driver Profile & Availability", description = "Driver partner profile, duty availability, Bengaluru service-area, bank payout, and customer review APIs")
@SecurityRequirement(name = "bearer-jwt")
public class DriverProfileController {

    private final DriverProfileService driverProfileService;
    private final CurrentUserService currentUserService;

    public DriverProfileController(
            DriverProfileService driverProfileService,
            CurrentUserService currentUserService
    ) {
        this.driverProfileService = driverProfileService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/me")
    @Operation(summary = "Get authenticated driver profile, KYC state, service areas, and bank details")
    public ResponseEntity<ApiResponse<DriverPortalProfileResponse>> getMyProfile() {
        return ResponseEntity.ok(ApiResponse.ok(
                driverProfileService.getProfile(currentUserService.requireUserId()),
                "Driver profile retrieved",
                correlationId()
        ));
    }

    @PutMapping("/me")
    @Operation(summary = "Update authenticated driver contact and language preferences")
    public ResponseEntity<ApiResponse<DriverPortalProfileResponse>> updateMyProfile(
            @Valid @RequestBody UpdateDriverPortalProfileRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverProfileService.updateProfile(currentUserService.requireUserId(), request),
                "Driver profile updated",
                correlationId()
        ));
    }

    @PutMapping("/availability")
    @Operation(summary = "Update driver duty availability (OFFLINE, ONLINE, ON_TRIP)")
    public ResponseEntity<ApiResponse<DriverPortalProfileResponse>> updateAvailability(
            @Valid @RequestBody UpdateDriverPortalAvailabilityRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverProfileService.updateAvailability(currentUserService.requireUserId(), request),
                "Driver availability updated",
                correlationId()
        ));
    }

    @PutMapping("/service-areas")
    @Operation(summary = "Update preferred Bengaluru service zones and pickup radius")
    public ResponseEntity<ApiResponse<DriverPortalProfileResponse>> updateServiceAreas(
            @Valid @RequestBody UpdateServiceAreasRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverProfileService.updateServiceAreas(currentUserService.requireUserId(), request),
                "Driver service areas updated",
                correlationId()
        ));
    }

    @PutMapping("/bank-details")
    @Operation(summary = "Submit or update driver payout bank details (queued as PENDING verification)")
    public ResponseEntity<ApiResponse<DriverPortalProfileResponse>> updateBankDetails(
            @Valid @RequestBody UpdateBankDetailsRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverProfileService.updateBankDetails(currentUserService.requireUserId(), request),
                "Driver bank details updated",
                correlationId()
        ));
    }

    @GetMapping("/reviews")
    @Operation(summary = "List customer delivery ratings and comments for the authenticated driver")
    public ResponseEntity<ApiResponse<List<DriverReviewDto>>> getMyReviews() {
        return ResponseEntity.ok(ApiResponse.ok(
                driverProfileService.getReviews(currentUserService.requireUserId()),
                "Driver reviews retrieved",
                correlationId()
        ));
    }

    private static String correlationId() {
        return MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY);
    }
}
