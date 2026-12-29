package com.logistics.platform.driver.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.DriverEarningEntryDto;
import com.logistics.platform.driver.dto.DriverEarningsSummaryDto;
import com.logistics.platform.driver.dto.DriverPayoutDto;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 */
public class UnconfiguredDriverEarningsService implements DriverEarningsService {

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override
    public DriverEarningsSummaryDto getEarningsSummary(UUID authenticatedUserId, String period, String entryType) {
        throw notConfigured();
    }

    @Override
    public List<DriverEarningEntryDto> listEarnings(UUID authenticatedUserId, String period, String entryType) {
        throw notConfigured();
    }

    @Override
    public List<DriverPayoutDto> listPayouts(UUID authenticatedUserId) {
        throw notConfigured();
    }
}
