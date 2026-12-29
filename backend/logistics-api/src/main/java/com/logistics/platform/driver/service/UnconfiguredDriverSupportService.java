package com.logistics.platform.driver.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.CreateSupportTicketRequest;
import com.logistics.platform.driver.dto.DriverSupportTicketDto;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 */
public class UnconfiguredDriverSupportService implements DriverSupportService {

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override
    public List<DriverSupportTicketDto> listTickets(UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public DriverSupportTicketDto createTicket(UUID authenticatedUserId, CreateSupportTicketRequest request) {
        throw notConfigured();
    }
}
