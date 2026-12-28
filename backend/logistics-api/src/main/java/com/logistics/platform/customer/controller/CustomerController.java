package com.logistics.platform.customer.controller;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.customer.dto.CustomerAddressRequest;
import com.logistics.platform.customer.dto.CustomerAddressResponse;
import com.logistics.platform.customer.dto.CustomerProfileResponse;
import com.logistics.platform.customer.dto.UpdateCustomerProfileRequest;
import com.logistics.platform.customer.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/customers")
@Tag(name = "Customers", description = "Authenticated customer profile and saved address management")
@SecurityRequirement(name = "bearer-jwt")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping("/me")
    @Operation(
            summary = "Get current customer profile",
            description = "Returns the authenticated customer's profile combined with read-only identity fields from profiles."
    )
    public ResponseEntity<ApiResponse<CustomerProfileResponse>> getMyProfile(Authentication authentication) {
        CustomerProfileResponse response = customerService.getMyProfile(authentication);
        return ResponseEntity.ok(ApiResponse.ok(
                response,
                "Customer profile fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PutMapping("/me")
    @Operation(
            summary = "Update current customer profile",
            description = "Updates customer-specific business details (company name, GSTIN, billing address, default city). Shared identity fields in profiles are not modified."
    )
    public ResponseEntity<ApiResponse<CustomerProfileResponse>> updateMyProfile(
            Authentication authentication,
            @Valid @RequestBody UpdateCustomerProfileRequest request
    ) {
        CustomerProfileResponse response = customerService.updateMyProfile(authentication, request);
        return ResponseEntity.ok(ApiResponse.ok(
                response,
                "Customer profile updated",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @GetMapping("/me/addresses")
    @Operation(
            summary = "List saved addresses",
            description = "Lists saved pickup and drop addresses owned by the authenticated customer."
    )
    public ResponseEntity<ApiResponse<List<CustomerAddressResponse>>> getMyAddresses(Authentication authentication) {
        List<CustomerAddressResponse> addresses = customerService.getMyAddresses(authentication);
        return ResponseEntity.ok(ApiResponse.ok(
                addresses,
                "Saved addresses fetched",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PostMapping("/me/addresses")
    @Operation(
            summary = "Create a saved address",
            description = "Creates a new saved pickup/drop address for the authenticated customer."
    )
    public ResponseEntity<ApiResponse<CustomerAddressResponse>> createAddress(
            Authentication authentication,
            @Valid @RequestBody CustomerAddressRequest request
    ) {
        CustomerAddressResponse created = customerService.createAddress(authentication, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                created,
                "Saved address created",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @PutMapping("/me/addresses/{id}")
    @Operation(
            summary = "Update a saved address",
            description = "Updates an existing saved address owned by the authenticated customer."
    )
    public ResponseEntity<ApiResponse<CustomerAddressResponse>> updateAddress(
            Authentication authentication,
            @PathVariable("id") UUID addressId,
            @Valid @RequestBody CustomerAddressRequest request
    ) {
        CustomerAddressResponse updated = customerService.updateAddress(authentication, addressId, request);
        return ResponseEntity.ok(ApiResponse.ok(
                updated,
                "Saved address updated",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }

    @DeleteMapping("/me/addresses/{id}")
    @Operation(
            summary = "Delete a saved address",
            description = "Deletes a saved address owned by the authenticated customer."
    )
    public ResponseEntity<ApiResponse<Void>> deleteAddress(
            Authentication authentication,
            @PathVariable("id") UUID addressId
    ) {
        customerService.deleteAddress(authentication, addressId);
        return ResponseEntity.ok(ApiResponse.ok(
                null,
                "Saved address deleted",
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        ));
    }
}
