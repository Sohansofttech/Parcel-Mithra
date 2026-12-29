package com.logistics.platform.driver.service;

import com.logistics.platform.driver.dto.DriverProfileResponse;
import com.logistics.platform.driver.dto.DriverReviewDto;
import com.logistics.platform.driver.dto.UpdateBankDetailsRequest;
import com.logistics.platform.driver.dto.UpdateDriverAvailabilityRequest;
import com.logistics.platform.driver.dto.UpdateDriverProfileRequest;
import com.logistics.platform.driver.dto.UpdateServiceAreasRequest;

import java.util.List;
import java.util.UUID;

/**
 * Driver partner profile, duty availability, service-area, bank-details, and review service.
 */
public interface DriverProfileService {

    DriverProfileResponse getProfile(UUID authenticatedUserId);

    DriverProfileResponse updateProfile(UUID authenticatedUserId, UpdateDriverProfileRequest request);

    DriverProfileResponse updateAvailability(UUID authenticatedUserId, UpdateDriverAvailabilityRequest request);

    DriverProfileResponse updateServiceAreas(UUID authenticatedUserId, UpdateServiceAreasRequest request);

    DriverProfileResponse updateBankDetails(UUID authenticatedUserId, UpdateBankDetailsRequest request);

    List<DriverReviewDto> getReviews(UUID authenticatedUserId);
}
