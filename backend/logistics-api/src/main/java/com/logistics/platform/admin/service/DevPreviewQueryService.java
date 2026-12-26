package com.logistics.platform.admin.service;

import com.logistics.platform.admin.dto.DevCustomerPreviewDto;
import com.logistics.platform.admin.dto.DevDashboardKpiDto;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Read-only, minimized queries for the local Super Admin preview. */
@Service
@Profile("dev-db & !prod")
@ConditionalOnProperty(prefix = "parcelmithra.dev-preview", name = "enabled", havingValue = "true")
public class DevPreviewQueryService {

    private final JdbcTemplate jdbc;

    public DevPreviewQueryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public DevDashboardKpiDto getDashboard() {
        long customers = count(
                "SELECT COUNT(DISTINCT c.id) FROM public.customer_profiles c " +
                        "JOIN public.profiles p ON p.id = c.user_id " +
                        "JOIN public.user_roles ur ON ur.user_id = p.id " +
                        "WHERE ur.role = 'CUSTOMER'"
        );
        long drivers = count(
                "SELECT COUNT(DISTINCT d.id) FROM public.driver_profiles d " +
                        "JOIN public.profiles p ON p.id = d.user_id " +
                        "JOIN public.user_roles ur ON ur.user_id = p.id AND ur.role = 'DRIVER'"
        );
        long verifiedDrivers = count(
                "SELECT COUNT(DISTINCT d.id) FROM public.driver_profiles d " +
                        "JOIN public.profiles p ON p.id = d.user_id " +
                        "JOIN public.user_roles ur ON ur.user_id = p.id AND ur.role = 'DRIVER' " +
                        "WHERE d.kyc_status = 'APPROVED'"
        );
        long vehicles = count(
                "SELECT COUNT(DISTINCT v.id) FROM public.vehicles v " +
                        "JOIN public.driver_profiles d ON d.id = v.driver_id " +
                        "JOIN public.user_roles ur ON ur.user_id = d.user_id AND ur.role = 'DRIVER' " +
                        "WHERE v.is_active = TRUE"
        );
        long totalBookings = count("SELECT COUNT(*) FROM public.bookings");
        long activeBookings = count(
                "SELECT COUNT(*) FROM public.bookings WHERE status IN " +
                        "('REQUESTED','SEARCHING_DRIVER','DRIVER_ASSIGNED','DRIVER_ARRIVED_PICKUP','LOADING','IN_TRANSIT','ARRIVED_DROP')"
        );
        long completedBookings = count("SELECT COUNT(*) FROM public.bookings WHERE status = 'COMPLETED'");
        long cancelledBookings = count(
                "SELECT COUNT(*) FROM public.bookings WHERE status IN " +
                        "('CANCELLED_BY_CUSTOMER','CANCELLED_BY_DRIVER','CANCELLED_BY_ADMIN')"
        );
        return new DevDashboardKpiDto(
                customers, drivers, verifiedDrivers, vehicles, totalBookings,
                activeBookings, completedBookings, cancelledBookings
        );
    }

    @Transactional(readOnly = true)
    public List<DevCustomerPreviewDto> listCustomers() {
        return jdbc.query(
                "SELECT c.id, p.full_name, p.email, ur.role::TEXT AS role, " +
                        "p.account_status::TEXT AS account_status, c.default_city " +
                        "FROM public.profiles p " +
                        "JOIN public.user_roles ur ON ur.user_id = p.id AND ur.role = 'CUSTOMER' " +
                        "JOIN public.customer_profiles c ON c.user_id = p.id " +
                        "ORDER BY p.created_at DESC, p.id",
                (rs, rowNum) -> new DevCustomerPreviewDto(
                        rs.getObject("id", java.util.UUID.class),
                        rs.getString("full_name"),
                        rs.getString("email"),
                        rs.getString("role"),
                        rs.getString("account_status"),
                        rs.getString("default_city")
                )
        );
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value != null ? value : 0L;
    }
}
