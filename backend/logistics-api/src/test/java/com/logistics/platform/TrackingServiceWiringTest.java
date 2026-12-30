package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.tracking.service.PodService;
import com.logistics.platform.tracking.service.PostgresPodService;
import com.logistics.platform.tracking.service.PostgresTrackingService;
import com.logistics.platform.tracking.service.TrackingService;
import com.logistics.platform.tracking.service.UnconfiguredPodService;
import com.logistics.platform.tracking.service.UnconfiguredTrackingService;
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

class TrackingServiceWiringTest {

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
            "SUPABASE_DB_PASSWORD=test",
            "parcelmithra.dispatch.expiry-scheduler.enabled=false"
    })
    class WhenDataSourcePresent {

        @Autowired
        private TrackingService trackingService;

        @Autowired
        private PodService podService;

        @Test
        void wiresPostgresTrackingService() {
            assertThat(trackingService).isInstanceOf(PostgresTrackingService.class);
            assertThat(podService).isInstanceOf(PostgresPodService.class);
        }
    }

    @Nested
    @SpringBootTest(classes = LogisticsPlatformApplication.class)
    @AutoConfigureMockMvc
    @ActiveProfiles("dev")
    class WhenNoDataSourceConfigured {

        @Autowired
        private TrackingService trackingService;

        @Autowired
        private PodService podService;

        @Autowired
        private MockMvc mockMvc;

        @Test
        void fallsBackToUnconfiguredTrackingServiceAndReturns503() throws Exception {
            assertThat(trackingService).isInstanceOf(UnconfiguredTrackingService.class);
            assertThat(podService).isInstanceOf(UnconfiguredPodService.class);

            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/trips/active")
                            .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                    .authorities(() -> "ROLE_DRIVER")))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.errors[0].code").value("DATABASE_NOT_CONFIGURED"));
        }
    }
}
