package com.logistics.platform.admin.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Request and response records for the complete Super Admin Control Centre API.
 * Never exposes secrets, API keys, passwords, raw bank account numbers, or raw OTP hashes.
 */
public final class AdminOpsDtos {

    private AdminOpsDtos() {
    }

    // ── A. Dashboard Overview ─────────────────────────────────────────────────

    public record TimeSeriesPointDto(
            String label,
            long bookings,
            long completed,
            long cancelled,
            BigDecimal revenueInr,
            long newCustomers,
            long activeAgents
    ) {
    }

    public record StatusCountDto(
            String status,
            long count
    ) {
    }

    public record RecentRegistrationDto(
            UUID userId,
            String fullName,
            String phone,
            String role,
            String accountStatus,
            Instant createdAt
    ) {
    }

    public record PendingApprovalDto(
            UUID id,
            UUID driverId,
            String driverName,
            String itemType,
            String documentType,
            String status,
            Instant submittedAt
    ) {
    }

    public record RecentPaymentBriefDto(
            UUID id,
            UUID bookingId,
            String bookingNumber,
            BigDecimal amountInr,
            String paymentMethod,
            String status,
            boolean signatureVerified,
            Instant createdAt
    ) {
    }

    public record DashboardOverviewDto(
            long totalCustomers,
            long totalAgents,
            long totalVehicles,
            long activeAgents,
            long availableAgents,
            long verifiedAgents,
            long pendingAgentVerification,
            long totalBookings,
            long todaysBookings,
            long pendingBookings,
            long completedDeliveries,
            long cancelledBookings,
            long activeDeliveries,
            BigDecimal totalRevenueInr,
            BigDecimal todaysRevenueInr,
            long pendingPayments,
            long successfulPayments,
            long refundRequests,
            long openDisputes,
            BigDecimal platformCommissionInr,
            BigDecimal agentPayoutsInr,
            List<TimeSeriesPointDto> trendSeries,
            List<StatusCountDto> bookingStatusDistribution,
            List<AdminDtos.BookingSummaryDto> recentBookings,
            List<RecentPaymentBriefDto> recentPayments,
            List<RecentRegistrationDto> recentRegistrations,
            List<PendingApprovalDto> pendingApprovals,
            List<AdminDtos.AuditLogDto> recentAdminActivity,
            long pendingVehicleApprovals,
            long pendingBankApprovals,
            BigDecimal outstandingCodInr,
            long pendingPayouts,
            long openSupportTickets
    ) {
        public DashboardOverviewDto(
                long totalCustomers,
                long totalAgents,
                long totalVehicles,
                long activeAgents,
                long availableAgents,
                long verifiedAgents,
                long pendingAgentVerification,
                long totalBookings,
                long todaysBookings,
                long pendingBookings,
                long completedDeliveries,
                long cancelledBookings,
                long activeDeliveries,
                BigDecimal totalRevenueInr,
                BigDecimal todaysRevenueInr,
                long pendingPayments,
                long successfulPayments,
                long refundRequests,
                long openDisputes,
                BigDecimal platformCommissionInr,
                BigDecimal agentPayoutsInr,
                List<TimeSeriesPointDto> trendSeries,
                List<StatusCountDto> bookingStatusDistribution,
                List<AdminDtos.BookingSummaryDto> recentBookings,
                List<RecentPaymentBriefDto> recentPayments,
                List<RecentRegistrationDto> recentRegistrations,
                List<PendingApprovalDto> pendingApprovals,
                List<AdminDtos.AuditLogDto> recentAdminActivity
        ) {
            this(
                    totalCustomers, totalAgents, totalVehicles, activeAgents, availableAgents, verifiedAgents,
                    pendingAgentVerification, totalBookings, todaysBookings, pendingBookings, completedDeliveries,
                    cancelledBookings, activeDeliveries, totalRevenueInr, todaysRevenueInr, pendingPayments,
                    successfulPayments, refundRequests, openDisputes, platformCommissionInr, agentPayoutsInr,
                    trendSeries, bookingStatusDistribution, recentBookings, recentPayments, recentRegistrations,
                    pendingApprovals, recentAdminActivity,
                    0L, 0L, BigDecimal.ZERO, 0L, 0L
            );
        }
    }

    // ── B. User Management ────────────────────────────────────────────────────

    public record AdminUserSummaryDto(
            UUID userId,
            String fullName,
            String email,
            String phone,
            String role,
            String accountStatus,
            boolean phoneVerified,
            long bookingsCount,
            Instant createdAt
    ) {
    }

