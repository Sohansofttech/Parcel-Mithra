package com.logistics.platform.admin.controller;

import com.logistics.platform.admin.dto.DevDashboardKpiDto;
import com.logistics.platform.admin.dto.DevCustomerPreviewDto;
import com.logistics.platform.admin.service.DevPreviewQueryService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

/**
 * Local development-only, read-only aggregate KPI endpoint.
 * Active ONLY when Spring profile {@code dev-db} is enabled, {@code prod} is NOT active,
 * and {@code parcelmithra.dev-preview.enabled=true}. Rejects non-loopback requests.
 * All {@code /api/v1/admin/**} endpoints remain protected by {@code SUPER_ADMIN} JWT authorization.
 */
@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/dev")
@Profile("dev-db & !prod")
@ConditionalOnProperty(prefix = "parcelmithra.dev-preview", name = "enabled", havingValue = "true")
@Tag(name = "Dev Dashboard (Local Only)", description = "Read-only aggregate KPIs enabled strictly under dev-db profile for localhost")
public class DevDashboardController {

    private static final Logger log = LoggerFactory.getLogger(DevDashboardController.class);

    private final DevPreviewQueryService previewQueryService;

    public DevDashboardController(DevPreviewQueryService previewQueryService) {
        this.previewQueryService = previewQueryService;
    }

    @GetMapping("/dashboard")
    @Transactional(readOnly = true)
    @Operation(summary = "Get aggregate KPI counts (local dev-db only, no PII)")
    public ResponseEntity<ApiResponse<DevDashboardKpiDto>> getDevDashboard(HttpServletRequest request) {
        requireLoopback(request, "/api/v1/dev/dashboard");

        return ResponseEntity.ok(ApiResponse.ok(
                previewQueryService.getDashboard(),
                "Development aggregate KPI summary retrieved",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/customers")
    @Transactional(readOnly = true)
    @Operation(summary = "List minimal customer fields for the local read-only preview")
    public ResponseEntity<ApiResponse<List<DevCustomerPreviewDto>>> getDevCustomers(HttpServletRequest request) {
        requireLoopback(request, "/api/v1/dev/customers");
        return ResponseEntity.ok(ApiResponse.ok(
                previewQueryService.listCustomers(),
                "Local development customer preview retrieved",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    private static void requireLoopback(HttpServletRequest request, String endpoint) {
        String remoteAddr = request.getRemoteAddr();
        if (!isLoopbackAddress(remoteAddr)) {
            log.warn("Rejected non-loopback request to {} from {}", endpoint, remoteAddr);
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "DEV_LOCAL_ONLY",
                    "Development preview endpoints are restricted to local loopback requests only."
            );
        }
    }

    private static boolean isLoopbackAddress(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return false;
        }
        try {
            return InetAddress.getByName(remoteAddr).isLoopbackAddress();
        } catch (UnknownHostException ex) {
            return false;
        }
    }
}
