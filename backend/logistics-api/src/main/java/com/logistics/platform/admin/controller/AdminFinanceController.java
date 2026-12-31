package com.logistics.platform.admin.controller;

import com.logistics.platform.admin.dto.AdminFinanceDtos.*;
import com.logistics.platform.admin.service.AdminFinanceService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.common.response.PageResponse;
import com.logistics.platform.security.CurrentUserService;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/admin/finance")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminFinanceController {
    private final AdminFinanceService service;
    private final CurrentUserService currentUserService;

    public AdminFinanceController(AdminFinanceService service, CurrentUserService currentUserService) {
        this.service=service; this.currentUserService=currentUserService;
    }

    @GetMapping("/cod")
    public ResponseEntity<ApiResponse<PageResponse<CodDriverDto>>> listCod(@RequestParam(required=false) String search,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return ok(service.listCodDrivers(search,page,size),"COD dues retrieved");
    }
    @GetMapping("/cod/{driverId}/settlements")
    public ResponseEntity<ApiResponse<List<CodSettlementDto>>> settlements(@PathVariable UUID driverId) {
        return ok(service.listSettlements(driverId),"COD settlement history retrieved");
    }
    @PostMapping("/cod/{driverId}/settlements")
    public ResponseEntity<ApiResponse<CodSettlementDto>> settle(@PathVariable UUID driverId,@Valid @RequestBody CodSettlementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.recordSettlement(driverId,request,currentUserService.requireUserId()),"COD settlement recorded",correlationId()));
    }
    @PatchMapping("/cod/{driverId}/access")
    public ResponseEntity<ApiResponse<CodDriverDto>> setCodAccess(@PathVariable UUID driverId,@Valid @RequestBody CodAccessRequest request) {
        return ok(service.setCodAccess(driverId,request,currentUserService.requireUserId()),"COD access updated");
    }
    @GetMapping("/bank-accounts")
    public ResponseEntity<ApiResponse<PageResponse<BankAccountDto>>> bankAccounts(@RequestParam(required=false) String status,
            @RequestParam(required=false) String search,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return ok(service.listBankAccounts(status,search,page,size),"Driver bank accounts retrieved");
    }
    @PatchMapping("/bank-accounts/{driverId}")
    public ResponseEntity<ApiResponse<BankAccountDto>> reviewBank(@PathVariable UUID driverId,@Valid @RequestBody BankReviewRequest request) {
        return ok(service.reviewBankAccount(driverId,request,currentUserService.requireUserId()),"Bank account review recorded");
    }
    @GetMapping("/payouts")
    public ResponseEntity<ApiResponse<PageResponse<PayoutDto>>> payouts(@RequestParam(required=false) String status,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return ok(service.listPayouts(status,page,size),"Payouts retrieved");
    }
    @PostMapping("/payouts")
    public ResponseEntity<ApiResponse<PayoutDto>> createPayout(@Valid @RequestBody CreatePayoutRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createPayout(request,currentUserService.requireUserId()),"Payout record created; transfer is not yet confirmed",correlationId()));
    }
    @PatchMapping("/payouts/{payoutId}")
    public ResponseEntity<ApiResponse<PayoutDto>> updatePayout(@PathVariable UUID payoutId,@Valid @RequestBody UpdatePayoutRequest request) {
        return ok(service.updatePayout(payoutId,request,currentUserService.requireUserId()),"Payout status updated");
    }
    private <T> ResponseEntity<ApiResponse<T>> ok(T data,String message){return ResponseEntity.ok(ApiResponse.ok(data,message,correlationId()));}
    private static String correlationId(){return MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY);}
}
