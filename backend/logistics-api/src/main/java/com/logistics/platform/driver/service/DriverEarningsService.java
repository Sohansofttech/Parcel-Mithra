package com.logistics.platform.driver.service;

import com.logistics.platform.driver.dto.DriverEarningEntryDto;
import com.logistics.platform.driver.dto.DriverEarningsSummaryDto;
import com.logistics.platform.driver.dto.DriverPayoutDto;

import java.util.List;
import java.util.UUID;

/**
 * Driver earnings ledger, summary aggregation, and bank payout history service.
 */
public interface DriverEarningsService {

    DriverEarningsSummaryDto getEarningsSummary(UUID authenticatedUserId, String period, String entryType);

    List<DriverEarningEntryDto> listEarnings(UUID authenticatedUserId, String period, String entryType);

    List<DriverPayoutDto> listPayouts(UUID authenticatedUserId);
}
