package com.logistics.platform.tracking.config;

import com.logistics.platform.tracking.service.DriverTrackingService;
import com.logistics.platform.tracking.service.PostgresDriverTrackingService;
import com.logistics.platform.tracking.service.PostgresTrackingService;
import com.logistics.platform.tracking.service.TrackingService;
import com.logistics.platform.tracking.service.UnconfiguredDriverTrackingService;
import com.logistics.platform.tracking.service.UnconfiguredTrackingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Wires {@link TrackingService} and legacy {@link DriverTrackingService} using
 * {@link ObjectProvider}{@code <DataSource>} so the {@code dev} profile starts
 * cleanly without a configured database.
 */
@Configuration
public class TrackingServiceConfig {

    private static final Logger log = LoggerFactory.getLogger(TrackingServiceConfig.class);

    @Bean
    public TrackingService trackingService(ObjectProvider<DataSource> dataSourceProvider) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("TrackingService configured with PostgresTrackingService (DataSource bean detected).");
            return new PostgresTrackingService(dataSource);
        }
        log.info("TrackingService configured with UnconfiguredTrackingService (no DataSource bean configured).");
        return new UnconfiguredTrackingService();
    }

    @Bean
    public DriverTrackingService driverTrackingService(ObjectProvider<DataSource> dataSourceProvider) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("DriverTrackingService configured with PostgresDriverTrackingService (DataSource bean detected).");
            return new PostgresDriverTrackingService(dataSource);
        }
        log.info("DriverTrackingService configured with UnconfiguredDriverTrackingService (no DataSource bean configured).");
        return new UnconfiguredDriverTrackingService();
    }
}
