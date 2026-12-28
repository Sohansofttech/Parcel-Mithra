package com.logistics.platform;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.pricing.service.PricingCalculator;
import com.logistics.platform.pricing.service.PricingCalculator.FareBreakdownResult;
import com.logistics.platform.pricing.service.PricingCalculator.PricingRuleInputs;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PricingCalculatorTest {

    private final PricingCalculator calculator = new PricingCalculator();

    private static PricingRuleInputs standardRule() {
        return new PricingRuleInputs(
                new BigDecimal("35.00"),   // baseFareInr
                new BigDecimal("2.00"),    // baseDistanceKm
                new BigDecimal("12.50"),   // perKmRateInr
                new BigDecimal("40.00"),   // minimumFareInr
                new BigDecimal("1.50"),    // surgeMultiplierCap
                new BigDecimal("18.00")    // taxPct
        );
    }

    @Test
    void calculatesBaseFareOnlyWhenWithinBaseDistanceAndAppliesMinimumFareFloor() {
        FareBreakdownResult result = calculator.calculate(
                standardRule(),
                new BigDecimal("1.50"),
                PricingCalculator.INITIAL_SURGE_MULTIPLIER
        );

        // baseFare=35.00, distanceFare=0.00 -> raw=35.00, minimumFare floor=40.00, tax=40.00*18%=7.20, total=47.20
        assertEquals(new BigDecimal("35.00"), result.baseFareInr());
        assertEquals(new BigDecimal("0.00"), result.distanceFareInr());
        assertEquals(new BigDecimal("0.00"), result.waitingChargeInr());
        assertEquals(new BigDecimal("1.00"), result.surgeMultiplier());
        assertEquals(new BigDecimal("0.00"), result.surgeChargeInr());
        assertEquals(new BigDecimal("5.00"), result.minimumFareAdjustmentInr());
        assertEquals(new BigDecimal("0.00"), result.discountInr());
        assertEquals(new BigDecimal("40.00"), result.subtotalInr());
        assertEquals(new BigDecimal("7.20"), result.taxInr());
        assertEquals(new BigDecimal("47.20"), result.totalInr());
        assertEquals("INR", result.currency());
        assertReconciles(result);
    }

    @Test
    void calculatesExtraDistanceFareAndHalfUpTaxRounding() {
        FareBreakdownResult result = calculator.calculate(
                standardRule(),
                new BigDecimal("5.33"),
                null
        );

        // extraKm = 3.33, distanceFare = 3.33 * 12.50 = 41.625 -> 41.63 (HALF_UP)
        // subtotal = 35.00 + 41.63 = 76.63
        // tax = 76.63 * 0.18 = 13.7934 -> 13.79
        // total = 90.42
        assertEquals(new BigDecimal("35.00"), result.baseFareInr());
        assertEquals(new BigDecimal("41.63"), result.distanceFareInr());
        assertEquals(new BigDecimal("0.00"), result.waitingChargeInr());
        assertEquals(new BigDecimal("1.00"), result.surgeMultiplier());
        assertEquals(new BigDecimal("0.00"), result.minimumFareAdjustmentInr());
        assertEquals(new BigDecimal("0.00"), result.discountInr());
        assertEquals(new BigDecimal("76.63"), result.subtotalInr());
        assertEquals(new BigDecimal("13.79"), result.taxInr());
        assertEquals(new BigDecimal("90.42"), result.totalInr());
        assertReconciles(result);
    }

    @Test
    void clampsSurgeMultiplierToConfiguredCap() {
        FareBreakdownResult result = calculator.calculate(
                standardRule(),
                new BigDecimal("4.00"),
                new BigDecimal("2.25")
        );

        // rawFare = 35.00 + (2.00 * 12.50) = 60.00
        // surge clamped to 1.50 -> surgeCharge = 60.00 * 0.50 = 30.00
        // subtotal = 90.00, tax = 16.20, total = 106.20
        assertEquals(new BigDecimal("1.50"), result.surgeMultiplier());
        assertEquals(new BigDecimal("30.00"), result.surgeChargeInr());
        assertEquals(new BigDecimal("0.00"), result.minimumFareAdjustmentInr());
        assertEquals(new BigDecimal("90.00"), result.subtotalInr());
        assertEquals(new BigDecimal("16.20"), result.taxInr());
        assertEquals(new BigDecimal("106.20"), result.totalInr());
        assertReconciles(result);
    }

    private static void assertReconciles(FareBreakdownResult r) {
        BigDecimal sum = r.baseFareInr()
                .add(r.distanceFareInr())
                .add(r.waitingChargeInr())
                .add(r.surgeChargeInr())
                .add(r.minimumFareAdjustmentInr())
                .subtract(r.discountInr())
                .add(r.taxInr());
        assertEquals(r.totalInr(), sum);
    }

    @Test
    void rejectsNegativeDistance() {
        ApiException ex = assertThrows(ApiException.class, () ->
                calculator.calculate(standardRule(), new BigDecimal("-0.01"), BigDecimal.ONE));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("INVALID_DISTANCE", ex.getErrorCode());
    }
}
