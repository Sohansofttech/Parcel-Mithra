package com.logistics.platform.driver.service;

import com.logistics.platform.driver.dto.ApplyDriverRequest;
import com.logistics.platform.driver.dto.DriverPortalProfileResponse;
import com.logistics.platform.driver.dto.DriverReviewDto;
import com.logistics.platform.driver.dto.UpdateBankDetailsRequest;
import com.logistics.platform.driver.dto.UpdateDriverPortalAvailabilityRequest;
import com.logistics.platform.driver.dto.UpdateDriverPortalProfileRequest;
import com.logistics.platform.driver.dto.UpdateServiceAreasRequest;

import java.util.List;
import java.util.UUID;

/**
 * Driver partner profile, duty availability, service-area, bank-details, and review service.
 */
public interface DriverProfileService {

    DriverPortalProfileResponse applyAsDriver(UUID authenticatedUserId, ApplyDriverRequest request);

    DriverPortalProfileResponse getProfile(UUID authenticatedUserId);

    DriverPortalProfileResponse updateProfile(UUID authenticatedUserId, UpdateDriverPortalProfileRequest request);

    DriverPortalProfileResponse updateAvailability(UUID authenticatedUserId, UpdateDriverPortalAvailabilityRequest request);

    DriverPortalProfileResponse updateServiceAreas(UUID authenticatedUserId, UpdateServiceAreasRequest request);

    DriverPortalProfileResponse updateBankDetails(UUID authenticatedUserId, UpdateBankDetailsRequest request);

    List<DriverReviewDto> getReviews(UUID authenticatedUserId);
}
