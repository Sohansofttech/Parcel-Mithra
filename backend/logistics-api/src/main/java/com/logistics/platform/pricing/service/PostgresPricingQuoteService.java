package com.logistics.platform.pricing.service;

import com.logistics.platform.common.constants.TwoWheelerCategory;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.pricing.dto.PriceQuoteRequest;
import com.logistics.platform.pricing.dto.PriceQuoteResponse;
import com.logistics.platform.pricing.service.PricingCalculator.FareBreakdownResult;
import com.logistics.platform.pricing.service.PricingCalculator.PricingRuleInputs;
import com.logistics.platform.pricing.service.RouteDistanceService.RouteMetrics;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * PostgreSQL-backed quote generation service aligned with the canonical 35-table schema.
 * Wired by {@link com.logistics.platform.pricing.config.PricingQuoteServiceConfig}
 * whenever a {@link DataSource} bean is present.
 */
public class PostgresPricingQuoteService implements PricingQuoteService {

    private static final double EARTH_RADIUS_KM = 6371.0088;

    private final JdbcTemplate jdbc;
    private final RouteDistanceService routeDistanceService;
    private final PricingCalculator pricingCalculator;

    public PostgresPricingQuoteService(
            DataSource dataSource,
            RouteDistanceService routeDistanceService,
            PricingCalculator pricingCalculator
    ) {
        this(new JdbcTemplate(dataSource), routeDistanceService, pricingCalculator);
    }

    public PostgresPricingQuoteService(
            JdbcTemplate jdbc,
            RouteDistanceService routeDistanceService,
            PricingCalculator pricingCalculator
    ) {
        this.jdbc = jdbc;
        this.routeDistanceService = routeDistanceService;
        this.pricingCalculator = pricingCalculator;
    }

    @Override
    @Transactional
    public PriceQuoteResponse createQuote(PriceQuoteRequest request, UUID authenticatedUserId) {
        if (request.pickupLatitude() != null && request.pickupLongitude() != null
                && request.dropLatitude() != null && request.dropLongitude() != null
                && Double.compare(request.pickupLatitude(), request.dropLatitude()) == 0
                && Double.compare(request.pickupLongitude(), request.dropLongitude()) == 0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "IDENTICAL_COORDINATES",
                    "Pickup and drop coordinates must be different."
            );
        }

        TwoWheelerCategory category = TwoWheelerCategory.requireAllowed(request.vehicleCategory());

        UUID customerId = resolveCustomerProfileId(authenticatedUserId);
        UUID vehicleCategoryId = resolveActiveVehicleCategoryId(category);

        List<ServiceZoneCandidate> activeZones = loadActiveServiceZones();
        ServiceZoneCandidate pickupZone = resolveServiceZone(
                request.pickupLatitude(), request.pickupLongitude(), activeZones, "pickup"
        );
        ServiceZoneCandidate dropZone = resolveServiceZone(
                request.dropLatitude(), request.dropLongitude(), activeZones, "drop"
        );

        requireZoneCoverage(pickupZone.id(), vehicleCategoryId, "pickup");
        if (!dropZone.id().equals(pickupZone.id())) {
            requireZoneCoverage(dropZone.id(), vehicleCategoryId, "drop");
        }

        PricingRuleRow rule = resolvePricingRule(pickupZone.id(), vehicleCategoryId);
        RouteMetrics routeMetrics = routeDistanceService.calculateRoute(
                request.pickupLatitude(),
                request.pickupLongitude(),
                request.dropLatitude(),
                request.dropLongitude()
        );

        FareBreakdownResult fare = pricingCalculator.calculate(
                rule.inputs(),
                routeMetrics.distanceKm(),
                PricingCalculator.INITIAL_SURGE_MULTIPLIER
        );

