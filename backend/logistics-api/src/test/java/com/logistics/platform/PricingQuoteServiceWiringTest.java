package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.pricing.service.PostgresPricingQuoteService;
import com.logistics.platform.pricing.service.PricingQuoteService;
import com.logistics.platform.pricing.service.UnconfiguredPricingQuoteService;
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

class PricingQuoteServiceWiringTest {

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
        private PricingQuoteService pricingQuoteService;

        @Test
        void wiresPostgresPricingQuoteService() {
            assertThat(pricingQuoteService).isInstanceOf(PostgresPricingQuoteService.class);
        }
    }

    @Nested
    @SpringBootTest(classes = LogisticsPlatformApplication.class)
    @AutoConfigureMockMvc
    @ActiveProfiles("dev")
    class WhenNoDataSourceConfigured {

        @Autowired
        private PricingQuoteService pricingQuoteService;

        @Autowired
        private MockMvc mockMvc;

        @Test
        void fallsBackToUnconfiguredPricingQuoteServiceAndReturns503() throws Exception {
            assertThat(pricingQuoteService).isInstanceOf(UnconfiguredPricingQuoteService.class);

            String body = """
                    {
                      "pickupLatitude": 12.9716,
                      "pickupLongitude": 77.5946,
                      "dropLatitude": 12.9352,
                      "dropLongitude": 77.6245,
                      "vehicleCategory": "SCOOTER"
                    }
                    """;

            mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/customers/quotes")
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
