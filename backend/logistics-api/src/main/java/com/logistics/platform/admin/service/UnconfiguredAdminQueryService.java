package com.logistics.platform.admin.service;

import com.logistics.platform.admin.dto.AdminDashboardDto;
import com.logistics.platform.admin.dto.AdminDtos.AdminMarkAllReadDto;
import com.logistics.platform.admin.dto.AdminDtos.AdminNotificationDto;
import com.logistics.platform.admin.dto.AdminDtos.AdminUnreadCountDto;
import com.logistics.platform.admin.dto.AdminDtos.AuditLogDto;
import com.logistics.platform.admin.dto.AdminDtos.BookingDetailDto;
import com.logistics.platform.admin.dto.AdminDtos.BookingSummaryDto;
import com.logistics.platform.admin.dto.AdminDtos.CustomerDetailDto;
import com.logistics.platform.admin.dto.AdminDtos.CustomerSummaryDto;
import com.logistics.platform.admin.dto.AdminDtos.DisputeDto;
import com.logistics.platform.admin.dto.AdminDtos.DriverDetailDto;
import com.logistics.platform.admin.dto.AdminDtos.DriverDocumentDto;
import com.logistics.platform.admin.dto.AdminDtos.DriverSummaryDto;
import com.logistics.platform.admin.dto.AdminDtos.KycDecisionResponse;
import com.logistics.platform.admin.dto.AdminDtos.ServiceZoneDto;
import com.logistics.platform.admin.dto.AdminDtos.SupportTicketDto;
import com.logistics.platform.admin.dto.AdminDtos.SystemSettingDto;
import com.logistics.platform.admin.dto.AdminDtos.VehicleCategoryDto;
import com.logistics.platform.admin.dto.AdminDtos.VehicleSummaryDto;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.response.PageResponse;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

/**
 * Fallback used only when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 * Wired by {@link com.logistics.platform.admin.config.AdminQueryServiceConfig} at instantiation time,
 * after all auto-configurations have registered their beans.
 * Always fails honestly with HTTP 503 instead of returning fabricated KPI or record data.
 */
public class UnconfiguredAdminQueryService implements AdminQueryService {

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override public AdminDashboardDto getDashboard() { throw notConfigured(); }
    @Override public PageResponse<CustomerSummaryDto> listCustomers(String s, String st, int p, int sz) { throw notConfigured(); }
    @Override public CustomerDetailDto getCustomer(UUID id) { throw notConfigured(); }
    @Override public void updateCustomerStatus(UUID id, String st, String r, UUID a) { throw notConfigured(); }
    @Override public PageResponse<DriverSummaryDto> listDrivers(String s, String k, String av, int p, int sz) { throw notConfigured(); }
    @Override public DriverDetailDto getDriver(UUID id) { throw notConfigured(); }
    @Override public PageResponse<VehicleSummaryDto> listVehicles(String s, String c, int p, int sz) { throw notConfigured(); }
    @Override public PageResponse<BookingSummaryDto> listBookings(String s, String st, int p, int sz) { throw notConfigured(); }
    @Override public BookingDetailDto getBooking(UUID id) { throw notConfigured(); }
    @Override public PageResponse<DriverDocumentDto> listKycQueue(String st, int p, int sz) { throw notConfigured(); }
    @Override public PageResponse<DriverDocumentDto> listKycQueue(String st, String q, String dt, boolean iv, int p, int sz) { throw notConfigured(); }
    @Override public KycDecisionResponse approveKyc(UUID id, String n, UUID a) { throw notConfigured(); }
    @Override public KycDecisionResponse rejectKyc(UUID id, String r, UUID a) { throw notConfigured(); }
    @Override public List<ServiceZoneDto> listServiceZones() { throw notConfigured(); }
    @Override public List<VehicleCategoryDto> listVehicleCategories() { throw notConfigured(); }
    @Override public PageResponse<SupportTicketDto> listSupportTickets(String st, int p, int sz) { throw notConfigured(); }
    @Override public PageResponse<DisputeDto> listDisputes(String st, int p, int sz) { throw notConfigured(); }
    @Override public PageResponse<AdminNotificationDto> listNotifications(UUID a, boolean u, int p, int sz) { throw notConfigured(); }
    @Override public PageResponse<AdminNotificationDto> listNotifications(UUID a, boolean u, String c, String q, int p, int sz) { throw notConfigured(); }
    @Override public AdminUnreadCountDto countUnreadNotifications(UUID a) { throw notConfigured(); }
    @Override public void markNotificationRead(UUID id, UUID a) { throw notConfigured(); }
    @Override public AdminMarkAllReadDto markAllNotificationsRead(UUID a) { throw notConfigured(); }
    @Override public PageResponse<AuditLogDto> listAuditLogs(int p, int sz) { throw notConfigured(); }
    @Override public List<SystemSettingDto> listSettings() { throw notConfigured(); }
}
