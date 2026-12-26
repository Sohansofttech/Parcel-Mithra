package com.logistics.platform.pricing.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.pricing.dto.PriceQuoteRequest;
import com.logistics.platform.pricing.dto.PriceQuoteResponse;
import com.logistics.platform.pricing.service.PricingQuoteService;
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

import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/customers/quotes")
@PreAuthorize("hasAnyRole('CUSTOMER', 'SUPER_ADMIN')")
@Tag(name = "Customer Pricing", description = "Customer delivery price quote generation APIs")
@SecurityRequirement(name = "bearer-jwt")
public class CustomerPricingController {

    private final PricingQuoteService pricingQuoteService;
    private final CurrentUserService currentUserService;

    public CustomerPricingController(
            PricingQuoteService pricingQuoteService,
            CurrentUserService currentUserService
    ) {
        this.pricingQuoteService = pricingQuoteService;
        this.currentUserService = currentUserService;
    }

    @PostMapping
    @Operation(summary = "Calculate and persist a two-wheeler delivery price quote")
    public ResponseEntity<ApiResponse<PriceQuoteResponse>> createQuote(
            @Valid @RequestBody PriceQuoteRequest request
    ) {
        UUID userId = currentUserService.requireUserId();
        PriceQuoteResponse response = pricingQuoteService.createQuote(request, userId);
        return ResponseEntity.ok(ApiResponse.ok(
                response,
                "Price quote generated",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }
}
