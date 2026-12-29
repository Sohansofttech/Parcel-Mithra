package com.logistics.platform.vehicle.config;

import com.logistics.platform.vehicle.service.PostgresVehicleService;
import com.logistics.platform.vehicle.service.UnconfiguredVehicleService;
import com.logistics.platform.vehicle.service.VehicleService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Wires {@link VehicleService} using {@link ObjectProvider}{@code <DataSource>}
 * so the {@code dev} profile starts cleanly without a configured database.
 */
@Configuration
public class VehicleServiceConfig {

    private static final Logger log = LoggerFactory.getLogger(VehicleServiceConfig.class);

    @Bean
    public VehicleService vehicleService(ObjectProvider<DataSource> dataSourceProvider) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("VehicleService configured with PostgresVehicleService (DataSource bean detected).");
            return new PostgresVehicleService(dataSource);
        }
        log.info("VehicleService configured with UnconfiguredVehicleService (no DataSource bean configured).");
        return new UnconfiguredVehicleService();
    }
}
