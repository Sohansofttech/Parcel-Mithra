package com.logistics.platform.driver.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.ApplyDriverRequest;
import com.logistics.platform.driver.dto.DriverPortalProfileResponse;
import com.logistics.platform.driver.dto.DriverReviewDto;
import com.logistics.platform.driver.dto.UpdateBankDetailsRequest;
import com.logistics.platform.driver.dto.UpdateDriverPortalAvailabilityRequest;
import com.logistics.platform.driver.dto.UpdateDriverPortalProfileRequest;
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
    public DriverPortalProfileResponse applyAsDriver(UUID authenticatedUserId, ApplyDriverRequest request) {
        throw notConfigured();
    }

    @Override
    public DriverPortalProfileResponse getProfile(UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public DriverPortalProfileResponse updateProfile(UUID authenticatedUserId, UpdateDriverPortalProfileRequest request) {
        throw notConfigured();
    }

    @Override
    public DriverPortalProfileResponse updateAvailability(UUID authenticatedUserId, UpdateDriverPortalAvailabilityRequest request) {
        throw notConfigured();
    }

    @Override
    public DriverPortalProfileResponse updateServiceAreas(UUID authenticatedUserId, UpdateServiceAreasRequest request) {
        throw notConfigured();
    }

    @Override
    public DriverPortalProfileResponse updateBankDetails(UUID authenticatedUserId, UpdateBankDetailsRequest request) {
        throw notConfigured();
    }

    @Override
    public List<DriverReviewDto> getReviews(UUID authenticatedUserId) {
        throw notConfigured();
    }
}
