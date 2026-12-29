package com.logistics.platform.driver.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.DriverProfileResponse;
import com.logistics.platform.driver.dto.DriverReviewDto;
import com.logistics.platform.driver.dto.UpdateBankDetailsRequest;
import com.logistics.platform.driver.dto.UpdateDriverAvailabilityRequest;
import com.logistics.platform.driver.dto.UpdateDriverProfileRequest;
import com.logistics.platform.driver.dto.UpdateServiceAreasRequest;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 */
public class UnconfiguredDriverProfileService implements DriverProfileService {

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override
    public DriverProfileResponse getProfile(UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public DriverProfileResponse updateProfile(UUID authenticatedUserId, UpdateDriverProfileRequest request) {
        throw notConfigured();
    }

    @Override
    public DriverProfileResponse updateAvailability(UUID authenticatedUserId, UpdateDriverAvailabilityRequest request) {
        throw notConfigured();
    }

    @Override
    public DriverProfileResponse updateServiceAreas(UUID authenticatedUserId, UpdateServiceAreasRequest request) {
        throw notConfigured();
    }

    @Override
    public DriverProfileResponse updateBankDetails(UUID authenticatedUserId, UpdateBankDetailsRequest request) {
        throw notConfigured();
    }

    @Override
    public List<DriverReviewDto> getReviews(UUID authenticatedUserId) {
        throw notConfigured();
    }
}
