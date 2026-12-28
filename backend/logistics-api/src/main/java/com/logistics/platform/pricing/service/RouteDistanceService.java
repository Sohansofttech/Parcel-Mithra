package com.logistics.platform.pricing.service;

import java.math.BigDecimal;

/**
 * Resolves driving/two-wheeler route distance and estimated duration between two coordinates.
 */
public interface RouteDistanceService {

    RouteMetrics calculateRoute(
            double pickupLatitude,
            double pickupLongitude,
            double dropLatitude,
            double dropLongitude
    );

    record RouteMetrics(
            BigDecimal distanceKm,
            int durationMin
    ) {
    }
}
