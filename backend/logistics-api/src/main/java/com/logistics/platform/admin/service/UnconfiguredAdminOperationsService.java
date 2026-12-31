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
import com.logistics.platform.admin.dto.AdminOpsDtos.IntegrationHealthItemDto;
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
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.response.PageResponse;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} is configured.
 * Always fails honestly with HTTP 503 instead of fabricating data.
 * System health still returns safe boolean configuration status (never secrets).
 */
public class UnconfiguredAdminOperationsService implements AdminOperationsService {

    private final Environment environment;

    public UnconfiguredAdminOperationsService(Environment environment) {
        this.environment = environment;
    }

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override public DashboardOverviewDto getDashboardOverview(int days) { throw notConfigured(); }
    @Override public PageResponse<AdminUserSummaryDto> listUsers(String search, String role, String status, String sort, int page, int size) { throw notConfigured(); }
    @Override public AdminUserDetailDto getUserDetail(UUID userId) { throw notConfigured(); }
    @Override public void updateUserStatus(UUID targetUserId, String status, String reason, UUID adminUserId) { throw notConfigured(); }
    @Override public void updateUserRole(UUID targetUserId, String role, String reason, UUID adminUserId) { throw notConfigured(); }
    @Override public PageResponse<AdminAgentSummaryDto> listAgents(String search, String kycStatus, String availability, int page, int size) { throw notConfigured(); }
    @Override public AdminAgentDetailDto getAgentDetail(UUID driverId) { throw notConfigured(); }
    @Override public void updateAgentAvailability(UUID driverId, String availabilityStatus, String reason, UUID adminUserId) { throw notConfigured(); }
    @Override public List<LiveTrackingItemDto> getLiveTracking(String search, String status) { throw notConfigured(); }
    @Override public void assignAgentToBooking(UUID bookingId, AssignAgentRequest request, UUID adminUserId) { throw notConfigured(); }
    @Override public void cancelBookingAsAdmin(UUID bookingId, String reason, UUID adminUserId) { throw notConfigured(); }
    @Override public DeliveryVerificationDto getDeliveryVerification(UUID bookingId) { throw notConfigured(); }
    @Override public PageResponse<PaymentSummaryDto> listPayments(String search, String status, String method, int page, int size) { throw notConfigured(); }
    @Override public PaymentDetailDto getPaymentDetail(UUID paymentId) { throw notConfigured(); }
    @Override public RefundDto initiateRefund(UUID paymentId, InitiateRefundRequest request, UUID adminUserId) { throw notConfigured(); }
    @Override public PageResponse<RefundDto> listRefunds(String status, int page, int size) { throw notConfigured(); }
    @Override public String exportPaymentsCsv(String status, String method) { throw notConfigured(); }
    @Override public List<PricingRuleDto> listPricingRules(String categoryCode, Boolean activeOnly) { throw notConfigured(); }
    @Override public PricingRuleDto createPricingRule(UpsertPricingRuleRequest request, UUID adminUserId) { throw notConfigured(); }
    @Override public PricingRuleDto updatePricingRule(UUID id, UpsertPricingRuleRequest request, UUID adminUserId) { throw notConfigured(); }
    @Override public PricingRuleDto setPricingRuleActive(UUID id, boolean active, String reason, UUID adminUserId) { throw notConfigured(); }
    @Override public PayoutSummaryDto getPayoutSummary() { throw notConfigured(); }
    @Override public PageResponse<AgentEarningSummaryDto> listAgentEarnings(String search, int page, int size) { throw notConfigured(); }
    @Override public PageResponse<AgentPayoutDto> listPayouts(String status, int page, int size) { throw notConfigured(); }
    @Override public SupportTicketDetailDto getSupportTicketDetail(UUID ticketId) { throw notConfigured(); }
    @Override public void updateSupportTicket(UUID ticketId, UpdateSupportTicketRequest request, UUID adminUserId) { throw notConfigured(); }
    @Override public void addSupportMessage(UUID ticketId, AddSupportMessageRequest request, UUID adminUserId) { throw notConfigured(); }
    @Override public DisputeDetailDto getDisputeDetail(UUID disputeId) { throw notConfigured(); }
    @Override public void updateDispute(UUID disputeId, UpdateDisputeRequest request, UUID adminUserId) { throw notConfigured(); }
    @Override public PageResponse<AnnouncementDto> listAnnouncements(int page, int size) { throw notConfigured(); }
    @Override public AnnouncementDto createAnnouncement(CreateAnnouncementRequest request, UUID adminUserId) { throw notConfigured(); }
    @Override public void toggleAnnouncement(UUID id, boolean active, UUID adminUserId) { throw notConfigured(); }
    @Override public BroadcastResultDto broadcastNotification(BroadcastNotificationRequest request, UUID adminUserId) { throw notConfigured(); }
    @Override public ReportsSummaryDto getReportsSummary(String granularity, String fromDate, String toDate) { throw notConfigured(); }
    @Override public String exportReportCsv(String reportType, String granularity, String fromDate, String toDate, UUID adminUserId) { throw notConfigured(); }
    @Override public PageResponse<AuditLogDto> searchAuditLogs(String search, String action, String resourceType, UUID adminUserId, int page, int size) { throw notConfigured(); }
    @Override public void updateSetting(String key, UpdateSettingRequest request, UUID adminUserId) { throw notConfigured(); }

