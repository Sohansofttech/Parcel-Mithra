package com.logistics.platform;

import com.logistics.platform.booking.dto.BookingStopRequest;
import com.logistics.platform.booking.dto.CreateBookingRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreateBookingRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    private static BookingStopRequest pickup() {
        return new BookingStopRequest("MG Road, Bengaluru", "Near Metro", "Asha", "+919900001111", 12.9716, 77.5946, null);
    }

    private static BookingStopRequest drop() {
        return new BookingStopRequest("Koramangala, Bengaluru", null, "Ravi", "+919900002222", 12.9352, 77.6245, null);
    }

    @Test
    void acceptsValidRequestAtMaxTwoWheelerPayload() {
        CreateBookingRequest request = new CreateBookingRequest(
                UUID.randomUUID(),
                pickup(),
                drop(),
                "Electronics parcel",
                new BigDecimal("50.00"),
                Instant.now().plusSeconds(3600),
                "idem-key-1"
        );
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void rejectsWeightAbove50Kg() {
        CreateBookingRequest request = new CreateBookingRequest(
                UUID.randomUUID(),
                pickup(),
                drop(),
                "Heavy parcel",
                new BigDecimal("50.01"),
                null,
                "idem-key-2"
        );
        Set<ConstraintViolation<CreateBookingRequest>> violations = validator.validate(request);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("estimatedWeightKg")));
    }

    @Test
    void rejectsIdenticalPickupAndDropCoordinates() {
        CreateBookingRequest request = new CreateBookingRequest(
                UUID.randomUUID(),
                pickup(),
                pickup(),
                "Docs",
                new BigDecimal("2.00"),
                null,
                "idem-key-3"
        );
        Set<ConstraintViolation<CreateBookingRequest>> violations = validator.validate(request);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getMessage().contains("different")));
    }

    @Test
    void rejectsBlankIdempotencyKeyAndPastScheduledAt() {
        CreateBookingRequest request = new CreateBookingRequest(
                UUID.randomUUID(),
                pickup(),
                drop(),
                "Docs",
                new BigDecimal("1.00"),
                Instant.now().minusSeconds(60),
                "   "
        );
        Set<ConstraintViolation<CreateBookingRequest>> violations = validator.validate(request);
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("idempotencyKey")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("scheduledAt")));
    }
}
