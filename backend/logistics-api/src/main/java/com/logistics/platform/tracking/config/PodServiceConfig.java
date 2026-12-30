package com.logistics.platform.tracking.config;

import com.logistics.platform.driver.service.StorageSignedUrlService;
import com.logistics.platform.tracking.service.PodService;
import com.logistics.platform.tracking.service.PostgresPodService;
import com.logistics.platform.tracking.service.UnconfiguredPodService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Wires {@link PodService} using {@link ObjectProvider}{@code <DataSource>}
 * so the {@code dev} profile starts cleanly without a configured database.
 */
@Configuration
public class PodServiceConfig {

    private static final Logger log = LoggerFactory.getLogger(PodServiceConfig.class);

    @Bean
    public PodService podService(
            ObjectProvider<DataSource> dataSourceProvider,
            StorageSignedUrlService storageSignedUrlService
    ) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("PodService configured with PostgresPodService (DataSource bean detected).");
            return new PostgresPodService(dataSource, storageSignedUrlService);
        }
        log.info("PodService configured with UnconfiguredPodService (no DataSource bean configured).");
        return new UnconfiguredPodService();
    }
}
