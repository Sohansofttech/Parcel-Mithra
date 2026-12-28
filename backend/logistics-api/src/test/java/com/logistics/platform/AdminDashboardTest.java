package com.logistics.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.admin.dto.AdminDashboardDto;
import com.logistics.platform.admin.service.AdminQueryService;
import com.logistics.platform.admin.service.PostgresAdminQueryService;
import com.logistics.platform.common.constants.ApiConstants;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class AdminDashboardTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminQueryService adminQueryService;

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void dashboardEndpointReturnsAllTenKpiFieldsForSuperAdmin() throws Exception {
        when(adminQueryService.getDashboard()).thenReturn(new AdminDashboardDto(
                42L, 15L, 11L, 4L, 12L, 7L, 108L, 6L, new BigDecimal("25450.50"), 2L
        ));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalCustomers").value(42))
                .andExpect(jsonPath("$.data.totalDrivers").value(15))
                .andExpect(jsonPath("$.data.verifiedDrivers").value(11))
                .andExpect(jsonPath("$.data.pendingKycCount").value(4))
                .andExpect(jsonPath("$.data.totalVehicles").value(12))
                .andExpect(jsonPath("$.data.activeBookings").value(7))
                .andExpect(jsonPath("$.data.completedBookings").value(108))
                .andExpect(jsonPath("$.data.cancelledBookings").value(6))
                .andExpect(jsonPath("$.data.totalRevenueInr").value(25450.50))
                .andExpect(jsonPath("$.data.pendingDisputes").value(2));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void dashboardEndpointReturnsZerosForEmptyDatabase() throws Exception {
        when(adminQueryService.getDashboard()).thenReturn(new AdminDashboardDto(
                0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, BigDecimal.ZERO, 0L
        ));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalCustomers").value(0))
                .andExpect(jsonPath("$.data.totalDrivers").value(0))
                .andExpect(jsonPath("$.data.verifiedDrivers").value(0))
                .andExpect(jsonPath("$.data.pendingKycCount").value(0))
                .andExpect(jsonPath("$.data.totalVehicles").value(0))
                .andExpect(jsonPath("$.data.activeBookings").value(0))
                .andExpect(jsonPath("$.data.completedBookings").value(0))
                .andExpect(jsonPath("$.data.cancelledBookings").value(0))
                .andExpect(jsonPath("$.data.totalRevenueInr").value(0))
                .andExpect(jsonPath("$.data.pendingDisputes").value(0));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void dashboardReturns503WithClearCodeWhenSchemaMissing() throws Exception {
        when(adminQueryService.getDashboard()).thenThrow(
                new BadSqlGrammarException("dashboard", "SELECT COUNT(*) FROM public.customer_profiles",
                        new SQLException("relation \"public.customer_profiles\" does not exist"))
        );

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("DATABASE_QUERY_ERROR"));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void dashboardReturns503WithClearCodeWhenDatabaseUnreachable() throws Exception {
        when(adminQueryService.getDashboard()).thenThrow(
                new DataAccessResourceFailureException("Connection refused")
        );

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].code").value("DATABASE_UNAVAILABLE"));
    }

    @Test
    void postgresAdminQueryServiceHandlesEmptyNullResultsAsZeros() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData metaData = mock(ResultSetMetaData.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery(anyString())).thenReturn(rs);
        when(rs.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(1);
        when(rs.next()).thenReturn(true, false, true, false, true, false, true, false, true, false,
                true, false, true, false, true, false, true, false, true, false);
        when(rs.getObject(1)).thenReturn(null);
        when(rs.getLong(1)).thenReturn(0L);
        when(rs.getBigDecimal(1)).thenReturn(null);
        when(rs.wasNull()).thenReturn(true);

        PostgresAdminQueryService service = new PostgresAdminQueryService(dataSource, new ObjectMapper());
        AdminDashboardDto dto = service.getDashboard();

        assertThat(dto.totalCustomers()).isZero();
        assertThat(dto.totalDrivers()).isZero();
        assertThat(dto.verifiedDrivers()).isZero();
        assertThat(dto.pendingKycCount()).isZero();
        assertThat(dto.totalVehicles()).isZero();
        assertThat(dto.activeBookings()).isZero();
        assertThat(dto.completedBookings()).isZero();
        assertThat(dto.cancelledBookings()).isZero();
        assertThat(dto.totalRevenueInr()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(dto.pendingDisputes()).isZero();
    }
}
