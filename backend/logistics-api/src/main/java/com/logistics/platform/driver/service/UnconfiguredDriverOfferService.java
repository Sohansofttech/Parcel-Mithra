package com.logistics.platform.driver.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.DeclineOfferRequest;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverOfferDto;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 */
public class UnconfiguredDriverOfferService implements DriverOfferService {

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override
    public List<DriverOfferDto> listOffers(UUID authenticatedUserId, String statusFilter) {
        throw notConfigured();
    }

    @Override
    public DriverOfferDto getOffer(UUID authenticatedUserId, UUID jobId) {
        throw notConfigured();
    }

    @Override
    public DriverActiveTripDto acceptOffer(UUID authenticatedUserId, UUID jobId) {
        throw notConfigured();
    }

    @Override
    public DriverOfferDto declineOffer(UUID authenticatedUserId, UUID jobId, DeclineOfferRequest request) {
        throw notConfigured();
    }
}