    public record AgentPerformanceBriefDto(
            UUID driverId,
            String kycStatus,
            String availabilityStatus,
            BigDecimal ratingAvg,
            int completedTripsCount,
            long cancelledTripsCount,
            BigDecimal totalEarningsInr
    ) {
    }

    public record AdminUserDetailDto(
            AdminUserSummaryDto profile,
            List<String> roles,
            List<AdminDtos.BookingSummaryDto> bookingHistory,
            List<PaymentSummaryDto> paymentHistory,
            AgentPerformanceBriefDto agentPerformance
    ) {
    }

    public record UpdateUserRoleRequest(
            @NotBlank
            @Pattern(regexp = "CUSTOMER|DRIVER|SUPER_ADMIN", message = "Role must be CUSTOMER, DRIVER, or SUPER_ADMIN.")
            String role,
            @NotBlank
            @Size(min = 5, max = 500, message = "Reason must be between 5 and 500 characters.")
            String reason
    ) {
    }

    // ── C. Agent Management ───────────────────────────────────────────────────

    public record MaskedBankAccountDto(
            String accountHolderName,
            String bankName,
            String accountNumberMasked,
            String ifscCode,
            String upiIdMasked,
            String verificationStatus
    ) {
    }

    public record AgentReviewDto(
            UUID id,
            UUID bookingId,
            String bookingNumber,
            String customerName,
            short rating,
            String comment,
            Instant createdAt
    ) {
    }

    public record AdminAgentSummaryDto(
            UUID driverId,
            UUID userId,
            String fullName,
            String email,
            String phone,
            String licenseNumber,
            String kycStatus,
            String availabilityStatus,
            String operatingCity,
            BigDecimal ratingAvg,
            long assignedDeliveries,
            int completedDeliveries,
            long cancelledDeliveries,
            BigDecimal totalEarningsInr,
            boolean active,
            String bankVerificationStatus,
            Instant lastLocationAt,
            Instant createdAt
    ) {
    }

    public record AdminAgentDetailDto(
            AdminAgentSummaryDto profile,
            MaskedBankAccountDto bankAccount,
            List<AdminDtos.DriverDocumentDto> documents,
            List<AdminDtos.VehicleSummaryDto> vehicles,
            List<AdminDtos.BookingSummaryDto> recentDeliveries,
            List<AgentReviewDto> reviews
    ) {
    }

    public record UpdateAgentAvailabilityRequest(
            @NotBlank
            @Pattern(regexp = "ONLINE|OFFLINE", message = "Availability must be ONLINE or OFFLINE.")
            String availabilityStatus,
            @NotBlank
            @Size(min = 5, max = 500, message = "Reason must be between 5 and 500 characters.")
            String reason
    ) {
    }

    // ── D. Live Tracking ──────────────────────────────────────────────────────

    public record LiveTrackingItemDto(
            UUID bookingId,
            String bookingNumber,
            String bookingStatus,
            UUID driverId,
            String agentName,
            String agentPhoneMasked,
            String availabilityStatus,
            String customerName,
            String pickupAddress,
            Double pickupLatitude,
            Double pickupLongitude,
            String dropAddress,
            Double dropLatitude,
            Double dropLongitude,
            Double currentLatitude,
            Double currentLongitude,
            BigDecimal speedKmph,
            Integer estimatedDurationMin,
            BigDecimal estimatedDistanceKm,
            Instant lastLocationUpdatedAt,
            boolean staleLocation
    ) {
    }

    // ── E. Booking Operations ─────────────────────────────────────────────────

    public record AssignAgentRequest(
            @NotNull(message = "driverId is required.")
            UUID driverId,
            UUID vehicleId,
            @Size(max = 500, message = "Notes cannot exceed 500 characters.")
            String notes
    ) {
    }

    public record AdminCancelBookingRequest(
            @NotBlank(message = "Cancellation reason is mandatory.")
            @Size(min = 5, max = 500, message = "Reason must be between 5 and 500 characters.")
            String reason
    ) {
    }

    public record DeliveryVerificationDto(
            UUID bookingId,
            String bookingNumber,
            boolean pickupOtpVerified,
            Instant pickupOtpVerifiedAt,
            String recipientName,
            String handoverReference,
            boolean hasPhotoProof,
            boolean hasSignatureProof,
            boolean cashCollectedConfirmed,
            BigDecimal cashCollectedInr,
            Instant deliveredAt
    ) {
    }

    // ── F. Payments & Refunds ─────────────────────────────────────────────────

    public record PaymentSummaryDto(
            UUID id,
            UUID bookingId,
            String bookingNumber,
            UUID customerId,
            String customerName,
            BigDecimal amountInr,
            String currency,
            String paymentMethod,
            String status,
            String razorpayOrderId,
            String razorpayPaymentId,
            boolean signatureVerified,
            String failureReason,
            Instant paidAt,
            Instant createdAt
    ) {
    }

