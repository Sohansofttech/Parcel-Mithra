package com.logistics.platform.driver.service;

import com.logistics.platform.driver.dto.DeclineOfferRequest;
import com.logistics.platform.driver.dto.DriverActiveTripDto;
import com.logistics.platform.driver.dto.DriverOfferDto;

import java.util.List;
import java.util.UUID;

/**
 * Driver job offer listing, inspection, atomic accept, and decline service.
 */
public interface DriverOfferService {

    List<DriverOfferDto> listOffers(UUID authenticatedUserId, String statusFilter);

    DriverOfferDto getOffer(UUID authenticatedUserId, UUID jobId);

    DriverActiveTripDto acceptOffer(UUID authenticatedUserId, UUID jobId);

    DriverOfferDto declineOffer(UUID authenticatedUserId, UUID jobId, DeclineOfferRequest request);
}
