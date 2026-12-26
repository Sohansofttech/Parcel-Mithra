package com.logistics.platform.pricing.service;

import com.logistics.platform.common.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Pure fare calculation component aligned with {@code public.pricing_rules}
 * and {@code public.fare_breakdowns} in the canonical schema.
 */
@Component
public class PricingCalculator {

    public static final String DEFAULT_CURRENCY = "INR";
    public static final BigDecimal INITIAL_SURGE_MULTIPLIER = new BigDecimal("1.00");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    public FareBreakdownResult calculate(
            PricingRuleInputs rule,
            BigDecimal distanceKm,
            BigDecimal requestedSurgeMultiplier
    ) {
        Objects.requireNonNull(rule, "Pricing rule inputs must not be null.");
        if (distanceKm == null || distanceKm.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DISTANCE", "Distance must be zero or positive.");
        }

        BigDecimal baseFare = scaleCurrency(requireNonNegative(rule.baseFareInr(), "baseFareInr"));
        BigDecimal baseDistance = requireNonNegative(rule.baseDistanceKm(), "baseDistanceKm");
        BigDecimal perKmRate = requireNonNegative(rule.perKmRateInr(), "perKmRateInr");
        BigDecimal minimumFare = scaleCurrency(requireNonNegative(rule.minimumFareInr(), "minimumFareInr"));
        BigDecimal surgeCap = requireSurgeCap(rule.surgeMultiplierCap());
        BigDecimal taxPct = requireTaxPct(rule.taxPct());

        BigDecimal billableExtraKm = distanceKm.subtract(baseDistance).max(BigDecimal.ZERO);
        BigDecimal distanceFare = scaleCurrency(billableExtraKm.multiply(perKmRate));
        BigDecimal rawFare = baseFare.add(distanceFare);

        BigDecimal effectiveSurge = clampSurge(requestedSurgeMultiplier, surgeCap);
        BigDecimal surgeCharge = scaleCurrency(rawFare.multiply(effectiveSurge.subtract(BigDecimal.ONE)));

        BigDecimal subtotal = rawFare.add(surgeCharge).max(minimumFare);
        BigDecimal minimumFareAdjustment = scaleCurrency(subtotal.subtract(rawFare.add(surgeCharge)).max(BigDecimal.ZERO));
        BigDecimal waitingCharge = scaleCurrency(BigDecimal.ZERO);
        BigDecimal discount = scaleCurrency(BigDecimal.ZERO);
        BigDecimal tax = scaleCurrency(subtotal.multiply(taxPct).divide(ONE_HUNDRED, 6, RoundingMode.HALF_UP));
        BigDecimal total = scaleCurrency(subtotal.add(tax));

        return new FareBreakdownResult(
                baseFare,
                distanceFare,
                waitingCharge,
                effectiveSurge,
                surgeCharge,
                minimumFareAdjustment,
                discount,
                subtotal,
                tax,
                total,
                DEFAULT_CURRENCY
        );
    }

    private static BigDecimal clampSurge(BigDecimal requested, BigDecimal surgeCap) {
        BigDecimal surge = requested != null ? requested : INITIAL_SURGE_MULTIPLIER;
        if (surge.compareTo(BigDecimal.ONE) < 0) {
            surge = BigDecimal.ONE;
        }
        if (surge.compareTo(surgeCap) > 0) {
            surge = surgeCap;
        }
        return surge.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal requireNonNegative(BigDecimal value, String fieldName) {
        if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException(fieldName + " must be non-null and >= 0.");
        }
        return value;
    }

    private static BigDecimal requireSurgeCap(BigDecimal surgeCap) {
        if (surgeCap == null || surgeCap.compareTo(BigDecimal.ONE) < 0 || surgeCap.compareTo(new BigDecimal("5.00")) > 0) {
            throw new IllegalArgumentException("surgeMultiplierCap must be between 1.00 and 5.00.");
        }
        return surgeCap;
    }

    private static BigDecimal requireTaxPct(BigDecimal taxPct) {
        if (taxPct == null || taxPct.compareTo(BigDecimal.ZERO) < 0 || taxPct.compareTo(new BigDecimal("50.00")) > 0) {
            throw new IllegalArgumentException("taxPct must be between 0 and 50.");
        }
        return taxPct;
    }

    private static BigDecimal scaleCurrency(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    public record PricingRuleInputs(
            BigDecimal baseFareInr,
            BigDecimal baseDistanceKm,
            BigDecimal perKmRateInr,
            BigDecimal minimumFareInr,
            BigDecimal surgeMultiplierCap,
            BigDecimal taxPct
    ) {
    }

    public record FareBreakdownResult(
            BigDecimal baseFareInr,
            BigDecimal distanceFareInr,
            BigDecimal waitingChargeInr,
            BigDecimal surgeMultiplier,
            BigDecimal surgeChargeInr,
            BigDecimal minimumFareAdjustmentInr,
            BigDecimal discountInr,
            BigDecimal subtotalInr,
            BigDecimal taxInr,
            BigDecimal totalInr,
            String currency
    ) {
    }
}
