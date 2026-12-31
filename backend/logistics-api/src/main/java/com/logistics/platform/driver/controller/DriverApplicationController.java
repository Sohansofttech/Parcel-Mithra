package com.logistics.platform.driver.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.driver.dto.ApplyDriverRequest;
import com.logistics.platform.driver.dto.DriverPortalProfileResponse;
import com.logistics.platform.driver.service.DriverProfileService;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/driver")
@Tag(name = "Driver Application", description = "Self-service two-wheeler driver partner registration entry")
@SecurityRequirement(name = "bearer-jwt")
public class DriverApplicationController {

    private final DriverProfileService driverProfileService;
    private final CurrentUserService currentUserService;

    public DriverApplicationController(
            DriverProfileService driverProfileService,
            CurrentUserService currentUserService
    ) {
        this.driverProfileService = driverProfileService;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/apply")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Register the authenticated user as a two-wheeler driver applicant (NOT_SUBMITTED KYC)")
    public ResponseEntity<ApiResponse<DriverPortalProfileResponse>> applyAsDriver(
            @Valid @RequestBody ApplyDriverRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverProfileService.applyAsDriver(currentUserService.requireUserId(), request),
                "Driver partner profile initialized",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }
}
