package com.logistics.platform.driver.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.delivery.service.DeliveryCompletionOtpService;
import com.logistics.platform.dispatch.service.DispatchService;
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
import com.logistics.platform.driver.service.StorageSignedUrlService;
import com.logistics.platform.driver.service.UnconfiguredDriverEarningsService;
import com.logistics.platform.driver.service.UnconfiguredDriverNotificationService;
import com.logistics.platform.driver.service.UnconfiguredDriverOfferService;
import com.logistics.platform.driver.service.UnconfiguredDriverOnboardingService;
import com.logistics.platform.driver.service.UnconfiguredDriverProfileService;
import com.logistics.platform.driver.service.UnconfiguredDriverSupportService;
import com.logistics.platform.driver.service.UnconfiguredDriverTripService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Wires driver services using {@link ObjectProvider}{@code <DataSource>}
 * so the {@code dev} profile starts cleanly without a configured database.
 */
@Configuration
public class DriverServiceConfig {

    private static final Logger log = LoggerFactory.getLogger(DriverServiceConfig.class);

    @Bean
    public DriverProfileService driverProfileService(ObjectProvider<DataSource> dataSourceProvider) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("DriverProfileService configured with PostgresDriverProfileService (DataSource bean detected).");
            return new PostgresDriverProfileService(dataSource);
        }
        log.info("DriverProfileService configured with UnconfiguredDriverProfileService (no DataSource bean configured).");
        return new UnconfiguredDriverProfileService();
    }

    @Bean
    public DriverOnboardingService driverOnboardingService(
            ObjectProvider<DataSource> dataSourceProvider,
            StorageSignedUrlService storageSignedUrlService
    ) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("DriverOnboardingService configured with PostgresDriverOnboardingService (DataSource bean detected).");
            return new PostgresDriverOnboardingService(dataSource, storageSignedUrlService);
        }
        log.info("DriverOnboardingService configured with UnconfiguredDriverOnboardingService (no DataSource bean configured).");
        return new UnconfiguredDriverOnboardingService();
    }

    @Bean
    public DriverOfferService driverOfferService(
            ObjectProvider<DataSource> dataSourceProvider,
            ObjectMapper objectMapper,
            ObjectProvider<DispatchService> dispatchServiceProvider
    ) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("DriverOfferService configured with PostgresDriverOfferService (DataSource bean detected).");
            return new PostgresDriverOfferService(dataSource, objectMapper, dispatchServiceProvider.getIfAvailable());
        }
        log.info("DriverOfferService configured with UnconfiguredDriverOfferService (no DataSource bean configured).");
        return new UnconfiguredDriverOfferService();
    }

    @Bean
    public DriverTripService driverTripService(
            ObjectProvider<DataSource> dataSourceProvider,
            StorageSignedUrlService storageSignedUrlService,
            ObjectProvider<DeliveryCompletionOtpService> deliveryOtpServiceProvider
    ) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("DriverTripService configured with PostgresDriverTripService (DataSource bean detected).");
            return new PostgresDriverTripService(dataSource, storageSignedUrlService, deliveryOtpServiceProvider.getIfAvailable());
        }
        log.info("DriverTripService configured with UnconfiguredDriverTripService (no DataSource bean configured).");
        return new UnconfiguredDriverTripService();
    }

    @Bean
    public DriverEarningsService driverEarningsService(ObjectProvider<DataSource> dataSourceProvider) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("DriverEarningsService configured with PostgresDriverEarningsService (DataSource bean detected).");
            return new PostgresDriverEarningsService(dataSource);
        }
        log.info("DriverEarningsService configured with UnconfiguredDriverEarningsService (no DataSource bean configured).");
        return new UnconfiguredDriverEarningsService();
    }

    @Bean
    public DriverNotificationService driverNotificationService(
            ObjectProvider<DataSource> dataSourceProvider,
            ObjectMapper objectMapper
    ) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("DriverNotificationService configured with PostgresDriverNotificationService (DataSource bean detected).");
            return new PostgresDriverNotificationService(dataSource, objectMapper);
        }
        log.info("DriverNotificationService configured with UnconfiguredDriverNotificationService (no DataSource bean configured).");
        return new UnconfiguredDriverNotificationService();
    }

    @Bean
    public DriverSupportService driverSupportService(ObjectProvider<DataSource> dataSourceProvider) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("DriverSupportService configured with PostgresDriverSupportService (DataSource bean detected).");
            return new PostgresDriverSupportService(dataSource);
        }
        log.info("DriverSupportService configured with UnconfiguredDriverSupportService (no DataSource bean configured).");
        return new UnconfiguredDriverSupportService();
    }
}
