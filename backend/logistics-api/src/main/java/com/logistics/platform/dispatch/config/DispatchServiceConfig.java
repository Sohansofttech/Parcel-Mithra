package com.logistics.platform.dispatch.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.dispatch.service.DispatchService;
import com.logistics.platform.dispatch.service.PostgresDispatchService;
import com.logistics.platform.dispatch.service.UnconfiguredDispatchService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

/**
 * Wires {@link DispatchService} using {@link ObjectProvider}{@code <DataSource>}
 * so the {@code dev} profile starts cleanly without a configured database.
 */
@Configuration
public class DispatchServiceConfig {

    private static final Logger log = LoggerFactory.getLogger(DispatchServiceConfig.class);

    @Bean
    public DispatchService dispatchService(
            ObjectProvider<DataSource> dataSourceProvider,
            ObjectMapper objectMapper,
            ObjectProvider<PlatformTransactionManager> transactionManagerProvider
    ) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        PlatformTransactionManager txManager = transactionManagerProvider.getIfAvailable();
        if (dataSource != null && txManager != null) {
            log.info("DispatchService configured with PostgresDispatchService (DataSource bean detected).");
            return new PostgresDispatchService(dataSource, objectMapper, txManager);
        }
        log.info("DispatchService configured with UnconfiguredDispatchService (no DataSource bean configured).");
        return new UnconfiguredDispatchService();
    }
}
