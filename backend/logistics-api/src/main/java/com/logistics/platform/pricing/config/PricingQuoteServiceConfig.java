package com.logistics.platform.pricing.config;

import com.logistics.platform.pricing.service.PostgresPricingQuoteService;
import com.logistics.platform.pricing.service.PricingCalculator;
import com.logistics.platform.pricing.service.PricingQuoteService;
import com.logistics.platform.pricing.service.RouteDistanceService;
import com.logistics.platform.pricing.service.UnconfiguredPricingQuoteService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Wires {@link PricingQuoteService} using {@link ObjectProvider}{@code <DataSource>}
 * so the {@code dev} profile starts cleanly without a configured database.
 */
@Configuration
public class PricingQuoteServiceConfig {

    private static final Logger log = LoggerFactory.getLogger(PricingQuoteServiceConfig.class);

    @Bean
    public PricingQuoteService pricingQuoteService(
            ObjectProvider<DataSource> dataSourceProvider,
            RouteDistanceService routeDistanceService,
            PricingCalculator pricingCalculator
    ) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("PricingQuoteService configured with PostgresPricingQuoteService (DataSource bean detected).");
            return new PostgresPricingQuoteService(dataSource, routeDistanceService, pricingCalculator);
        }
        log.info("PricingQuoteService configured with UnconfiguredPricingQuoteService (no DataSource bean configured).");
        return new UnconfiguredPricingQuoteService();
    }
}
