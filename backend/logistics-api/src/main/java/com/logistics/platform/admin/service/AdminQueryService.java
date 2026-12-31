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
import com.logistics.platform.common.response.PageResponse;

import java.util.List;
import java.util.UUID;

public interface AdminQueryService {

    AdminDashboardDto getDashboard();

    PageResponse<CustomerSummaryDto> listCustomers(String search, String status, int page, int size);

    CustomerDetailDto getCustomer(UUID customerId);

    void updateCustomerStatus(UUID customerId, String status, String reason, UUID adminUserId);

    PageResponse<DriverSummaryDto> listDrivers(String search, String kycStatus, String availability, int page, int size);

    DriverDetailDto getDriver(UUID driverId);

    PageResponse<VehicleSummaryDto> listVehicles(String search, String categoryCode, int page, int size);

    PageResponse<BookingSummaryDto> listBookings(String search, String status, int page, int size);

    BookingDetailDto getBooking(UUID bookingId);

    PageResponse<DriverDocumentDto> listKycQueue(String status, int page, int size);

    default PageResponse<DriverDocumentDto> listKycQueue(
            String status, String search, String documentType, boolean includeVehicleDocs, int page, int size
    ) {
        return listKycQueue(status, page, size);
    }

    KycDecisionResponse approveKyc(UUID documentId, String notes, UUID adminUserId);

    KycDecisionResponse rejectKyc(UUID documentId, String reason, UUID adminUserId);

    List<ServiceZoneDto> listServiceZones();

    List<VehicleCategoryDto> listVehicleCategories();

    PageResponse<SupportTicketDto> listSupportTickets(String status, int page, int size);

    PageResponse<DisputeDto> listDisputes(String status, int page, int size);

    PageResponse<AdminNotificationDto> listNotifications(UUID adminUserId, boolean unreadOnly, int page, int size);

    default PageResponse<AdminNotificationDto> listNotifications(
            UUID adminUserId, boolean unreadOnly, String category, String search, int page, int size
    ) {
        return listNotifications(adminUserId, unreadOnly, page, size);
    }

    default AdminUnreadCountDto countUnreadNotifications(UUID adminUserId) {
        return new AdminUnreadCountDto(0L);
    }

    void markNotificationRead(UUID notificationId, UUID adminUserId);

    default AdminMarkAllReadDto markAllNotificationsRead(UUID adminUserId) {
        return new AdminMarkAllReadDto(0);
    }

    PageResponse<AuditLogDto> listAuditLogs(int page, int size);

    List<SystemSettingDto> listSettings();
}
