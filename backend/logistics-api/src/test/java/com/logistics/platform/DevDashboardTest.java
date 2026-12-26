package com.logistics.platform;

import com.logistics.platform.admin.dto.DevCustomerPreviewDto;
import com.logistics.platform.admin.dto.DevDashboardKpiDto;
import com.logistics.platform.admin.service.DevPreviewQueryService;
import com.logistics.platform.common.constants.ApiConstants;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DevDashboardTest {

    private static final String EXCLUDE_DB_AUTOCONFIG =
            "spring.autoconfigure.exclude=" +
            "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration," +
            "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration," +
            "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration," +
            "org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration";

    @TestConfiguration
    static class MockDataSourceConfig {
        @Bean
        DataSource mockDataSource() throws Exception {
            DataSource ds = mock(DataSource.class);
            when(ds.getConnection()).thenAnswer(inv -> {
                Connection conn = mock(Connection.class);
                Statement stmt = mock(Statement.class);
                ResultSet rs = mock(ResultSet.class);
                ResultSetMetaData meta = mock(ResultSetMetaData.class);
                when(conn.createStatement()).thenReturn(stmt);
                when(stmt.executeQuery(contains("FROM public.bookings"))).thenReturn(rs);
                when(rs.getMetaData()).thenReturn(meta);
                when(meta.getColumnCount()).thenReturn(1);
                when(rs.next()).thenReturn(true, false);
                when(rs.getObject(1)).thenReturn(0L);
                when(rs.getLong(1)).thenReturn(0L);
                return conn;
            });
            return ds;
        }
    }

    @Nested
    @SpringBootTest(classes = {LogisticsPlatformApplication.class, MockDataSourceConfig.class})
    @AutoConfigureMockMvc
    @ActiveProfiles("dev-db")
    @TestPropertySource(properties = {
            EXCLUDE_DB_AUTOCONFIG,
            "SUPABASE_DB_URL=jdbc:postgresql://localhost:5432/unused",
            "SUPABASE_DB_USERNAME=test",
            "SUPABASE_DB_PASSWORD=test",
            "parcelmithra.dev-preview.enabled=true"
    })
    class WhenDevDbProfileActive {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private DevPreviewQueryService previewQueryService;

        @Test
        void devDashboardReturnsZeroCountsForEmptyDatabaseOnLoopback() throws Exception {
            when(previewQueryService.getDashboard()).thenReturn(new DevDashboardKpiDto(
                    0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L
            ));

            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/dev/dashboard")
                            .with(req -> {
                                req.setRemoteAddr("127.0.0.1");
                                return req;
                            }))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.totalCustomers").value(0))
                    .andExpect(jsonPath("$.data.totalDrivers").value(0))
                    .andExpect(jsonPath("$.data.verifiedDrivers").value(0))
                    .andExpect(jsonPath("$.data.totalVehicles").value(0))
                    .andExpect(jsonPath("$.data.totalBookings").value(0))
                    .andExpect(jsonPath("$.data.activeBookings").value(0))
                    .andExpect(jsonPath("$.data.completedBookings").value(0))
                    .andExpect(jsonPath("$.data.cancelledBookings").value(0));
        }

        @Test
        void devDashboardRejectsNonLoopbackRequests() throws Exception {
            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/dev/dashboard")
                            .with(req -> {
                                req.setRemoteAddr("203.0.113.10");
                                return req;
                            }))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.errors[0].code").value("DEV_LOCAL_ONLY"));
        }

        @Test
        void devDashboardReturnsActualAggregateCountsOnLoopback() throws Exception {
            when(previewQueryService.getDashboard()).thenReturn(new DevDashboardKpiDto(
                    1L, 9L, 7L, 7L, 0L, 5L, 42L, 3L
            ));

            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/dev/dashboard")
                            .with(req -> {
                                req.setRemoteAddr("127.0.0.1");
                                return req;
                            }))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.totalCustomers").value(1))
                    .andExpect(jsonPath("$.data.totalDrivers").value(9))
                    .andExpect(jsonPath("$.data.totalVehicles").value(7))
                    .andExpect(jsonPath("$.data.activeBookings").value(5))
                    .andExpect(jsonPath("$.data.completedBookings").value(42))
                    .andExpect(jsonPath("$.data.cancelledBookings").value(3));
        }

        @Test
        void devCustomerPreviewReturnsOnlyMinimumCustomerFields() throws Exception {
            when(previewQueryService.listCustomers()).thenReturn(List.of(new DevCustomerPreviewDto(
                    UUID.fromString("22222222-2222-2222-2222-222222222222"),
                    "Kiran Kumar K R", "kiran@junkitout.in", "CUSTOMER", "ACTIVE", "Bengaluru"
            )));

            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/dev/customers")
                            .with(req -> {
                                req.setRemoteAddr("127.0.0.1");
                                return req;
                            }))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].fullName").value("Kiran Kumar K R"))
                    .andExpect(jsonPath("$.data[0].email").value("kiran@junkitout.in"))
                    .andExpect(jsonPath("$.data[0].role").value("CUSTOMER"))
                    .andExpect(jsonPath("$.data[0].accountStatus").value("ACTIVE"))
                    .andExpect(jsonPath("$.data[0].city").value("Bengaluru"))
                    .andExpect(jsonPath("$.data[0].phone").doesNotExist())
                    .andExpect(jsonPath("$.data[0].billingAddress").doesNotExist());
        }

        @Test
        void existingAdminEndpointsRemainProtectedInDevDbMode() throws Exception {
            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard"))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @SpringBootTest(classes = {LogisticsPlatformApplication.class, MockDataSourceConfig.class})
    @AutoConfigureMockMvc
    @ActiveProfiles("prod")
    @TestPropertySource(properties = {
            EXCLUDE_DB_AUTOCONFIG,
            "SUPABASE_DB_URL=jdbc:postgresql://localhost:5432/unused",
            "SUPABASE_DB_USERNAME=test",
            "SUPABASE_DB_PASSWORD=test",
            "APP_CORS_ALLOWED_ORIGINS=https://parcel-mithra.vercel.app",
            "SUPABASE_JWT_ISSUER_URI=https://test-project.supabase.co/auth/v1",
            "SUPABASE_JWKS_URI=https://test-project.supabase.co/auth/v1/.well-known/jwks.json"
    })
    class WhenProdProfileActive {

        @Autowired
        private MockMvc mockMvc;

        @Test
        void devDashboardIsLockedWithoutAuthInProd() throws Exception {
            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/dev/dashboard"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @WithMockUser(roles = "SUPER_ADMIN")
        void devDashboardRouteDoesNotExistEvenWhenAuthenticatedInProd() throws Exception {
            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/dev/dashboard"))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @SpringBootTest(classes = {LogisticsPlatformApplication.class, MockDataSourceConfig.class})
    @AutoConfigureMockMvc
    @ActiveProfiles({"dev-db", "prod"})
    @TestPropertySource(properties = {
            EXCLUDE_DB_AUTOCONFIG,
            "SUPABASE_DB_URL=jdbc:postgresql://localhost:5432/unused",
            "SUPABASE_DB_USERNAME=test",
            "SUPABASE_DB_PASSWORD=test",
            "APP_CORS_ALLOWED_ORIGINS=https://parcel-mithra.vercel.app",
            "SUPABASE_JWT_ISSUER_URI=https://test-project.supabase.co/auth/v1",
            "SUPABASE_JWKS_URI=https://test-project.supabase.co/auth/v1/.well-known/jwks.json"
    })
    class WhenBothDevDbAndProdProfilesActive {

        @Autowired
        private MockMvc mockMvc;

        @Test
        void prodTakesPrecedenceAndDisablesDevDashboard() throws Exception {
            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/dev/dashboard"))
                    .andExpect(status().isUnauthorized());
        }
    }
}
