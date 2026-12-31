package com.logistics.platform.admin.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.List;

public final class AdminFinanceDtos {
    private AdminFinanceDtos() {}

    public record CodDriverDto(UUID driverId, String driverName, String phoneMasked,
                               BigDecimal totalCodCollectedInr, BigDecimal commissionInr,
                               BigDecimal settledInr, BigDecimal outstandingInr,
                               boolean codBlocked, String blockReason) {}

    public record CodSettlementDto(UUID id, UUID driverId, BigDecimal amountInr,
                                   String referenceNumber, String reason, UUID verifiedBy,
                                   Instant settledAt) {}

    public record CodCollectionDto(UUID bookingId, String bookingNumber, BigDecimal amountInr, Instant collectedAt) {}

    public record DriverCodOverviewDto(CodDriverDto summary, List<CodCollectionDto> collections,
                                       List<CodSettlementDto> settlements) {}

    public record CodSettlementRequest(
            @NotNull @DecimalMin(value = "0.01") BigDecimal amountInr,
            @NotBlank @Size(min = 4, max = 120) String referenceNumber,
            @NotBlank @Size(min = 5, max = 1000) String reason) {}

    public record CodAccessRequest(boolean blocked, @NotBlank @Size(min = 5, max = 1000) String reason) {}

    public record BankAccountDto(UUID driverId, String driverName, String phoneMasked,
                                 String accountHolderName, String bankName, String accountNumberMasked,
                                 String ifscCode, String upiId, String status, String rejectionReason,
                                 Instant reviewedAt, UUID reviewedBy) {}

    public record BankReviewRequest(
            @NotBlank @Pattern(regexp = "APPROVED|REJECTED") String status,
            @Size(max = 1000) String reason) {}

    public record PayoutDto(UUID id, UUID driverId, String driverName, String referenceNumber,
                            BigDecimal amountInr, String bankAccountMasked, String ifscCode,
                            String status, String externalTransferReference, String failureReason,
                            Instant initiatedAt, Instant settledAt) {}

    public record CreatePayoutRequest(@NotNull UUID driverId,
            @NotNull @DecimalMin(value = "0.01") BigDecimal amountInr,
            @NotBlank @Size(min = 4, max = 80) String referenceNumber) {}

    public record UpdatePayoutRequest(
            @NotBlank @Pattern(regexp = "PROCESSING|SUCCESSFUL|PROCESSED|FAILED") String status,
            @Size(max = 120) String externalTransferReference,
            @Size(max = 1000) String failureReason) {}
}
