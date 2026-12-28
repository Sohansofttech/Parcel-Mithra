package com.logistics.platform.pricing.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.pricing.dto.PriceQuoteRequest;
import com.logistics.platform.pricing.dto.PriceQuoteResponse;
import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 * Always fails honestly with HTTP 503 instead of fabricating quote persistence.
 */
public class UnconfiguredPricingQuoteService implements PricingQuoteService {

    @Override
    public PriceQuoteResponse createQuote(PriceQuoteRequest request, UUID authenticatedUserId) {
        throw new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }
}
