package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.dispatch.config.DispatchExpiryScheduler;
import com.logistics.platform.dispatch.service.DispatchService;
import com.logistics.platform.dispatch.service.PostgresDispatchService;
import com.logistics.platform.dispatch.service.UnconfiguredDispatchService;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DispatchServiceWiringTest {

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

        @Bean
        PlatformTransactionManager transactionManager() {
            return mock(PlatformTransactionManager.class);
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
        private DispatchService dispatchService;

        @Autowired
        private ApplicationContext applicationContext;

        @Test
        void wiresPostgresDispatchServiceAndDisablesSchedulerWhenConfiguredOff() {
            assertThat(dispatchService).isInstanceOf(PostgresDispatchService.class);
            assertThat(applicationContext.getBeansOfType(DispatchExpiryScheduler.class)).isEmpty();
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
            "parcelmithra.dispatch.expiry-scheduler.initial-delay-ms=60000"
    })
    class WhenSchedulerEnabledByDefaultInDevDb {

        @Autowired
        private ApplicationContext applicationContext;

        @Test
        void enablesExpirySchedulerByDefaultInDevDb() {
            assertThat(applicationContext.getBeansOfType(DispatchExpiryScheduler.class)).hasSize(1);
        }
    }

    @Nested
    @SpringBootTest(classes = LogisticsPlatformApplication.class)
    @AutoConfigureMockMvc
    @ActiveProfiles("dev")
    class WhenNoDataSourceConfigured {

        @Autowired
        private DispatchService dispatchService;

        @Autowired
        private MockMvc mockMvc;

        @Test
        void fallsBackToUnconfiguredDispatchServiceAndReturns503() throws Exception {
            assertThat(dispatchService).isInstanceOf(UnconfiguredDispatchService.class);

            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/drivers/offers")
                            .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                    .authorities(() -> "ROLE_DRIVER")))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.errors[0].code").value("DATABASE_NOT_CONFIGURED"));
        }
    }
}
