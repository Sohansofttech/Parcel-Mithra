package com.logistics.platform.pricing.service;

import com.logistics.platform.pricing.dto.PriceQuoteRequest;
import com.logistics.platform.pricing.dto.PriceQuoteResponse;

import java.util.UUID;

/**
 * Service for generating and persisting customer delivery price quotes.
 */
public interface PricingQuoteService {

    PriceQuoteResponse createQuote(PriceQuoteRequest request, UUID authenticatedUserId);
}
