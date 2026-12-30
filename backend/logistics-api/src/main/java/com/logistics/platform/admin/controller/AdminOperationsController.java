package com.logistics.platform.admin.controller;

import com.logistics.platform.admin.dto.AdminDtos.AuditLogDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AddSupportMessageRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.AdminAgentDetailDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AdminAgentSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AdminUserDetailDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AdminUserSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AgentEarningSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AgentPayoutDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AnnouncementDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.AssignAgentRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.BroadcastNotificationRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.BroadcastResultDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.CreateAnnouncementRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.DashboardOverviewDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.DeliveryVerificationDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.DisputeDetailDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.InitiateRefundRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.LiveTrackingItemDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PaymentDetailDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PaymentSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PayoutSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PricingRuleDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.RefundDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.ReportsSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.SupportTicketDetailDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.SystemHealthDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.ToggleActiveRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpdateAgentAvailabilityRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpdateDisputeRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpdateSettingRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpdateSupportTicketRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpdateUserRoleRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpsertPricingRuleRequest;
import com.logistics.platform.admin.dto.AdminDtos.UpdateAccountStatusRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.AdminCancelBookingRequest;
import com.logistics.platform.admin.service.AdminOperationsService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.common.response.PageResponse;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Extended Super Admin Control Centre REST API covering all modules A–M.
 * Every route strictly requires ROLE_SUPER_ADMIN and records immutable audit logs on mutations.
 * No duplicate routes with {@link AdminController} or {@link AdminVerificationController}.
 */
@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/admin")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Super Admin Control Centre", description = "Extended SUPER_ADMIN operations, analytics, finance, pricing, support, and health APIs")
@SecurityRequirement(name = "bearer-jwt")
public class AdminOperationsController {

    private final AdminOperationsService opsService;
    private final CurrentUserService currentUserService;

    public AdminOperationsController(AdminOperationsService opsService, CurrentUserService currentUserService) {
        this.opsService = opsService;
        this.currentUserService = currentUserService;
    }

    // ── A. Dashboard Overview ─────────────────────────────────────────────────

    @GetMapping("/dashboard/overview")
    @Operation(summary = "Extended dashboard KPIs, charts, and activity feeds")
    public ResponseEntity<ApiResponse<DashboardOverviewDto>> getDashboardOverview(
            @RequestParam(defaultValue = "14") int days
    ) {
        return ok(opsService.getDashboardOverview(days), "Dashboard overview retrieved");
    }

    // ── B. User Management ────────────────────────────────────────────────────