    public record RefundDto(
            UUID id,
            UUID paymentId,
            String bookingNumber,
            String razorpayRefundId,
            BigDecimal amountInr,
            String status,
            String reason,
            UUID initiatedBy,
            Instant processedAt,
            Instant createdAt
    ) {
    }

    public record PaymentDetailDto(
            PaymentSummaryDto payment,
            BigDecimal totalRefundedInr,
            BigDecimal refundableRemainingInr,
            List<RefundDto> refunds
    ) {
    }

    public record InitiateRefundRequest(
            @NotNull(message = "Refund amount is required.")
            @DecimalMin(value = "0.01", message = "Refund amount must be positive.")
            BigDecimal amountInr,
            @NotBlank(message = "Refund reason is mandatory.")
            @Size(min = 5, max = 500, message = "Reason must be between 5 and 500 characters.")
            String reason
    ) {
    }

    // ── G. Pricing & Fare Management ──────────────────────────────────────────

    public record PricingRuleDto(
            UUID id,
            UUID serviceZoneId,
            String serviceZoneName,
            UUID vehicleCategoryId,
            String categoryCode,
            String categoryName,
            BigDecimal maxPayloadKg,
            BigDecimal baseFareInr,
            BigDecimal baseDistanceKm,
            BigDecimal perKmRateInr,
            BigDecimal perMinWaitingInr,
            BigDecimal minimumFareInr,
            BigDecimal surgeMultiplierCap,
            BigDecimal platformCommissionPct,
            BigDecimal taxPct,
            Instant effectiveFrom,
            Instant effectiveTo,
            boolean active,
            Instant updatedAt
    ) {
    }

    public record UpsertPricingRuleRequest(
            UUID serviceZoneId,
            @NotBlank(message = "categoryCode is required.")
            String categoryCode,
            @NotNull @DecimalMin("0.00") BigDecimal baseFareInr,
            @NotNull @DecimalMin("0.00") BigDecimal baseDistanceKm,
            @NotNull @DecimalMin("0.00") BigDecimal perKmRateInr,
            @NotNull @DecimalMin("0.00") BigDecimal perMinWaitingInr,
            @NotNull @DecimalMin("0.00") BigDecimal minimumFareInr,
            @NotNull @DecimalMin("1.00") @DecimalMax("5.00") BigDecimal surgeMultiplierCap,
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal platformCommissionPct,
            @NotNull @DecimalMin("0.00") @DecimalMax("50.00") BigDecimal taxPct,
            Instant effectiveFrom,
            Instant effectiveTo,
            boolean active,
            @NotBlank @Size(min = 5, max = 500) String reason
    ) {
    }

    public record ToggleActiveRequest(
            boolean active,
            @NotBlank @Size(min = 5, max = 500) String reason
    ) {
    }

    // ── H. Agent Earnings & Payouts ───────────────────────────────────────────

    public record PayoutSummaryDto(
            BigDecimal totalAgentEarningsInr,
            BigDecimal pendingEarningsInr,
            BigDecimal eligiblePayoutsInr,
            BigDecimal completedPayoutsInr,
            BigDecimal platformCommissionInr,
            boolean realPayoutProviderConfigured
    ) {
    }

    public record AgentEarningSummaryDto(
            UUID driverId,
            String agentName,
            String phoneMasked,
            long completedBookings,
            BigDecimal grossTripEarningsInr,
            BigDecimal platformCommissionInr,
            BigDecimal netSettledInr,
            BigDecimal pendingSettlementInr,
            String bankVerificationStatus
    ) {
    }

    public record AgentPayoutDto(
            UUID id,
            UUID driverId,
            String agentName,
            String referenceNumber,
            BigDecimal amountInr,
            String currency,
            String bankAccountMasked,
            String ifscCode,
            String status,
            Instant initiatedAt,
            Instant settledAt,
            Instant createdAt
    ) {
    }

    // ── I. Support & Disputes ─────────────────────────────────────────────────

    public record SupportMessageDto(
            UUID id,
            UUID ticketId,
            UUID senderId,
            String senderName,
            String messageBody,
            boolean internal,
            Instant createdAt
    ) {
    }

    public record SupportTicketDetailDto(
            AdminDtos.SupportTicketDto ticket,
            String description,
            UUID assignedTo,
            String assignedToName,
            String resolutionNotes,
            Instant resolvedAt,
            List<SupportMessageDto> messages
    ) {
    }

