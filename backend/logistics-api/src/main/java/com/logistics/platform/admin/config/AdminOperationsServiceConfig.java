package com.logistics.platform.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.admin.service.AdminOperationsService;
import com.logistics.platform.admin.service.PostgresAdminOperationsService;
import com.logistics.platform.admin.service.UnconfiguredAdminOperationsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;

/**
 * Wires {@link AdminOperationsService} using {@link ObjectProvider}{@code <DataSource>}
 * at instantiation time so HikariCP's DataSource bean is detected reliably.
 */
@Configuration
public class AdminOperationsServiceConfig {

    private static final Logger log = LoggerFactory.getLogger(AdminOperationsServiceConfig.class);

    @Bean
    public AdminOperationsService adminOperationsService(
            ObjectProvider<DataSource> dataSourceProvider,
            ObjectMapper objectMapper,
            Environment environment
    ) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("AdminOperationsService configured with PostgresAdminOperationsService.");
            return new PostgresAdminOperationsService(dataSource, objectMapper, environment);
        }
        log.info("AdminOperationsService configured with UnconfiguredAdminOperationsService.");
        return new UnconfiguredAdminOperationsService(environment);
    }
}
