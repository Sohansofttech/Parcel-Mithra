package com.logistics.platform.admin.controller;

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
import com.logistics.platform.admin.dto.AdminDtos.KycApproveRequest;
import com.logistics.platform.admin.dto.AdminDtos.KycDecisionResponse;
import com.logistics.platform.admin.dto.AdminDtos.KycRejectRequest;
import com.logistics.platform.admin.dto.AdminDtos.ServiceZoneDto;
import com.logistics.platform.admin.dto.AdminDtos.SupportTicketDto;
import com.logistics.platform.admin.dto.AdminDtos.SystemSettingDto;
import com.logistics.platform.admin.dto.AdminDtos.UpdateAccountStatusRequest;
import com.logistics.platform.admin.dto.AdminDtos.VehicleCategoryDto;
import com.logistics.platform.admin.dto.AdminDtos.VehicleSummaryDto;
import com.logistics.platform.admin.service.AdminQueryService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.constants.TwoWheelerCategory;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.common.response.PageResponse;
import com.logistics.platform.events.AdminRealtimeHub;
import com.logistics.platform.security.CurrentUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(ApiConstants.API_V1_PREFIX + "/admin")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Super Admin", description = "SUPER_ADMIN operations APIs — strictly RBAC-protected and audited")
@SecurityRequirement(name = "bearer-jwt")
public class AdminController {

    private final AdminQueryService adminService;
    private final CurrentUserService currentUserService;
    private final AdminRealtimeHub realtimeHub;

    public AdminController(
            AdminQueryService adminService,
            CurrentUserService currentUserService,
            ObjectProvider<AdminRealtimeHub> realtimeHubProvider
    ) {
        this.adminService = adminService;
        this.currentUserService = currentUserService;
        this.realtimeHub = realtimeHubProvider.getIfAvailable();
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Get real operational KPI summary")
    public ResponseEntity<ApiResponse<AdminDashboardDto>> getDashboard() {
        return ok(adminService.getDashboard(), "Dashboard summary retrieved");
    }

    @GetMapping("/customers")
    @Operation(summary = "List customers with search, status filter, and bounded pagination")
    public ResponseEntity<ApiResponse<PageResponse<CustomerSummaryDto>>> listCustomers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(adminService.listCustomers(search, status, page, size), "Customers retrieved");
    }

    @GetMapping("/customers/{id}")
    @Operation(summary = "Get customer profile details and recent bookings")
    public ResponseEntity<ApiResponse<CustomerDetailDto>> getCustomer(@PathVariable UUID id) {
        return ok(adminService.getCustomer(id), "Customer details retrieved");
    }

