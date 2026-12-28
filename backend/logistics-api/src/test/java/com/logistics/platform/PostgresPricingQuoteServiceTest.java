package com.logistics.platform;

import com.logistics.platform.common.constants.TwoWheelerCategory;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.pricing.dto.PriceQuoteRequest;
import com.logistics.platform.pricing.dto.PriceQuoteResponse;
import com.logistics.platform.pricing.service.PostgresPricingQuoteService;
import com.logistics.platform.pricing.service.PricingCalculator;
import com.logistics.platform.pricing.service.RouteDistanceService;
import com.logistics.platform.pricing.service.RouteDistanceService.RouteMetrics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PostgresPricingQuoteServiceTest {

    private static final Instant DB_CREATED_AT = Instant.parse("2026-12-26T07:00:00Z");
    private static final Instant DB_EXPIRES_AT = Instant.parse("2026-12-26T07:15:00Z");

    private JdbcTemplate jdbc;
    private RouteDistanceService routeDistanceService;
    private PostgresPricingQuoteService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID customerProfileId = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();
    private final UUID pickupZoneId = UUID.randomUUID();
    private final UUID dropZoneId = UUID.randomUUID();
    private final UUID ruleId = UUID.randomUUID();
    private final UUID globalRuleId = UUID.randomUUID();
    private final UUID quoteId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        routeDistanceService = mock(RouteDistanceService.class);
        service = new PostgresPricingQuoteService(
                jdbc,
                routeDistanceService,
                new PricingCalculator()
        );
    }

    private PriceQuoteRequest validRequest() {
        return new PriceQuoteRequest(12.9716, 77.5946, 12.9352, 77.6245, "SCOOTER");
    }

    @Test
    void rejectsIdenticalCoordinatesBeforeDatabaseOrMapsCalls() {
        PriceQuoteRequest identical = new PriceQuoteRequest(12.9716, 77.5946, 12.9716, 77.5946, "SCOOTER");

        ApiException ex = assertThrows(ApiException.class, () -> service.createQuote(identical, userId));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("IDENTICAL_COORDINATES", ex.getErrorCode());
        verifyNoInteractions(jdbc, routeDistanceService);
    }

    @Test
    void rejectsUnsupportedVehicleCategoryBeforeDatabaseCalls() {
        PriceQuoteRequest badRequest = new PriceQuoteRequest(12.97, 77.59, 12.93, 77.62, "MINI_TRUCK_7FT");

        ApiException ex = assertThrows(ApiException.class, () -> service.createQuote(badRequest, userId));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals(TwoWheelerCategory.ERROR_CODE, ex.getErrorCode());
        verifyNoInteractions(jdbc, routeDistanceService);
    }

    @Test
    void throwsNotFoundWhenCustomerProfileMissing() {
        when(jdbc.query(contains("FROM public.customer_profiles"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of());

        assertThrows(ResourceNotFoundException.class, () -> service.createQuote(validRequest(), userId));
        verifyNoInteractions(routeDistanceService);
    }

    @Test
    void throwsBadRequestWhenVehicleCategoryInactiveOrMissingInDb() {
        stubCustomerProfile();
        when(jdbc.query(contains("FROM public.vehicle_categories"), anyRowMapper(), eq("SCOOTER")))
                .thenReturn(List.of());

        ApiException ex = assertThrows(ApiException.class, () -> service.createQuote(validRequest(), userId));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("VEHICLE_CATEGORY_UNAVAILABLE", ex.getErrorCode());
        verifyNoInteractions(routeDistanceService);
    }

    @Test
    void throwsBadRequestWhenLocationOutsideAllActiveRadiusZones() throws Exception {
        stubCustomerProfile();
        stubVehicleCategory();
        stubZones(List.of(mockZoneRs(pickupZoneId, "BLR_NORTH", 13.1000, 77.6000, new BigDecimal("3.00"), false)));

        ApiException ex = assertThrows(ApiException.class, () -> service.createQuote(validRequest(), userId));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("SERVICE_ZONE_UNAVAILABLE", ex.getErrorCode());
        verifyNoInteractions(routeDistanceService);
    }

    @Test
    void throwsServiceUnavailableWhenActiveBoundaryOnlyZoneCannotBeEvaluated() throws Exception {
        stubCustomerProfile();
        stubVehicleCategory();
        stubZones(List.of(mockZoneRs(pickupZoneId, "BLR_POLYGON", 12.9716, 77.5946, null, true)));

        ApiException ex = assertThrows(ApiException.class, () -> service.createQuote(validRequest(), userId));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertEquals("SERVICE_ZONE_MATCHING_UNSUPPORTED", ex.getErrorCode());
        verifyNoInteractions(routeDistanceService);
    }

    @Test
    void throwsBadRequestWhenDropZoneCoverageIsDisabled() throws Exception {
        stubCustomerProfile();
        stubVehicleCategory();
        stubZones(List.of(
                mockZoneRs(pickupZoneId, "BLR_CENTRAL", 12.9716, 77.5946, new BigDecimal("3.00"), false),
                mockZoneRs(dropZoneId, "BLR_SOUTH", 12.9352, 77.6245, new BigDecimal("3.00"), false)
        ));
        when(jdbc.query(contains("FROM public.service_zone_coverage"), anyRowMapper(), eq(pickupZoneId), eq(categoryId)))
                .thenReturn(List.of(true));
        when(jdbc.query(contains("FROM public.service_zone_coverage"), anyRowMapper(), eq(dropZoneId), eq(categoryId)))
                .thenReturn(List.of(false));

        ApiException ex = assertThrows(ApiException.class, () -> service.createQuote(validRequest(), userId));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("CATEGORY_NOT_AVAILABLE_IN_ZONE", ex.getErrorCode());
        verifyNoInteractions(routeDistanceService);
    }

    @Test
    void throwsBadRequestWhenCoverageRowMissing() throws Exception {
        stubCustomerProfile();
        stubVehicleCategory();
        stubZones(List.of(mockZoneRs(pickupZoneId, "BLR_CENTRAL", 12.9716, 77.5946, new BigDecimal("10.00"), false)));
        when(jdbc.query(contains("FROM public.service_zone_coverage"), anyRowMapper(), eq(pickupZoneId), eq(categoryId)))
                .thenReturn(List.of());

        ApiException ex = assertThrows(ApiException.class, () -> service.createQuote(validRequest(), userId));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("CATEGORY_NOT_AVAILABLE_IN_ZONE", ex.getErrorCode());
        verifyNoInteractions(routeDistanceService);
    }

    @Test
    void throwsNotFoundWhenNoApplicablePricingRuleExists() throws Exception {
        stubCustomerProfile();
        stubVehicleCategory();
        stubZones(List.of(mockZoneRs(pickupZoneId, "BLR_CENTRAL", 12.9716, 77.5946, new BigDecimal("10.00"), false)));
        stubCoverage(pickupZoneId, true);
        when(jdbc.query(contains("FROM public.pricing_rules"), anyRowMapper(), eq(categoryId), eq(pickupZoneId)))
                .thenReturn(List.of());

        assertThrows(ResourceNotFoundException.class, () -> service.createQuote(validRequest(), userId));
        verifyNoInteractions(routeDistanceService);
    }

    @Test
    void propagatesGoogleMapsFailure() throws Exception {
        stubCustomerProfile();
        stubVehicleCategory();
        stubZones(List.of(mockZoneRs(pickupZoneId, "BLR_CENTRAL", 12.9716, 77.5946, new BigDecimal("10.00"), false)));
        stubCoverage(pickupZoneId, true);
        stubPricingRule(ruleId, new BigDecimal("12.00"));
        when(routeDistanceService.calculateRoute(12.9716, 77.5946, 12.9352, 77.6245))
                .thenThrow(new ApiException(HttpStatus.GATEWAY_TIMEOUT, "ROUTE_SERVICE_TIMEOUT", "Timed out"));

        ApiException ex = assertThrows(ApiException.class, () -> service.createQuote(validRequest(), userId));

        assertEquals(HttpStatus.GATEWAY_TIMEOUT, ex.getStatus());
        assertEquals("ROUTE_SERVICE_TIMEOUT", ex.getErrorCode());
    }

    @Test
    void createsPersistedQuoteAcrossZonesWithRuleTaxPctAndExact15MinuteExpiry() throws Exception {
        stubCustomerProfile();
        stubVehicleCategory();
        stubZones(List.of(
                mockZoneRs(pickupZoneId, "BLR_CENTRAL", 12.9716, 77.5946, new BigDecimal("3.00"), false),
                mockZoneRs(dropZoneId, "BLR_SOUTH", 12.9352, 77.6245, new BigDecimal("3.00"), false)
        ));
        stubCoverage(pickupZoneId, true);
        stubCoverage(dropZoneId, true);
        // Rule uses 12.00% tax (proving tax_pct is read from rule, not hardcoded 18%)
        // baseFare=30.00, baseDistance=2.00, perKm=10.00, minFare=45.00, surgeCap=1.50, taxPct=12.00
        // distance=3.00km -> raw = 30 + 10 = 40.00 -> minFare floor = 45.00 -> tax = 45*12% = 5.40 -> total = 50.40
        stubPricingRule(ruleId, new BigDecimal("12.00"));
        when(routeDistanceService.calculateRoute(12.9716, 77.5946, 12.9352, 77.6245))
                .thenReturn(new RouteMetrics(new BigDecimal("3.00"), 14));

        stubInsertQuote(
                ruleId,
                new BigDecimal("3.00"),
                14,
                new BigDecimal("30.00"),
                new BigDecimal("10.00"),
                new BigDecimal("0.00"),
                new BigDecimal("5.00"),
                new BigDecimal("5.40"),
                new BigDecimal("50.40")
        );

        PriceQuoteResponse response = service.createQuote(validRequest(), userId);

        assertEquals(quoteId, response.quoteId());
        assertEquals(ruleId, response.pricingRuleId());
        assertEquals(pickupZoneId, response.serviceZoneId());
        assertEquals("BLR_CENTRAL", response.serviceZoneCode());
        assertEquals("SCOOTER", response.vehicleCategory());
        assertEquals(new BigDecimal("3.00"), response.distanceKm());
        assertEquals(14, response.durationMin());
        assertEquals(new BigDecimal("30.00"), response.baseFareInr());
        assertEquals(new BigDecimal("10.00"), response.distanceFareInr());
        assertEquals(new BigDecimal("1.00"), response.surgeMultiplier());
        assertEquals(new BigDecimal("0.00"), response.surgeChargeInr());
        assertEquals(new BigDecimal("5.40"), response.taxInr());
        assertEquals(new BigDecimal("50.40"), response.estimatedTotalInr());
        assertEquals("INR", response.currency());
        assertEquals(DB_CREATED_AT, response.createdAt());
        assertEquals(DB_EXPIRES_AT, response.expiresAt());
    }

    @Test
    void selectsGlobalPricingRuleWhenNoZoneSpecificRuleExists() throws Exception {
        stubCustomerProfile();
        stubVehicleCategory();
        stubZones(List.of(mockZoneRs(pickupZoneId, "BLR_CENTRAL", 12.9716, 77.5946, new BigDecimal("10.00"), false)));
        stubCoverage(pickupZoneId, true);
        stubPricingRule(globalRuleId, new BigDecimal("18.00"));
        when(routeDistanceService.calculateRoute(12.9716, 77.5946, 12.9352, 77.6245))
                .thenReturn(new RouteMetrics(new BigDecimal("3.00"), 14));

        stubInsertQuote(
                globalRuleId,
                new BigDecimal("3.00"),
                14,
                new BigDecimal("30.00"),
                new BigDecimal("10.00"),
                new BigDecimal("0.00"),
                new BigDecimal("5.00"),
                new BigDecimal("8.10"),
                new BigDecimal("53.10")
        );

        PriceQuoteResponse response = service.createQuote(validRequest(), userId);

        assertEquals(globalRuleId, response.pricingRuleId());
        assertEquals(new BigDecimal("8.10"), response.taxInr());
        assertEquals(new BigDecimal("53.10"), response.estimatedTotalInr());
        assertEquals(DB_CREATED_AT, response.createdAt());
        assertEquals(DB_EXPIRES_AT, response.expiresAt());
    }

    private void stubCustomerProfile() {
        when(jdbc.query(contains("FROM public.customer_profiles"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(customerProfileId));
    }

    private void stubVehicleCategory() {
        when(jdbc.query(contains("FROM public.vehicle_categories"), anyRowMapper(), eq("SCOOTER")))
                .thenReturn(List.of(categoryId));
    }

    private void stubZones(List<ResultSet> zoneResultSets) {
        when(jdbc.query(contains("FROM public.service_zones"), anyRowMapper()))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    List<Object> mapped = new java.util.ArrayList<>();
                    for (int idx = 0; idx < zoneResultSets.size(); idx++) {
                        mapped.add(mapper.mapRow(zoneResultSets.get(idx), idx));
                    }
                    return mapped;
                });
    }

    private void stubCoverage(UUID zoneId, boolean enabled) {
        when(jdbc.query(contains("FROM public.service_zone_coverage"), anyRowMapper(), eq(zoneId), eq(categoryId)))
                .thenReturn(List.of(enabled));
    }

    private void stubPricingRule(UUID selectedRuleId, BigDecimal taxPct) {
        when(jdbc.query(
                contains("ORDER BY (service_zone_id IS NOT NULL) DESC, effective_from DESC"),
                anyRowMapper(),
                eq(categoryId),
                eq(pickupZoneId)
        )).thenAnswer(inv -> {
            RowMapper<?> mapper = inv.getArgument(1);
            ResultSet rs = mock(ResultSet.class);
            when(rs.getObject("id", UUID.class)).thenReturn(selectedRuleId);
            when(rs.getBigDecimal("base_fare_inr")).thenReturn(new BigDecimal("30.00"));
            when(rs.getBigDecimal("base_distance_km")).thenReturn(new BigDecimal("2.00"));
            when(rs.getBigDecimal("per_km_rate_inr")).thenReturn(new BigDecimal("10.00"));
            when(rs.getBigDecimal("minimum_fare_inr")).thenReturn(new BigDecimal("45.00"));
            when(rs.getBigDecimal("surge_multiplier_cap")).thenReturn(new BigDecimal("1.50"));
            when(rs.getBigDecimal("tax_pct")).thenReturn(taxPct);
            return List.of(mapper.mapRow(rs, 0));
        });
    }

    private void stubInsertQuote(
            UUID expectedRuleId,
            BigDecimal distanceKm,
            int durationMin,
            BigDecimal baseFareInr,
            BigDecimal distanceFareInr,
            BigDecimal surgeChargeInr,
            BigDecimal minFareAdjustmentInr,
            BigDecimal taxInr,
            BigDecimal totalInr
    ) {
        when(jdbc.queryForObject(
                contains("NOW() + INTERVAL '15 minutes'"),
                anyRowMapper(),
                eq(customerProfileId),
                eq(expectedRuleId),
                eq(categoryId),
                eq(pickupZoneId),
                eq(12.9716),
                eq(77.5946),
                eq(12.9352),
                eq(77.6245),
                eq(distanceKm),
                eq(durationMin),
                eq(baseFareInr),
                eq(distanceFareInr),
                eq(new BigDecimal("0.00")),
                eq(surgeChargeInr),
                eq(minFareAdjustmentInr),
                eq(new BigDecimal("0.00")),
                eq(taxInr),
                eq(totalInr),
                eq(new BigDecimal("1.00")),
                eq("INR")
        )).thenAnswer(inv -> {
            RowMapper<?> mapper = inv.getArgument(1);
            ResultSet rs = mock(ResultSet.class);
            when(rs.getObject("id", UUID.class)).thenReturn(quoteId);
            when(rs.getTimestamp("created_at")).thenReturn(Timestamp.from(DB_CREATED_AT));
            when(rs.getTimestamp("expires_at")).thenReturn(Timestamp.from(DB_EXPIRES_AT));
            return mapper.mapRow(rs, 0);
        });
    }

    private ResultSet mockZoneRs(UUID id, String code, double lat, double lng, BigDecimal radiusKm, boolean hasBoundary) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getObject("id", UUID.class)).thenReturn(id);
        when(rs.getString("code")).thenReturn(code);
        when(rs.getDouble("center_latitude")).thenReturn(lat);
        when(rs.getDouble("center_longitude")).thenReturn(lng);
        when(rs.getBigDecimal("radius_km")).thenReturn(radiusKm);
        when(rs.getBoolean("has_boundary")).thenReturn(hasBoundary);
        return rs;
    }

    @SuppressWarnings("unchecked")
    private <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }
}
