package com.logistics.platform.driver.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.DriverNotificationDto;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 */
public class UnconfiguredDriverNotificationService implements DriverNotificationService {

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override
    public List<DriverNotificationDto> listNotifications(UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public DriverNotificationDto markAsRead(UUID authenticatedUserId, UUID notificationId) {
        throw notConfigured();
    }
}
