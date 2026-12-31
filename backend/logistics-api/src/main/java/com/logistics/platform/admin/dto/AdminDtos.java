package com.logistics.platform.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AdminDtos {

    private AdminDtos() {
    }

    public record CustomerSummaryDto(
            UUID id,
            UUID userId,
            String fullName,
            String email,
            String phone,
            String customerType,
            String companyName,
            String gstNumber,
            String defaultCity,
            String accountStatus,
            long bookingsCount,
            Instant createdAt
    ) {
    }

    public record CustomerDetailDto(
            CustomerSummaryDto profile,
            String billingAddress,
            List<BookingSummaryDto> recentBookings
    ) {
    }

    public record UpdateAccountStatusRequest(
            @NotBlank
            @Pattern(regexp = "ACTIVE|SUSPENDED|DEACTIVATED", message = "Status must be ACTIVE, SUSPENDED, or DEACTIVATED.")
            String status,
            @NotBlank
            @Size(min = 5, max = 500, message = "Reason must be between 5 and 500 characters.")
            String reason
    ) {
    }

    public record DriverSummaryDto(
            UUID id,
            UUID userId,
            String fullName,
            String email,
            String phone,
            String licenseNumber,
            String kycStatus,
            String availabilityStatus,
            String operatingCity,
            BigDecimal ratingAvg,
            int completedTripsCount,
            boolean active,
            Instant createdAt
    ) {
    }

    public record DriverDocumentDto(
            UUID id,
            UUID driverId,
            String driverName,
            String documentType,
            String storageBucket,
            String storagePath,
            String mimeType,
            long fileSizeBytes,
            String verificationStatus,
            String rejectionReason,
            Instant reviewedAt,
            Instant createdAt,
            String fileName,
            String sourceType,
            UUID vehicleId,
            String vehicleRegistrationNumber
    ) {
        /** Backward-compatible 12-argument constructor for driver KYC documents. */
        public DriverDocumentDto(
                UUID id,
                UUID driverId,
                String driverName,
                String documentType,
                String storageBucket,
                String storagePath,
                String mimeType,
                long fileSizeBytes,
                String verificationStatus,
                String rejectionReason,
                Instant reviewedAt,
                Instant createdAt
        ) {
            this(
                    id, driverId, driverName, documentType, storageBucket, storagePath,
                    mimeType, fileSizeBytes, verificationStatus, rejectionReason, reviewedAt, createdAt,
                    extractFileName(storagePath), "DRIVER", null, null
            );
        }

        private static String extractFileName(String path) {
            if (path == null || path.isBlank()) return null;
            int idx = path.lastIndexOf('/');
            return idx >= 0 && idx < path.length() - 1 ? path.substring(idx + 1) : path;
        }
    }

    public record DriverDetailDto(
            DriverSummaryDto profile,
            List<DriverDocumentDto> documents,
            List<BookingSummaryDto> recentTrips
    ) {
    }

    public record VehicleSummaryDto(
            UUID id,
            UUID driverId,
            String driverName,
            UUID categoryId,
            String categoryName,
            String registrationNumber,
            String make,
            String model,
            BigDecimal payloadCapacityKg,
            String complianceStatus,
            Instant complianceReviewedAt,
            UUID complianceReviewedBy,
            String complianceRejectionReason,
            boolean available,
            boolean active,
            Instant createdAt
    ) {
    }

    public record BookingSummaryDto(
            UUID id,
            String bookingNumber,
            UUID customerId,
            String customerName,
            UUID driverId,
            String driverName,
            String vehicleCategory,
            String status,
            BigDecimal quotedAmountInr,
            BigDecimal finalAmountInr,
            String paymentStatus,
            Instant createdAt
    ) {
    }

    public record BookingStopDto(
            UUID id,
            String stopType,
            int sequenceOrder,
            String addressLine,
            String contactName,
            String contactPhone,
            double latitude,
            double longitude
    ) {
    }

    public record BookingHistoryDto(
            UUID id,
            String fromStatus,
            String toStatus,
            String reason,
            Instant createdAt
    ) {
    }

    public record BookingDetailDto(
            BookingSummaryDto summary,
            String goodsDescription,
            BigDecimal estimatedDistanceKm,
            BigDecimal baseFareInr,
            BigDecimal distanceFareInr,
            BigDecimal waitingChargeInr,
            BigDecimal taxInr,
            BigDecimal totalFareInr,
            List<BookingStopDto> stops,
            List<BookingHistoryDto> history
    ) {
    }

    public record KycApproveRequest(
            @Size(max = 500, message = "Notes cannot exceed 500 characters.")
            String notes
    ) {
    }

    public record KycRejectRequest(
            @NotBlank(message = "Rejection reason is mandatory.")
            @Size(min = 5, max = 500, message = "Rejection reason must be between 5 and 500 characters.")
            String reason
    ) {
    }

    public record KycDecisionResponse(
            UUID documentId,
            UUID driverId,
            String documentStatus,
            String driverKycStatus,
            String reason,
            UUID reviewedBy,
            Instant reviewedAt
    ) {
    }

    public record ServiceZoneDto(
            UUID id,
            String code,
            String name,
            String city,
            String state,
            double centerLatitude,
            double centerLongitude,
            BigDecimal radiusKm,
            boolean active
    ) {
    }

    public record VehicleCategoryDto(
            UUID id,
            String code,
            String displayName,
            String description,
            BigDecimal maxPayloadKg,
            BigDecimal cargoLengthFt,
            BigDecimal cargoWidthFt,
            BigDecimal cargoHeightFt,
            boolean active
    ) {
    }

    public record SupportTicketDto(
            UUID id,
            String ticketNumber,
            UUID requesterId,
            String requesterName,
            String requesterRole,
            String requesterPhoneMasked,
            UUID bookingId,
            String bookingNumber,
            String category,
            String subject,
            String priority,
            String status,
            Instant createdAt
    ) {
    }

    public record DisputeDto(
            UUID id,
            UUID bookingId,
            String bookingNumber,
            UUID raisedBy,
            String reasonCode,
            String status,
            String description,
            Instant createdAt
    ) {
    }

    public record AdminNotificationDto(
            UUID id,
            String channel,
            String category,
            String title,
            String body,
            boolean read,
            Instant readAt,
            Instant createdAt,
            UUID bookingId,
            String resourceType,
            UUID resourceId,
            String severity,
            String actionUrl,
            String eventKey
    ) {
        public AdminNotificationDto(
                UUID id,
                String channel,
                String category,
                String title,
                String body,
                boolean read,
                Instant readAt,
                Instant createdAt
        ) {
            this(id, channel, category, title, body, read, readAt, createdAt, null, null, null, "INFO", null, null);
        }
    }

    public record AdminUnreadCountDto(long unreadCount) {
    }

    public record AdminMarkAllReadDto(int updatedCount) {
    }

    public record AuditLogDto(
            UUID id,
            UUID adminUserId,
            String action,
            String resourceType,
            UUID resourceId,
            String reason,
            Map<String, Object> metadata,
            Instant createdAt
    ) {
    }

    public record SystemSettingDto(
            String key,
            String valueJson,
            String description,
            boolean isPublic,
            Instant updatedAt
    ) {
    }
}
