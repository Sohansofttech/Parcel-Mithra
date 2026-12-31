package com.logistics.platform.driver.controller;

import com.logistics.platform.admin.dto.AdminFinanceDtos.DriverCodOverviewDto;
import com.logistics.platform.admin.service.AdminFinanceService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.security.CurrentUserService;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/driver/cod")
@PreAuthorize("hasRole('DRIVER')")
public class DriverCodController {
    private final AdminFinanceService service;
    private final CurrentUserService currentUserService;
    public DriverCodController(AdminFinanceService service, CurrentUserService currentUserService) {
        this.service=service; this.currentUserService=currentUserService;
    }
    @GetMapping
    public ResponseEntity<ApiResponse<DriverCodOverviewDto>> getOverview() {
        return ResponseEntity.ok(ApiResponse.ok(service.getDriverCodOverview(currentUserService.requireUserId()),
                "COD collection and settlement history retrieved",MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)));
    }
}