    @PatchMapping("/customers/{id}/status")
    @Operation(summary = "Update customer account status with mandatory audit reason")
    public ResponseEntity<ApiResponse<Void>> updateCustomerStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAccountStatusRequest request
    ) {
        adminService.updateCustomerStatus(id, request.status(), request.reason(), currentUserService.requireUserId());
        return ok(null, "Customer account status updated");
    }

    @GetMapping("/drivers")
    @Operation(summary = "List drivers with search, KYC status, availability filter, and pagination")
    public ResponseEntity<ApiResponse<PageResponse<DriverSummaryDto>>> listDrivers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String kycStatus,
            @RequestParam(required = false) String availability,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(adminService.listDrivers(search, kycStatus, availability, page, size), "Drivers retrieved");
    }

    @GetMapping("/drivers/{id}")
    @Operation(summary = "Get driver details, documents, and recent trips")
    public ResponseEntity<ApiResponse<DriverDetailDto>> getDriver(@PathVariable UUID id) {
        return ok(adminService.getDriver(id), "Driver details retrieved");
    }

    @GetMapping("/vehicles")
    @Operation(summary = "List registered two-wheeler delivery vehicles")
    public ResponseEntity<ApiResponse<PageResponse<VehicleSummaryDto>>> listVehicles(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        String validatedCategory = null;
        if (category != null && !category.isBlank()) {
            validatedCategory = TwoWheelerCategory.requireAllowed(category).name();
        }
        return ok(adminService.listVehicles(search, validatedCategory, page, size), "Two-wheeler vehicles retrieved");
    }

    @GetMapping("/bookings")
    @Operation(summary = "List bookings with search, status filter, and pagination")
    public ResponseEntity<ApiResponse<PageResponse<BookingSummaryDto>>> listBookings(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(adminService.listBookings(search, status, page, size), "Bookings retrieved");
    }

    @GetMapping("/bookings/{id}")
    @Operation(summary = "Get full booking details, stops, fare breakdown, and status history")
    public ResponseEntity<ApiResponse<BookingDetailDto>> getBooking(@PathVariable UUID id) {
        return ok(adminService.getBooking(id), "Booking details retrieved");
    }

    @GetMapping("/kyc")
    @Operation(summary = "List all submitted driver KYC and vehicle compliance documents")
    public ResponseEntity<ApiResponse<PageResponse<DriverDocumentDto>>> listKycQueue(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String documentType,
            @RequestParam(defaultValue = "true") boolean includeVehicleDocs,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(adminService.listKycQueue(status, search, documentType, includeVehicleDocs, page, size), "KYC queue retrieved");
    }

    @PostMapping("/kyc/{id}/approve")
    @Operation(summary = "Approve a driver KYC document and record audit trail")
    public ResponseEntity<ApiResponse<KycDecisionResponse>> approveKyc(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) KycApproveRequest request
    ) {
        String notes = request != null ? request.notes() : null;
        return ok(adminService.approveKyc(id, notes, currentUserService.requireUserId()), "KYC document approved");
    }

    @PostMapping("/kyc/{id}/reject")
    @Operation(summary = "Reject a driver KYC document with mandatory reason and audit trail")
    public ResponseEntity<ApiResponse<KycDecisionResponse>> rejectKyc(
            @PathVariable UUID id,
            @Valid @RequestBody KycRejectRequest request
    ) {
        return ok(adminService.rejectKyc(id, request.reason(), currentUserService.requireUserId()), "KYC document rejected");
    }

    @GetMapping("/service-zones")
    @Operation(summary = "List configured service zones")
    public ResponseEntity<ApiResponse<List<ServiceZoneDto>>> listServiceZones() {
        return ok(adminService.listServiceZones(), "Service zones retrieved");
    }

    @GetMapping("/vehicle-categories")
    @Operation(summary = "List vehicle categories")
    public ResponseEntity<ApiResponse<List<VehicleCategoryDto>>> listVehicleCategories() {
        return ok(adminService.listVehicleCategories(), "Vehicle categories retrieved");
    }

    @GetMapping("/support")
    @Operation(summary = "List support tickets")
    public ResponseEntity<ApiResponse<PageResponse<SupportTicketDto>>> listSupportTickets(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(adminService.listSupportTickets(status, page, size), "Support tickets retrieved");
    }

    @GetMapping("/disputes")
    @Operation(summary = "List payment and booking disputes")
    public ResponseEntity<ApiResponse<PageResponse<DisputeDto>>> listDisputes(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(adminService.listDisputes(status, page, size), "Disputes retrieved");
    }

    @GetMapping("/notifications")
    @Operation(summary = "List notifications for the authenticated Super Admin")
    public ResponseEntity<ApiResponse<PageResponse<AdminNotificationDto>>> listNotifications(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(
                adminService.listNotifications(currentUserService.requireUserId(), unreadOnly, category, search, page, size),
                "Notifications retrieved"
        );
    }

    @GetMapping("/notifications/unread-count")
    @Operation(summary = "Get unread notification count for the authenticated Super Admin")
    public ResponseEntity<ApiResponse<AdminUnreadCountDto>> getUnreadNotificationCount() {
        return ok(
                adminService.countUnreadNotifications(currentUserService.requireUserId()),
                "Unread notification count retrieved"
        );
    }

    @GetMapping(value = "/notifications/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Subscribe to real-time Super Admin operational notifications (SSE)")
    public SseEmitter streamNotifications() {
        UUID adminUserId = currentUserService.requireUserId();
        if (realtimeHub == null) {
            SseEmitter empty = new SseEmitter(1_000L);
            empty.complete();
            return empty;
        }
        return realtimeHub.subscribe(adminUserId);
    }

    @PatchMapping("/notifications/{id}/read")
    @Operation(summary = "Mark an admin notification as read")
    public ResponseEntity<ApiResponse<Void>> markNotificationRead(@PathVariable UUID id) {
        adminService.markNotificationRead(id, currentUserService.requireUserId());
        return ok(null, "Notification marked as read");
    }

    @PatchMapping("/notifications/read-all")
    @Operation(summary = "Mark all unread notifications as read for the authenticated Super Admin")
    public ResponseEntity<ApiResponse<AdminMarkAllReadDto>> markAllNotificationsRead() {
        return ok(
                adminService.markAllNotificationsRead(currentUserService.requireUserId()),
                "All notifications marked as read"
        );
    }

    @GetMapping("/audit-logs")
    @Operation(summary = "List immutable admin audit logs")
    public ResponseEntity<ApiResponse<PageResponse<AuditLogDto>>> listAuditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ok(adminService.listAuditLogs(page, size), "Audit logs retrieved");
    }

    @GetMapping("/settings")
    @Operation(summary = "List platform system settings")
    public ResponseEntity<ApiResponse<List<SystemSettingDto>>> listSettings() {
        return ok(adminService.listSettings(), "System settings retrieved");
    }

    private <T> ResponseEntity<ApiResponse<T>> ok(T data, String message) {
        return ResponseEntity.ok(ApiResponse.ok(data, message, MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)));
    }
}
