package com.logistics.platform.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.admin.service.AdminQueryService;
import com.logistics.platform.admin.service.PostgresAdminQueryService;
import com.logistics.platform.admin.service.UnconfiguredAdminQueryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Wires {@link AdminQueryService} using {@link ObjectProvider}{@code <DataSource>} at
 * bean-instantiation time — <em>after</em> Spring Boot auto-configuration
 * (including {@code DataSourceAutoConfiguration}) has registered all bean definitions.
 *
 * <p>Previously, using {@code @ConditionalOnBean(DataSource.class)} /
 * {@code @ConditionalOnMissingBean(DataSource.class)} directly on {@code @Service} classes
 * caused premature evaluation before HikariCP's {@code DataSource} bean was registered,
 * permanently selecting {@link UnconfiguredAdminQueryService} even under {@code dev-db}.</p>
 */
@Configuration
public class AdminQueryServiceConfig {

    private static final Logger log = LoggerFactory.getLogger(AdminQueryServiceConfig.class);

    @Bean
    public AdminQueryService adminQueryService(
            ObjectProvider<DataSource> dataSourceProvider,
            ObjectMapper objectMapper
    ) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource != null) {
            log.info("AdminQueryService configured with PostgresAdminQueryService (DataSource bean detected).");
            return new PostgresAdminQueryService(dataSource, objectMapper);
        }
        log.info("AdminQueryService configured with UnconfiguredAdminQueryService (no DataSource bean configured).");
        return new UnconfiguredAdminQueryService();
    }
}