    @Override
    public SystemHealthDto getSystemHealth() {
        return buildSafeHealth(environment, false);
    }

    static SystemHealthDto buildSafeHealth(Environment env, boolean dbConnected) {
        String activeProfiles = String.join(",", env.getActiveProfiles());
        boolean jwksSet = hasProp(env, "app.supabase.jwt.jwks-uri");
        boolean mapsSet = hasProp(env, "app.integrations.google-maps.server-api-key");
        boolean rzpKeySet = hasProp(env, "app.integrations.razorpay.key-id");
        boolean rzpSecretSet = hasProp(env, "app.integrations.razorpay.key-secret");
        boolean smsSet = hasProp(env, "app.integrations.sms.api-key") || hasProp(env, "app.integrations.fast2sms.api-key");
        boolean recaptchaSet = hasProp(env, "app.integrations.recaptcha.secret-key");

        List<IntegrationHealthItemDto> items = List.of(
                new IntegrationHealthItemDto("database", "Supabase PostgreSQL", dbConnected,
                        dbConnected ? "CONNECTED" : "NOT_CONFIGURED",
                        dbConnected ? "JDBC connection verified." : "Set SUPABASE_DB_* env vars and activate dev-db/prod."),
                new IntegrationHealthItemDto("supabase_auth", "Supabase Auth (JWT/JWKS)", jwksSet,
                        jwksSet ? "CONFIGURED" : "MISSING_ENV",
                        jwksSet ? "JWKS verification endpoint is set." : "Set SUPABASE_JWKS_URI and SUPABASE_JWT_ISSUER_URI."),
                new IntegrationHealthItemDto("google_maps", "Google Maps Platform", mapsSet,
                        mapsSet ? "CONFIGURED" : "NOT_CONFIGURED",
                        mapsSet ? "Server Routes/Maps key present." : "Set GOOGLE_MAPS_SERVER_API_KEY on backend."),
                new IntegrationHealthItemDto("razorpay", "Razorpay Payments", rzpKeySet && rzpSecretSet,
                        (rzpKeySet && rzpSecretSet) ? "CONFIGURED" : "NOT_CONFIGURED",
                        (rzpKeySet && rzpSecretSet) ? "Server payment keys present (verify webhook secret separately)." : "Set RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET, RAZORPAY_WEBHOOK_SECRET."),
                new IntegrationHealthItemDto("sms_otp", "SMS / OTP Provider", smsSet,
                        smsSet ? "CONFIGURED" : "NOT_CONFIGURED",
                        smsSet ? "Provider API key present." : "Set SMS/Fast2SMS provider API key on backend."),
                new IntegrationHealthItemDto("recaptcha", "Google reCAPTCHA v3", recaptchaSet,
                        recaptchaSet ? "CONFIGURED" : "OPTIONAL_NOT_SET",
                        recaptchaSet ? "Server verification secret present." : "Set GOOGLE_RECAPTCHA_SECRET_KEY before prod OTP launch."),
                new IntegrationHealthItemDto("payouts", "Automated Bank Payouts", false,
                        "MANUAL_ONLY",
                        "No automated payout provider configured; real bank transfers are not simulated.")
        );
        return new SystemHealthDto(activeProfiles.isBlank() ? "default" : activeProfiles, dbConnected, Instant.now(), items);
    }

    private static boolean hasProp(Environment env, String key) {
        String value = env.getProperty(key);
        return value != null && !value.isBlank();
    }
}