    public record UpdateSupportTicketRequest(
            @Pattern(regexp = "OPEN|IN_PROGRESS|WAITING_USER|WAITING_FOR_USER|RESOLVED|CLOSED", message = "Invalid ticket status.")
            String status,
            @Pattern(regexp = "LOW|MEDIUM|HIGH|URGENT", message = "Invalid priority.")
            String priority,
            UUID assignedTo,
            @Size(max = 1000) String resolutionNotes
    ) {
    }

    public record AddSupportMessageRequest(
            @NotBlank @Size(min = 2, max = 2000) String messageBody,
            boolean internal
    ) {
    }

    public record DisputeEvidenceDto(
            UUID id,
            String storageBucket,
            String storagePath,
            String mimeType,
            long fileSizeBytes,
            String description,
            Instant createdAt
    ) {
    }

    public record DisputeHistoryDto(
            UUID id,
            String fromStatus,
            String toStatus,
            UUID changedBy,
            String internalNote,
            Instant createdAt
    ) {
    }

    public record DisputeDetailDto(
            AdminDtos.DisputeDto dispute,
            UUID paymentId,
            UUID assignedTo,
            String assignedToName,
            String resolutionNotes,
            Instant resolvedAt,
            List<DisputeEvidenceDto> evidence,
            List<DisputeHistoryDto> history
    ) {
    }

    public record UpdateDisputeRequest(
            @Pattern(regexp = "OPEN|UNDER_REVIEW|RESOLVED_REFUND|RESOLVED_NO_ACTION|REJECTED", message = "Invalid dispute status.")
            String status,
            UUID assignedTo,
            @Size(max = 1000) String resolutionNotes,
            @Size(max = 1000) String internalNote
    ) {
    }

    // ── J. Notifications & Announcements ──────────────────────────────────────

    public record AnnouncementDto(
            UUID id,
            String title,
            String message,
            String targetRole,
            UUID serviceZoneId,
            String severity,
            Instant publishedAt,
            Instant expiresAt,
            boolean active,
            Instant createdAt
    ) {
    }

    public record CreateAnnouncementRequest(
            @NotBlank @Size(min = 3, max = 180) String title,
            @NotBlank @Size(min = 5, max = 2000) String message,
            @Pattern(regexp = "ALL|CUSTOMER|DRIVER|SUPER_ADMIN", message = "Invalid targetRole.")
            String targetRole,
            UUID serviceZoneId,
            @Pattern(regexp = "INFO|WARNING|CRITICAL", message = "Invalid severity.")
            String severity,
            Instant expiresAt
    ) {
    }

    public record BroadcastNotificationRequest(
            @NotBlank @Size(min = 3, max = 160) String title,
            @NotBlank @Size(min = 5, max = 1000) String body,
            @Pattern(regexp = "ALL|CUSTOMER|DRIVER|SUPER_ADMIN", message = "Invalid targetRole.")
            String targetRole,
            @Pattern(regexp = "BOOKING|PAYMENT|SYSTEM|PROMOTION|SECURITY", message = "Invalid category.")
            String category
    ) {
    }

    public record BroadcastResultDto(
            int recipientCount,
            String targetRole,
            String category
    ) {
    }

    // ── K. Reports & Analytics ────────────────────────────────────────────────

    public record ReportAgentRowDto(
            UUID driverId,
            String agentName,
            long completedBookings,
            long cancelledBookings,
            BigDecimal ratingAvg,
            BigDecimal earningsInr
    ) {
    }

    public record ReportsSummaryDto(
            String granularity,
            String fromDate,
            String toDate,
            long totalBookings,
            long completedBookings,
            long cancelledBookings,
            double cancellationRatePct,
            BigDecimal totalRevenueInr,
            BigDecimal totalRefundsInr,
            BigDecimal platformCommissionInr,
            BigDecimal totalPayoutsInr,
            long totalPayments,
            long capturedPayments,
            double paymentSuccessRatePct,
            long newCustomers,
            List<TimeSeriesPointDto> series,
            List<ReportAgentRowDto> topAgents
    ) {
    }

    // ── M. System Settings & Integration Health ───────────────────────────────

    public record UpdateSettingRequest(
            @NotBlank(message = "valueJson is required.")
            @Size(max = 4000)
            String valueJson,
            @Size(max = 500)
            String description,
            boolean isPublic,
            @NotBlank @Size(min = 5, max = 500)
            String reason
    ) {
    }

    public record IntegrationHealthItemDto(
            String key,
            String name,
            boolean configured,
            String status,
            String note
    ) {
    }

    public record SystemHealthDto(
            String environment,
            boolean databaseConnected,
            Instant checkedAt,
            List<IntegrationHealthItemDto> integrations
    ) {
    }
}
