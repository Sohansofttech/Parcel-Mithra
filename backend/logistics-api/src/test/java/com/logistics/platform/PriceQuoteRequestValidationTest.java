package com.logistics.platform;

import com.logistics.platform.pricing.dto.PriceQuoteRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceQuoteRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void acceptsValidBengaluruCoordinatesAndCategory() {
        PriceQuoteRequest request = new PriceQuoteRequest(12.9716, 77.5946, 12.9352, 77.6245, "SCOOTER");
        Set<ConstraintViolation<PriceQuoteRequest>> violations = validator.validate(request);
        assertTrue(violations.isEmpty());
    }

    @Test
    void rejectsNullCoordinatesAndBlankVehicleCategory() {
        PriceQuoteRequest request = new PriceQuoteRequest(null, 77.5946, 12.9352, null, "   ");
        Set<ConstraintViolation<PriceQuoteRequest>> violations = validator.validate(request);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("pickupLatitude")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("dropLongitude")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("vehicleCategory")));
    }

    @Test
    void rejectsOutOfRangeLatitudesAndLongitudes() {
        PriceQuoteRequest invalidPickupLat = new PriceQuoteRequest(90.01, 77.59, 12.93, 77.62, "MOTORCYCLE");
        PriceQuoteRequest invalidDropLat = new PriceQuoteRequest(12.97, 77.59, -90.01, 77.62, "MOTORCYCLE");
        PriceQuoteRequest invalidPickupLng = new PriceQuoteRequest(12.97, -180.01, 12.93, 77.62, "MOTORCYCLE");
        PriceQuoteRequest invalidDropLng = new PriceQuoteRequest(12.97, 77.59, 12.93, 180.01, "MOTORCYCLE");

        assertFalse(validator.validate(invalidPickupLat).isEmpty());
        assertFalse(validator.validate(invalidDropLat).isEmpty());
        assertFalse(validator.validate(invalidPickupLng).isEmpty());
        assertFalse(validator.validate(invalidDropLng).isEmpty());
    }

    @Test
    void rejectsIdenticalPickupAndDropCoordinates() {
        PriceQuoteRequest identical = new PriceQuoteRequest(12.9716, 77.5946, 12.9716, 77.5946, "SCOOTER");
        Set<ConstraintViolation<PriceQuoteRequest>> violations = validator.validate(identical);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getMessage().contains("different")));
    }

    @Test
    void acceptsValidCoordinatesWhenIndividualLatOrLngEqualsZero() {
        PriceQuoteRequest zeroPickupLat = new PriceQuoteRequest(0.0, 77.5946, 12.9352, 77.6245, "MOTORCYCLE");
        PriceQuoteRequest zeroDropLng = new PriceQuoteRequest(12.9716, 77.5946, 12.9352, 0.0, "MOTORCYCLE");

        assertTrue(validator.validate(zeroPickupLat).isEmpty());
        assertTrue(validator.validate(zeroDropLng).isEmpty());
    }
}
