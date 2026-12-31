package com.logistics.platform.admin.service;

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
import com.logistics.platform.admin.dto.AdminOpsDtos.UpdateDisputeRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpdateSettingRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpdateSupportTicketRequest;
import com.logistics.platform.admin.dto.AdminOpsDtos.UpsertPricingRuleRequest;
import com.logistics.platform.common.response.PageResponse;

import java.util.List;
import java.util.UUID;

/**
 * Extended Super Admin operations service covering all Control Centre modules (A–M).
 * Kept separate from {@link AdminQueryService} to preserve backward compatibility
 * with existing controllers and tests.
 */
public interface AdminOperationsService {

    // A. Dashboard Overview
    DashboardOverviewDto getDashboardOverview(int days);

    // B. User Management
    PageResponse<AdminUserSummaryDto> listUsers(String search, String role, String status, String sort, int page, int size);
    AdminUserDetailDto getUserDetail(UUID userId);
    void updateUserStatus(UUID targetUserId, String status, String reason, UUID adminUserId);
    void updateUserRole(UUID targetUserId, String role, String reason, UUID adminUserId);

    // C. Agent Management
    PageResponse<AdminAgentSummaryDto> listAgents(String search, String kycStatus, String availability, int page, int size);
    AdminAgentDetailDto getAgentDetail(UUID driverId);
    void updateAgentAvailability(UUID driverId, String availabilityStatus, String reason, UUID adminUserId);

    // D. Live Tracking
    List<LiveTrackingItemDto> getLiveTracking(String search, String status);

    // E. Booking Operations
    void assignAgentToBooking(UUID bookingId, AssignAgentRequest request, UUID adminUserId);
    void cancelBookingAsAdmin(UUID bookingId, String reason, UUID adminUserId);
    DeliveryVerificationDto getDeliveryVerification(UUID bookingId);

    // F. Payments & Refunds
    PageResponse<PaymentSummaryDto> listPayments(String search, String status, String method, int page, int size);
    PaymentDetailDto getPaymentDetail(UUID paymentId);
    RefundDto initiateRefund(UUID paymentId, InitiateRefundRequest request, UUID adminUserId);
    PageResponse<RefundDto> listRefunds(String status, int page, int size);
    String exportPaymentsCsv(String status, String method);

    // G. Pricing & Fare Management
    List<PricingRuleDto> listPricingRules(String categoryCode, Boolean activeOnly);
    PricingRuleDto createPricingRule(UpsertPricingRuleRequest request, UUID adminUserId);
    PricingRuleDto updatePricingRule(UUID id, UpsertPricingRuleRequest request, UUID adminUserId);
    PricingRuleDto setPricingRuleActive(UUID id, boolean active, String reason, UUID adminUserId);

    // H. Agent Earnings & Payouts
    PayoutSummaryDto getPayoutSummary();
    PageResponse<AgentEarningSummaryDto> listAgentEarnings(String search, int page, int size);
    PageResponse<AgentPayoutDto> listPayouts(String status, int page, int size);

    // I. Support & Disputes
    SupportTicketDetailDto getSupportTicketDetail(UUID ticketId);
    void updateSupportTicket(UUID ticketId, UpdateSupportTicketRequest request, UUID adminUserId);
    void addSupportMessage(UUID ticketId, AddSupportMessageRequest request, UUID adminUserId);
    DisputeDetailDto getDisputeDetail(UUID disputeId);
    void updateDispute(UUID disputeId, UpdateDisputeRequest request, UUID adminUserId);

    // J. Notifications & Announcements
    PageResponse<AnnouncementDto> listAnnouncements(int page, int size);
    AnnouncementDto createAnnouncement(CreateAnnouncementRequest request, UUID adminUserId);
    void toggleAnnouncement(UUID id, boolean active, UUID adminUserId);
    BroadcastResultDto broadcastNotification(BroadcastNotificationRequest request, UUID adminUserId);

    // K. Reports & Analytics
    ReportsSummaryDto getReportsSummary(String granularity, String fromDate, String toDate);
    String exportReportCsv(String reportType, String granularity, String fromDate, String toDate, UUID adminUserId);

    // L. Enhanced Immutable Audit Logs
    PageResponse<AuditLogDto> searchAuditLogs(String search, String action, String resourceType, UUID adminUserId, int page, int size);

    // M. System Settings & Integration Health
    void updateSetting(String key, UpdateSettingRequest request, UUID adminUserId);
    SystemHealthDto getSystemHealth();
}
