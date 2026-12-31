package com.logistics.platform.driver.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.driver.dto.DriverProfileResponse;
import com.logistics.platform.driver.dto.DriverOnboardingRequest;
import com.logistics.platform.driver.service.DriverService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Customer-authenticated entry point for starting driver onboarding. */
@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/customers/driver-application")
public class DriverApplicationController {

    private final DriverService driverService;

    public DriverApplicationController(DriverService driverService) {
        this.driverService = driverService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Submit initial driver application details")
    public ResponseEntity<ApiResponse<DriverProfileResponse>> submit(
            Authentication authentication,
            @Valid @RequestBody DriverOnboardingRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverService.submitOnboarding(authentication, request),
                "Driver application submitted for review",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }
}
