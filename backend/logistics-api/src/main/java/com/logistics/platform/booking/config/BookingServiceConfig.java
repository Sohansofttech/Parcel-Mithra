package com.logistics.platform.booking.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.booking.service.BookingService;
import com.logistics.platform.booking.service.PostgresBookingService;
import com.logistics.platform.booking.service.UnconfiguredBookingService;
import com.logistics.platform.dispatch.service.DispatchService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Wires {@link BookingService} using {@link ObjectProvider}{@code <DataSource>}
 * so the {@code dev} profile starts cleanly without a configured database.
 */
@Configuration
public class BookingServiceConfig {

    private static final Logger log = LoggerFactory.getLogger(BookingServiceConfig.class);

    @Bean
    public BookingService bookingService(
            ObjectProvider<DataSource> dataSourceProvider,
            ObjectMapper objectMapper,
            ObjectProvider<DispatchService> dispatchServiceProvider
    ) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("BookingService configured with PostgresBookingService (DataSource bean detected).");
            return new PostgresBookingService(dataSource, objectMapper, dispatchServiceProvider.getIfAvailable());
        }
        log.info("BookingService configured with UnconfiguredBookingService (no DataSource bean configured).");
        return new UnconfiguredBookingService();
    }
}
