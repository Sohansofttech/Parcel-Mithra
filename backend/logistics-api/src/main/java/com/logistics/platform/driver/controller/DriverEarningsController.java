package com.logistics.platform.driver.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.driver.dto.DriverEarningEntryDto;
import com.logistics.platform.driver.dto.DriverEarningsSummaryDto;
import com.logistics.platform.driver.dto.DriverPayoutDto;
import com.logistics.platform.driver.service.DriverEarningsService;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/driver")
@PreAuthorize("hasAnyRole('DRIVER', 'SUPER_ADMIN')")
@Tag(name = "Driver Earnings & Payouts", description = "Driver earnings summary, immutable ledger entries, and bank settlement payouts")
@SecurityRequirement(name = "bearer-jwt")
public class DriverEarningsController {

    private final DriverEarningsService driverEarningsService;
    private final CurrentUserService currentUserService;

    public DriverEarningsController(
            DriverEarningsService driverEarningsService,
            CurrentUserService currentUserService
    ) {
        this.driverEarningsService = driverEarningsService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/earnings/summary")
    @Operation(summary = "Get aggregated driver earnings summary and COD cash-due status")
    public ResponseEntity<ApiResponse<DriverEarningsSummaryDto>> getEarningsSummary(
            @RequestParam(defaultValue = "all") String period,
            @RequestParam(defaultValue = "ALL") String entryType
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverEarningsService.getEarningsSummary(currentUserService.requireUserId(), period, entryType),
                "Earnings summary retrieved",
                correlationId()
        ));
    }

    @GetMapping("/earnings")
    @Operation(summary = "List driver earnings ledger entries filtered by period and entryType")
    public ResponseEntity<ApiResponse<List<DriverEarningEntryDto>>> listEarnings(
            @RequestParam(defaultValue = "all") String period,
            @RequestParam(defaultValue = "ALL") String entryType
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                driverEarningsService.listEarnings(currentUserService.requireUserId(), period, entryType),
                "Earnings ledger retrieved",
                correlationId()
        ));
    }

    @GetMapping("/payouts")
    @Operation(summary = "List weekly bank payout settlements for the authenticated driver")
    public ResponseEntity<ApiResponse<List<DriverPayoutDto>>> listPayouts() {
        return ResponseEntity.ok(ApiResponse.ok(
                driverEarningsService.listPayouts(currentUserService.requireUserId()),
                "Driver payouts retrieved",
                correlationId()
        ));
    }

    private static String correlationId() {
        return MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY);
    }
}
