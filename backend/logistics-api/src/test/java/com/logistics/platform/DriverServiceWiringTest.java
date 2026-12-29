package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.driver.service.DriverEarningsService;
import com.logistics.platform.driver.service.DriverNotificationService;
import com.logistics.platform.driver.service.DriverOfferService;
import com.logistics.platform.driver.service.DriverOnboardingService;
import com.logistics.platform.driver.service.DriverProfileService;
import com.logistics.platform.driver.service.DriverSupportService;
import com.logistics.platform.driver.service.DriverTripService;
import com.logistics.platform.driver.service.PostgresDriverEarningsService;
import com.logistics.platform.driver.service.PostgresDriverNotificationService;
import com.logistics.platform.driver.service.PostgresDriverOfferService;
import com.logistics.platform.driver.service.PostgresDriverOnboardingService;
import com.logistics.platform.driver.service.PostgresDriverProfileService;
import com.logistics.platform.driver.service.PostgresDriverSupportService;
import com.logistics.platform.driver.service.PostgresDriverTripService;
import com.logistics.platform.driver.service.UnconfiguredDriverEarningsService;
import com.logistics.platform.driver.service.UnconfiguredDriverNotificationService;
import com.logistics.platform.driver.service.UnconfiguredDriverOfferService;
import com.logistics.platform.driver.service.UnconfiguredDriverOnboardingService;
import com.logistics.platform.driver.service.UnconfiguredDriverProfileService;
import com.logistics.platform.driver.service.UnconfiguredDriverSupportService;
import com.logistics.platform.driver.service.UnconfiguredDriverTripService;
import com.logistics.platform.tracking.service.DriverTrackingService;
import com.logistics.platform.tracking.service.PostgresDriverTrackingService;
import com.logistics.platform.tracking.service.UnconfiguredDriverTrackingService;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DriverServiceWiringTest {

    private static final String EXCLUDE_DB_AUTOCONFIG =
            "spring.autoconfigure.exclude=" +
            "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration," +
            "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration," +
            "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration," +
            "org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration";

    @TestConfiguration
    static class MockDataSourceConfig {
        @Bean
        DataSource dataSource() {
            return mock(DataSource.class);
        }
    }

    @Nested
    @SpringBootTest(classes = {LogisticsPlatformApplication.class, MockDataSourceConfig.class})
    @ActiveProfiles("dev-db")
    @TestPropertySource(properties = {
            EXCLUDE_DB_AUTOCONFIG,
            "SUPABASE_DB_URL=jdbc:postgresql://localhost:5432/unused",
            "SUPABASE_DB_USERNAME=test",
            "SUPABASE_DB_PASSWORD=test"
    })
    class WhenDataSourcePresent {

        @Autowired
        private DriverProfileService driverProfileService;

        @Autowired
        private DriverOnboardingService driverOnboardingService;

        @Autowired
        private DriverOfferService driverOfferService;

        @Autowired
        private DriverTripService driverTripService;

        @Autowired
        private DriverTrackingService driverTrackingService;

        @Autowired
        private DriverEarningsService driverEarningsService;

        @Autowired
        private DriverNotificationService driverNotificationService;

        @Autowired
        private DriverSupportService driverSupportService;

        @Test
        void wiresPostgresDriverProfileService() {
            assertThat(driverProfileService).isInstanceOf(PostgresDriverProfileService.class);
            assertThat(driverOnboardingService).isInstanceOf(PostgresDriverOnboardingService.class);
            assertThat(driverOfferService).isInstanceOf(PostgresDriverOfferService.class);
            assertThat(driverTripService).isInstanceOf(PostgresDriverTripService.class);
            assertThat(driverTrackingService).isInstanceOf(PostgresDriverTrackingService.class);
            assertThat(driverEarningsService).isInstanceOf(PostgresDriverEarningsService.class);
            assertThat(driverNotificationService).isInstanceOf(PostgresDriverNotificationService.class);
            assertThat(driverSupportService).isInstanceOf(PostgresDriverSupportService.class);
        }
    }

    @Nested
    @SpringBootTest(classes = LogisticsPlatformApplication.class)
    @AutoConfigureMockMvc
    @ActiveProfiles("dev")
    class WhenNoDataSourceConfigured {

        @Autowired
        private DriverProfileService driverProfileService;

        @Autowired
        private DriverOnboardingService driverOnboardingService;

        @Autowired
        private DriverOfferService driverOfferService;

        @Autowired
        private DriverTripService driverTripService;

        @Autowired
        private DriverTrackingService driverTrackingService;

        @Autowired
        private DriverEarningsService driverEarningsService;

        @Autowired
        private DriverNotificationService driverNotificationService;

        @Autowired
        private DriverSupportService driverSupportService;

        @Autowired
        private MockMvc mockMvc;

        @Test
        void fallsBackToUnconfiguredDriverProfileServiceAndReturns503() throws Exception {
            assertThat(driverProfileService).isInstanceOf(UnconfiguredDriverProfileService.class);
            assertThat(driverOnboardingService).isInstanceOf(UnconfiguredDriverOnboardingService.class);
            assertThat(driverOfferService).isInstanceOf(UnconfiguredDriverOfferService.class);
            assertThat(driverTripService).isInstanceOf(UnconfiguredDriverTripService.class);
            assertThat(driverTrackingService).isInstanceOf(UnconfiguredDriverTrackingService.class);
            assertThat(driverEarningsService).isInstanceOf(UnconfiguredDriverEarningsService.class);
            assertThat(driverNotificationService).isInstanceOf(UnconfiguredDriverNotificationService.class);
            assertThat(driverSupportService).isInstanceOf(UnconfiguredDriverSupportService.class);

            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/me")
                            .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                    .authorities(() -> "ROLE_DRIVER")))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.errors[0].code").value("DATABASE_NOT_CONFIGURED"));

            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/onboarding")
                            .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                    .authorities(() -> "ROLE_DRIVER")))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.errors[0].code").value("DATABASE_NOT_CONFIGURED"));

            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/driver/offers")
                            .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                    .authorities(() -> "ROLE_DRIVER")))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.errors[0].code").value("DATABASE_NOT_CONFIGURED"));

            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/driver/trips/active")
                            .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                    .authorities(() -> "ROLE_DRIVER")))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.errors[0].code").value("DATABASE_NOT_CONFIGURED"));

            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/driver/earnings/summary")
                            .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                    .authorities(() -> "ROLE_DRIVER")))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.errors[0].code").value("DATABASE_NOT_CONFIGURED"));
        }
    }
}