        PersistedQuoteTimestamps persisted = jdbc.queryForObject(
                "INSERT INTO public.price_quotes (" +
                "customer_id, pricing_rule_id, vehicle_category_id, service_zone_id, " +
                "pickup_latitude, pickup_longitude, drop_latitude, drop_longitude, " +
                "distance_km, duration_min, base_fare_inr, distance_fare_inr, waiting_charge_inr, " +
                "surge_charge_inr, minimum_fare_adjustment_inr, discount_inr, tax_inr, " +
                "estimated_total_inr, surge_multiplier, currency, expires_at" +
                ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW() + INTERVAL '15 minutes') " +
                "RETURNING id, created_at, expires_at",
                (rs, i) -> new PersistedQuoteTimestamps(
                        rs.getObject("id", UUID.class),
                        toInstant(rs.getTimestamp("created_at")),
                        toInstant(rs.getTimestamp("expires_at"))
                ),
                customerId,
                rule.id(),
                vehicleCategoryId,
                pickupZone.id(),
                request.pickupLatitude(),
                request.pickupLongitude(),
                request.dropLatitude(),
                request.dropLongitude(),
                routeMetrics.distanceKm(),
                routeMetrics.durationMin(),
                fare.baseFareInr(),
                fare.distanceFareInr(),
                fare.waitingChargeInr(),
                fare.surgeChargeInr(),
                fare.minimumFareAdjustmentInr(),
                fare.discountInr(),
                fare.taxInr(),
                fare.totalInr(),
                fare.surgeMultiplier(),
                fare.currency()
        );

        return new PriceQuoteResponse(
                persisted.id(),
                rule.id(),
                pickupZone.id(),
                pickupZone.code(),
                category.name(),
                routeMetrics.distanceKm(),
                routeMetrics.durationMin(),
                fare.baseFareInr(),
                fare.distanceFareInr(),
                fare.surgeMultiplier(),
                fare.surgeChargeInr(),
                fare.taxInr(),
                fare.totalInr(),
                fare.currency(),
                persisted.expiresAt(),
                persisted.createdAt()
        );
    }

    private UUID resolveCustomerProfileId(UUID userId) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.customer_profiles WHERE user_id = ?",
                (rs, i) -> rs.getObject("id", UUID.class),
                userId
        );
        if (ids.isEmpty()) {
            throw new ResourceNotFoundException("Customer profile not found for authenticated user.");
        }
        return ids.getFirst();
    }

    private UUID resolveActiveVehicleCategoryId(TwoWheelerCategory category) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM public.vehicle_categories WHERE code = ? AND is_active = TRUE",
                (rs, i) -> rs.getObject("id", UUID.class),
                category.name()
        );
        if (ids.isEmpty()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "VEHICLE_CATEGORY_UNAVAILABLE",
                    "Vehicle category " + category.name() + " is not currently active."
            );
        }
        return ids.getFirst();
    }

    private List<ServiceZoneCandidate> loadActiveServiceZones() {
        return jdbc.query(
                "SELECT id, code, center_latitude, center_longitude, radius_km, (boundary_geojson IS NOT NULL) AS has_boundary " +
                "FROM public.service_zones WHERE is_active = TRUE",
                (rs, i) -> new ServiceZoneCandidate(
                        rs.getObject("id", UUID.class),
                        rs.getString("code"),
                        rs.getDouble("center_latitude"),
                        rs.getDouble("center_longitude"),
                        rs.getBigDecimal("radius_km"),
                        rs.getBoolean("has_boundary")
                )
        );
    }

    private ServiceZoneCandidate resolveServiceZone(
            double latitude,
            double longitude,
            List<ServiceZoneCandidate> activeZones,
            String pointLabel
    ) {
        boolean hasBoundaryOnlyZone = activeZones.stream()
                .anyMatch(z -> z.radiusKm() == null && z.hasBoundary());

        List<MatchedZone> matches = activeZones.stream()
                .filter(z -> z.radiusKm() != null)
                .map(z -> new MatchedZone(z, haversineKm(latitude, longitude, z.centerLatitude(), z.centerLongitude())))
                .filter(m -> BigDecimal.valueOf(m.distanceKm()).compareTo(m.zone().radiusKm()) <= 0)
                .sorted(Comparator
                        .comparing((MatchedZone m) -> m.zone().radiusKm())
                        .thenComparingDouble(MatchedZone::distanceKm))
                .toList();

        if (!matches.isEmpty()) {
            return matches.getFirst().zone();
        }

        if (hasBoundaryOnlyZone) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "SERVICE_ZONE_MATCHING_UNSUPPORTED",
                    "Active boundary-only service zones cannot be evaluated without polygon matching."
            );
        }

        throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "SERVICE_ZONE_UNAVAILABLE",
                "The " + pointLabel + " location is outside all active service zones."
        );
    }

    private void requireZoneCoverage(UUID serviceZoneId, UUID vehicleCategoryId, String pointLabel) {
        List<Boolean> enabledFlags = jdbc.query(
                "SELECT is_enabled FROM public.service_zone_coverage " +
                "WHERE service_zone_id = ? AND vehicle_category_id = ?",
                (rs, i) -> rs.getBoolean("is_enabled"),
                serviceZoneId,
                vehicleCategoryId
        );
        if (enabledFlags.isEmpty() || !Boolean.TRUE.equals(enabledFlags.getFirst())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "CATEGORY_NOT_AVAILABLE_IN_ZONE",
                    "Selected vehicle category is not enabled for the " + pointLabel + " service zone."
            );
        }
    }

    private PricingRuleRow resolvePricingRule(UUID pickupZoneId, UUID vehicleCategoryId) {
        List<PricingRuleRow> rows = jdbc.query(
                "SELECT id, base_fare_inr, base_distance_km, per_km_rate_inr, " +
                "minimum_fare_inr, surge_multiplier_cap, tax_pct " +
                "FROM public.pricing_rules " +
                "WHERE vehicle_category_id = ? " +
                "  AND is_active = TRUE " +
                "  AND effective_from <= NOW() " +
                "  AND (effective_to IS NULL OR effective_to > NOW()) " +
                "  AND (service_zone_id = ? OR service_zone_id IS NULL) " +
                "ORDER BY (service_zone_id IS NOT NULL) DESC, effective_from DESC " +
                "LIMIT 1",
                (rs, i) -> new PricingRuleRow(
                        rs.getObject("id", UUID.class),
                        new PricingRuleInputs(
                                rs.getBigDecimal("base_fare_inr"),
                                rs.getBigDecimal("base_distance_km"),
                                rs.getBigDecimal("per_km_rate_inr"),
                                rs.getBigDecimal("minimum_fare_inr"),
                                rs.getBigDecimal("surge_multiplier_cap"),
                                rs.getBigDecimal("tax_pct")
                        )
                ),
                vehicleCategoryId,
                pickupZoneId
        );
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("No active pricing rule found for the selected service zone and vehicle category.");
        }
        return rows.getFirst();
    }

    private static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(a));
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private record PersistedQuoteTimestamps(UUID id, Instant createdAt, Instant expiresAt) {
    }

    private record ServiceZoneCandidate(
            UUID id,
            String code,
            double centerLatitude,
            double centerLongitude,
            BigDecimal radiusKm,
            boolean hasBoundary
    ) {
    }

    private record MatchedZone(ServiceZoneCandidate zone, double distanceKm) {
    }

    private record PricingRuleRow(UUID id, PricingRuleInputs inputs) {
    }
}