    @GetMapping("/users")
    @Operation(summary = "List all users across roles with search, filter, sorting, and pagination")
    public ResponseEntity<ApiResponse<PageResponse<AdminUserSummaryDto>>> listUsers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "created_desc") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(opsService.listUsers(search, role, status, sort, page, size), "Users retrieved");
    }

    @GetMapping("/users/{userId}")
    @Operation(summary = "Get detailed user profile, roles, booking/payment history, and agent metrics")
    public ResponseEntity<ApiResponse<AdminUserDetailDto>> getUserDetail(@PathVariable UUID userId) {
        return ok(opsService.getUserDetail(userId), "User details retrieved");
    }

    @PatchMapping("/users/{userId}/status")
    @Operation(summary = "Activate, suspend, or deactivate a user account with mandatory audit reason")
    public ResponseEntity<ApiResponse<Void>> updateUserStatus(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateAccountStatusRequest request
    ) {
        opsService.updateUserStatus(userId, request.status(), request.reason(), currentUserService.requireUserId());
        return ok(null, "User status updated");
    }

    @PutMapping("/users/{userId}/role")
    @Operation(summary = "Update user role with strict self-modification guard and audit trail")
    public ResponseEntity<ApiResponse<Void>> updateUserRole(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserRoleRequest request
    ) {
        opsService.updateUserRole(userId, request.role(), request.reason(), currentUserService.requireUserId());
        return ok(null, "User role updated");
    }

    // ── C. Agent Management ───────────────────────────────────────────────────

    @GetMapping("/agents")
    @Operation(summary = "List delivery agents with KYC, availability, performance, and earnings")
    public ResponseEntity<ApiResponse<PageResponse<AdminAgentSummaryDto>>> listAgents(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String kycStatus,
            @RequestParam(required = false) String availability,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(opsService.listAgents(search, kycStatus, availability, page, size), "Agents retrieved");
    }

    @GetMapping("/agents/{driverId}")
    @Operation(summary = "Get agent profile, masked bank details, KYC documents, vehicles, trips, and reviews")
    public ResponseEntity<ApiResponse<AdminAgentDetailDto>> getAgentDetail(@PathVariable UUID driverId) {
        return ok(opsService.getAgentDetail(driverId), "Agent details retrieved");
    }

    @PatchMapping("/agents/{driverId}/availability")
    @Operation(summary = "Set agent availability ONLINE/OFFLINE with audit reason")
    public ResponseEntity<ApiResponse<Void>> updateAgentAvailability(
            @PathVariable UUID driverId,
            @Valid @RequestBody UpdateAgentAvailabilityRequest request
    ) {
        opsService.updateAgentAvailability(driverId, request.availabilityStatus(), request.reason(), currentUserService.requireUserId());
        return ok(null, "Agent availability updated");
    }

    // ── D. Live Tracking ──────────────────────────────────────────────────────

    @GetMapping("/live-tracking")
    @Operation(summary = "Get active delivery locations, pickup/drop routes, and stale-location warnings")
    public ResponseEntity<ApiResponse<List<LiveTrackingItemDto>>> getLiveTracking(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status
    ) {
        return ok(opsService.getLiveTracking(search, status), "Live tracking snapshot retrieved");
    }

    // ── E. Booking Operations ─────────────────────────────────────────────────

    @PostMapping("/bookings/{bookingId}/assign-agent")
    @Operation(summary = "Assign or reassign a verified agent to a booking with validated transition")
    public ResponseEntity<ApiResponse<Void>> assignAgentToBooking(
            @PathVariable UUID bookingId,
            @Valid @RequestBody AssignAgentRequest request
    ) {
        opsService.assignAgentToBooking(bookingId, request, currentUserService.requireUserId());
        return ok(null, "Agent assigned to booking");
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    @Operation(summary = "Cancel a booking as SUPER_ADMIN with mandatory reason and transition validation")
    public ResponseEntity<ApiResponse<Void>> cancelBooking(
            @PathVariable UUID bookingId,
            @Valid @RequestBody AdminCancelBookingRequest request
    ) {
        opsService.cancelBookingAsAdmin(bookingId, request.reason(), currentUserService.requireUserId());
        return ok(null, "Booking cancelled by admin");
    }

    @GetMapping("/bookings/{bookingId}/verification")
    @Operation(summary = "Get delivery completion OTP and proof-of-delivery verification metadata")
    public ResponseEntity<ApiResponse<DeliveryVerificationDto>> getDeliveryVerification(@PathVariable UUID bookingId) {
        return ok(opsService.getDeliveryVerification(bookingId), "Delivery verification retrieved");
    }

    // ── F. Payments & Refunds ─────────────────────────────────────────────────

    @GetMapping("/payments")
    @Operation(summary = "List payment transactions with search, status, method, and pagination")
    public ResponseEntity<ApiResponse<PageResponse<PaymentSummaryDto>>> listPayments(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String method,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(opsService.listPayments(search, status, method, page, size), "Payments retrieved");
    }

    @GetMapping("/payments/{paymentId}")
    @Operation(summary = "Get payment details, Razorpay verification status, and refund history")
    public ResponseEntity<ApiResponse<PaymentDetailDto>> getPaymentDetail(@PathVariable UUID paymentId) {
        return ok(opsService.getPaymentDetail(paymentId), "Payment details retrieved");
    }

    @PostMapping("/payments/{paymentId}/refund")
    @Operation(summary = "Record an authorized refund initiation for a verified captured payment")
    public ResponseEntity<ApiResponse<RefundDto>> initiateRefund(
            @PathVariable UUID paymentId,
            @Valid @RequestBody InitiateRefundRequest request
    ) {
        return ok(opsService.initiateRefund(paymentId, request, currentUserService.requireUserId()), "Refund initiated");
    }

    @GetMapping("/refunds")
    @Operation(summary = "List refund requests and processed refunds")
    public ResponseEntity<ApiResponse<PageResponse<RefundDto>>> listRefunds(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(opsService.listRefunds(status, page, size), "Refunds retrieved");
    }

    @GetMapping("/payments/export")
    @Operation(summary = "Export filtered payment transactions as CSV")
    public ResponseEntity<String> exportPaymentsCsv(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String method
    ) {
        String csv = opsService.exportPaymentsCsv(status, method);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=parcel-mithra-payments.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }

    // ── G. Pricing & Fare Management ──────────────────────────────────────────

    @GetMapping("/pricing-rules")
    @Operation(summary = "List dynamic pricing rules for approved two-wheeler categories")
    public ResponseEntity<ApiResponse<List<PricingRuleDto>>> listPricingRules(
            @RequestParam(required = false) String categoryCode,
            @RequestParam(required = false) Boolean activeOnly
    ) {
        return ok(opsService.listPricingRules(categoryCode, activeOnly), "Pricing rules retrieved");
    }

    @PostMapping("/pricing-rules")
    @Operation(summary = "Create a two-wheeler pricing rule with audit trail")
    public ResponseEntity<ApiResponse<PricingRuleDto>> createPricingRule(
            @Valid @RequestBody UpsertPricingRuleRequest request
    ) {
        return ok(opsService.createPricingRule(request, currentUserService.requireUserId()), "Pricing rule created");
    }

    @PutMapping("/pricing-rules/{id}")
    @Operation(summary = "Update a two-wheeler pricing rule with audit trail")
    public ResponseEntity<ApiResponse<PricingRuleDto>> updatePricingRule(
            @PathVariable UUID id,
            @Valid @RequestBody UpsertPricingRuleRequest request
    ) {
        return ok(opsService.updatePricingRule(id, request, currentUserService.requireUserId()), "Pricing rule updated");
    }

    @PatchMapping("/pricing-rules/{id}/status")
    @Operation(summary = "Activate or deactivate a pricing rule with audit trail")
    public ResponseEntity<ApiResponse<PricingRuleDto>> setPricingRuleStatus(
            @PathVariable UUID id,
            @Valid @RequestBody ToggleActiveRequest request
    ) {
        return ok(opsService.setPricingRuleActive(id, request.active(), request.reason(), currentUserService.requireUserId()),
                "Pricing rule status updated");
    }

    // ── H. Agent Earnings & Payouts ───────────────────────────────────────────

    @GetMapping("/payouts/summary")
    @Operation(summary = "Aggregate agent earnings, pending payouts, commission, and provider status")
    public ResponseEntity<ApiResponse<PayoutSummaryDto>> getPayoutSummary() {
        return ok(opsService.getPayoutSummary(), "Payout summary retrieved");
    }

    @GetMapping("/payouts/agents")
    @Operation(summary = "Agent-wise earnings breakdown with masked bank verification status")
    public ResponseEntity<ApiResponse<PageResponse<AgentEarningSummaryDto>>> listAgentEarnings(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(opsService.listAgentEarnings(search, page, size), "Agent earnings retrieved");
    }

    @GetMapping("/payouts")
    @Operation(summary = "List payout settlement history (real bank transfers are never simulated)")
    public ResponseEntity<ApiResponse<PageResponse<AgentPayoutDto>>> listPayouts(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(opsService.listPayouts(status, page, size), "Payout history retrieved");
    }

    // ── I. Support & Disputes ─────────────────────────────────────────────────

    @GetMapping("/support/{ticketId}")
    @Operation(summary = "Get support ticket details and message thread")
    public ResponseEntity<ApiResponse<SupportTicketDetailDto>> getSupportTicketDetail(@PathVariable UUID ticketId) {
        return ok(opsService.getSupportTicketDetail(ticketId), "Support ticket retrieved");
    }

    @PatchMapping("/support/{ticketId}")
    @Operation(summary = "Assign admin, update status/priority, or resolve a support ticket")
    public ResponseEntity<ApiResponse<Void>> updateSupportTicket(
            @PathVariable UUID ticketId,
            @Valid @RequestBody UpdateSupportTicketRequest request
    ) {
        opsService.updateSupportTicket(ticketId, request, currentUserService.requireUserId());
        return ok(null, "Support ticket updated");
    }

    @PostMapping("/support/{ticketId}/messages")
    @Operation(summary = "Post a reply or internal note on a support ticket")
    public ResponseEntity<ApiResponse<Void>> addSupportMessage(
            @PathVariable UUID ticketId,
            @Valid @RequestBody AddSupportMessageRequest request
    ) {
        opsService.addSupportMessage(ticketId, request, currentUserService.requireUserId());
        return ok(null, "Support message added");
    }

    @GetMapping("/disputes/{disputeId}")
    @Operation(summary = "Get dispute details, evidence references, and status history")
    public ResponseEntity<ApiResponse<DisputeDetailDto>> getDisputeDetail(@PathVariable UUID disputeId) {
        return ok(opsService.getDisputeDetail(disputeId), "Dispute details retrieved");
    }

    @PatchMapping("/disputes/{disputeId}")
    @Operation(summary = "Update dispute review status, assignment, internal notes, and resolution")
    public ResponseEntity<ApiResponse<Void>> updateDispute(
            @PathVariable UUID disputeId,
            @Valid @RequestBody UpdateDisputeRequest request
    ) {
        opsService.updateDispute(disputeId, request, currentUserService.requireUserId());
        return ok(null, "Dispute updated");
    }

    // ── J. Notifications & Announcements ──────────────────────────────────────

    @GetMapping("/announcements")
    @Operation(summary = "List platform announcements")
    public ResponseEntity<ApiResponse<PageResponse<AnnouncementDto>>> listAnnouncements(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(opsService.listAnnouncements(page, size), "Announcements retrieved");
    }

    @PostMapping("/announcements")
    @Operation(summary = "Publish a targeted platform announcement")
    public ResponseEntity<ApiResponse<AnnouncementDto>> createAnnouncement(
            @Valid @RequestBody CreateAnnouncementRequest request
    ) {
        return ok(opsService.createAnnouncement(request, currentUserService.requireUserId()), "Announcement created");
    }

    @PatchMapping("/announcements/{id}/toggle")
    @Operation(summary = "Activate or deactivate an announcement")
    public ResponseEntity<ApiResponse<Void>> toggleAnnouncement(
            @PathVariable UUID id,
            @RequestParam boolean active
    ) {
        opsService.toggleAnnouncement(id, active, currentUserService.requireUserId());
        return ok(null, "Announcement updated");
    }

    @PostMapping("/notifications/broadcast")
    @Operation(summary = "Broadcast an in-app notification to a target role group")
    public ResponseEntity<ApiResponse<BroadcastResultDto>> broadcastNotification(
            @Valid @RequestBody BroadcastNotificationRequest request
    ) {
        return ok(opsService.broadcastNotification(request, currentUserService.requireUserId()), "Notification broadcast queued");
    }

    // ── K. Reports & Analytics ────────────────────────────────────────────────

    @GetMapping("/reports")
    @Operation(summary = "Get analytics summary for bookings, revenue, cancellations, payments, and agents")
    public ResponseEntity<ApiResponse<ReportsSummaryDto>> getReportsSummary(
            @RequestParam(defaultValue = "DAILY") String granularity,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to
    ) {
        return ok(opsService.getReportsSummary(granularity, from, to), "Reports summary retrieved");
    }

    @GetMapping("/reports/export")
    @Operation(summary = "Export analytics report data as CSV")
    public ResponseEntity<String> exportReportCsv(
            @RequestParam(defaultValue = "BOOKINGS") String reportType,
            @RequestParam(defaultValue = "DAILY") String granularity,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to
    ) {
        String csv = opsService.exportReportCsv(reportType, granularity, from, to, currentUserService.requireUserId());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=parcel-mithra-report-" + reportType.toLowerCase() + ".csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }

    // ── L. Enhanced Immutable Audit Logs ──────────────────────────────────────

    @GetMapping("/audit-logs/search")
    @Operation(summary = "Search and filter immutable admin audit logs (read-only)")
    public ResponseEntity<ApiResponse<PageResponse<AuditLogDto>>> searchAuditLogs(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String resourceType,
            @RequestParam(required = false) UUID adminUserId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(opsService.searchAuditLogs(search, action, resourceType, adminUserId, page, size), "Audit logs retrieved");
    }

    // ── M. System Settings & Integration Health ───────────────────────────────

    @PutMapping("/settings/{key}")
    @Operation(summary = "Update a non-secret operational system setting with audit trail")
    public ResponseEntity<ApiResponse<Void>> updateSetting(
            @PathVariable String key,
            @Valid @RequestBody UpdateSettingRequest request
    ) {
        opsService.updateSetting(key, request, currentUserService.requireUserId());
        return ok(null, "System setting updated");
    }

    @GetMapping("/system/health")
    @Operation(summary = "Check safe integration configuration flags (never exposes secrets)")
    public ResponseEntity<ApiResponse<SystemHealthDto>> getSystemHealth() {
        return ok(opsService.getSystemHealth(), "System health retrieved");
    }

    private <T> ResponseEntity<ApiResponse<T>> ok(T data, String message) {
        return ResponseEntity.ok(ApiResponse.ok(data, message, MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)));
    }
}
