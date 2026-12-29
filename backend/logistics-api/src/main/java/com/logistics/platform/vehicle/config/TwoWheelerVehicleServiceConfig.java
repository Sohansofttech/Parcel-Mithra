package com.logistics.platform.vehicle.config;

import com.logistics.platform.vehicle.service.PostgresTwoWheelerVehicleService;
import com.logistics.platform.vehicle.service.TwoWheelerVehicleService;
import com.logistics.platform.vehicle.service.UnconfiguredTwoWheelerVehicleService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Wires {@link TwoWheelerVehicleService} using {@link ObjectProvider}{@code <DataSource>}
 * so the {@code dev} profile starts cleanly without a configured database.
 */
@Configuration
public class TwoWheelerVehicleServiceConfig {

    private static final Logger log = LoggerFactory.getLogger(TwoWheelerVehicleServiceConfig.class);

    @Bean
    public TwoWheelerVehicleService twoWheelerVehicleService(ObjectProvider<DataSource> dataSourceProvider) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("TwoWheelerVehicleService configured with PostgresTwoWheelerVehicleService (DataSource bean detected).");
            return new PostgresTwoWheelerVehicleService(dataSource);
        }
        log.info("TwoWheelerVehicleService configured with UnconfiguredTwoWheelerVehicleService (no DataSource bean configured).");
        return new UnconfiguredTwoWheelerVehicleService();
    }
}
