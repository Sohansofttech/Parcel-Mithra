package com.logistics.platform;

import com.logistics.platform.admin.service.AdminQueryService;
import com.logistics.platform.admin.service.PostgresAdminQueryService;
import com.logistics.platform.admin.service.UnconfiguredAdminQueryService;
import com.logistics.platform.common.constants.ApiConstants;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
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

/**
 * Regression tests ensuring {@code AdminQueryService} selects
 * {@link PostgresAdminQueryService} whenever a {@link DataSource} bean exists
 * (without {@code @ConditionalOnBean} premature-evaluation bugs), and falls back
 * to {@link UnconfiguredAdminQueryService} only when genuinely unconfigured.
 */
class AdminQueryServiceWiringTest {

    private static final String EXCLUDE_DB_AUTOCONFIG =
            "spring.autoconfigure.exclude=" +
            "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration," +
            "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration," +
            "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration," +
            "org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration";

    @TestConfiguration
    static class ConnectedDataSourceConfig {
        @Bean
        DataSource dataSource() throws Exception {
            DataSource ds = mock(DataSource.class);
            when(ds.getConnection()).thenAnswer(inv -> {
                Connection conn = mock(Connection.class);
                Statement stmt = mock(Statement.class);
                when(conn.createStatement()).thenReturn(stmt);
                when(stmt.executeQuery(anyString())).thenAnswer(q -> {
                    String sql = q.getArgument(0, String.class);
                    ResultSet rs = mock(ResultSet.class);
                    ResultSetMetaData meta = mock(ResultSetMetaData.class);
                    when(rs.getMetaData()).thenReturn(meta);
                    when(meta.getColumnCount()).thenReturn(1);
                    when(rs.next()).thenReturn(true, false);
                    if (sql.contains("SUM(amount_inr)")) {
                        when(rs.getBigDecimal(1)).thenReturn(new BigDecimal("1250.50"));
                        when(rs.getObject(1)).thenReturn(new BigDecimal("1250.50"));
                    } else if (sql.contains("FROM public.customer_profiles")) {
                        when(rs.getLong(1)).thenReturn(4L);
                        when(rs.getObject(1)).thenReturn(4L);
                    } else if (sql.contains("d.kyc_status = 'APPROVED'")) {
                        when(rs.getLong(1)).thenReturn(2L);
                        when(rs.getObject(1)).thenReturn(2L);
                    } else if (sql.contains("FROM public.driver_profiles")) {
                        when(rs.getLong(1)).thenReturn(3L);
                        when(rs.getObject(1)).thenReturn(3L);
                    } else if (sql.contains("FROM public.bookings") && !sql.contains("WHERE")) {
                        when(rs.getLong(1)).thenReturn(7L);
                        when(rs.getObject(1)).thenReturn(7L);
                    } else {
                        when(rs.getLong(1)).thenReturn(1L);
                        when(rs.getObject(1)).thenReturn(1L);
                    }
                    return rs;
                });
                return conn;
            });
            return ds;
        }
    }

    @TestConfiguration
    static class FailingQueryDataSourceConfig {
        @Bean
        DataSource dataSource() throws Exception {
            DataSource ds = mock(DataSource.class);
            when(ds.getConnection()).thenAnswer(inv -> {
                Connection conn = mock(Connection.class);
                Statement stmt = mock(Statement.class);
                when(conn.createStatement()).thenReturn(stmt);
                when(stmt.executeQuery(anyString()))
                        .thenThrow(new SQLException("relation \"public.customer_profiles\" does not exist", "42P01"));
                return conn;
            });
            return ds;
        }
    }

    @Nested
    @SpringBootTest(classes = {LogisticsPlatformApplication.class, ConnectedDataSourceConfig.class})
    @AutoConfigureMockMvc
    @ActiveProfiles("dev-db")
    @TestPropertySource(properties = {
            EXCLUDE_DB_AUTOCONFIG,
            "SUPABASE_DB_URL=jdbc:postgresql://localhost:5432/unused",
            "SUPABASE_DB_USERNAME=test",
            "SUPABASE_DB_PASSWORD=test",
            "parcelmithra.dev-preview.enabled=true"
    })
    class WhenDataSourcePresent {

        @Autowired
        private AdminQueryService adminQueryService;

        @Autowired
        private MockMvc mockMvc;

        @Test
        void wiresRealPostgresAdminQueryServiceWithoutMocking() {
            assertThat(adminQueryService).isInstanceOf(PostgresAdminQueryService.class);
        }

        @Test
        void devDashboardExecutesRealSqlQueriesAndNeverReturnsNotConfigured() throws Exception {
            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/dev/dashboard")
                            .with(req -> {
                                req.setRemoteAddr("127.0.0.1");
                                return req;
                            }))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.totalCustomers").value(4))
                    .andExpect(jsonPath("$.data.totalDrivers").value(3))
                    .andExpect(jsonPath("$.data.verifiedDrivers").value(2))
                    .andExpect(jsonPath("$.data.totalVehicles").value(1))
                    .andExpect(jsonPath("$.data.totalBookings").value(7))
                    .andExpect(jsonPath("$.data.activeBookings").value(1));
        }
    }

    @Nested
    @SpringBootTest(classes = {LogisticsPlatformApplication.class, FailingQueryDataSourceConfig.class})
    @AutoConfigureMockMvc
    @ActiveProfiles("dev-db")
    @TestPropertySource(properties = {
            EXCLUDE_DB_AUTOCONFIG,
            "SUPABASE_DB_URL=jdbc:postgresql://localhost:5432/unused",
            "SUPABASE_DB_USERNAME=test",
            "SUPABASE_DB_PASSWORD=test",
            "parcelmithra.dev-preview.enabled=true"
    })
    class WhenQueryFailsAgainstConnectedDataSource {

        @Autowired
        private AdminQueryService adminQueryService;

        @Autowired
        private MockMvc mockMvc;

        @Test
        void reportsDatabaseQueryErrorNotNotConfiguredOrFakeZeros() throws Exception {
            assertThat(adminQueryService).isInstanceOf(PostgresAdminQueryService.class);

            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/dev/dashboard")
                            .with(req -> {
                                req.setRemoteAddr("127.0.0.1");
                                return req;
                            }))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.errors[0].code").value("DATABASE_QUERY_ERROR"));
        }
    }

    @Nested
    @SpringBootTest(classes = LogisticsPlatformApplication.class)
    @ActiveProfiles("dev")
    class WhenNoDataSourceConfigured {

        @Autowired
        private AdminQueryService adminQueryService;

        @Test
        void fallsBackToUnconfiguredAdminQueryServiceOnlyWhenDataSourceMissing() {
            assertThat(adminQueryService).isInstanceOf(UnconfiguredAdminQueryService.class);
        }
    }
}
