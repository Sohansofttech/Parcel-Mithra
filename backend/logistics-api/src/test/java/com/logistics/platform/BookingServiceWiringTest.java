package com.logistics.platform;

import com.logistics.platform.booking.service.BookingService;
import com.logistics.platform.booking.service.PostgresBookingService;
import com.logistics.platform.booking.service.UnconfiguredBookingService;
import com.logistics.platform.common.constants.ApiConstants;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingServiceWiringTest {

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
        private BookingService bookingService;

        @Test
        void wiresPostgresBookingService() {
            assertThat(bookingService).isInstanceOf(PostgresBookingService.class);
        }
    }

    @Nested
    @SpringBootTest(classes = LogisticsPlatformApplication.class)
    @AutoConfigureMockMvc
    @ActiveProfiles("dev")
    class WhenNoDataSourceConfigured {

        @Autowired
        private BookingService bookingService;

        @Autowired
        private MockMvc mockMvc;

        @Test
        void fallsBackToUnconfiguredBookingServiceAndReturns503() throws Exception {
            assertThat(bookingService).isInstanceOf(UnconfiguredBookingService.class);

            String body = """
                    {
                      "quoteId": "11111111-1111-1111-1111-111111111111",
                      "pickup": {
                        "addressLine": "MG Road, Bengaluru",
                        "latitude": 12.9716,
                        "longitude": 77.5946
                      },
                      "drop": {
                        "addressLine": "Koramangala, Bengaluru",
                        "latitude": 12.9352,
                        "longitude": 77.6245
                      },
                      "idempotencyKey": "idem-unconfigured"
                    }
                    """;

            mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/bookings")
                            .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                                    .authorities(() -> "ROLE_CUSTOMER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.errors[0].code").value("DATABASE_NOT_CONFIGURED"));
        }
    }
}
