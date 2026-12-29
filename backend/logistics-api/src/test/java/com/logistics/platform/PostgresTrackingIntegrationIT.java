package com.logistics.platform;

import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.tracking.dto.DriverActiveTripResponse;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest;
import com.logistics.platform.tracking.dto.LocationAckResponse;
import com.logistics.platform.tracking.dto.TripTransitionRequest;
import com.logistics.platform.tracking.service.TrackingService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real PostgreSQL integration tests for Stage D2 Trip Lifecycle & GPS Tracking.
 * Skipped in offline {@code mvn test} runs unless {@code TRACKING_IT_ENABLED=true}
 * is set against an isolated disposable PostgreSQL 17 test database with migrations 01-13 applied.
 */
@Tag("postgres-integration")
@SpringBootTest
@ActiveProfiles("dev-db")
@EnabledIfEnvironmentVariable(named = "TRACKING_IT_ENABLED", matches = "true")
class PostgresTrackingIntegrationIT {

    @Autowired
    private TrackingService trackingService;

    @Test
    void transitionsTripAndThrottlesConcurrentGpsWritesAgainstPostgres() throws Exception {
        UUID bookingId = UUID.fromString(System.getenv("TRACKING_IT_BOOKING_ID"));
        UUID driverUserId = UUID.fromString(System.getenv("TRACKING_IT_DRIVER_USER_ID"));

        DriverActiveTripResponse updated = trackingService.transitionTrip(
                bookingId,
                new TripTransitionRequest(BookingStatus.DRIVER_ARRIVED_PICKUP, null, 12.9716, 77.5946),
                driverUserId
        );
        assertEquals(BookingStatus.DRIVER_ARRIVED_PICKUP.name(), updated.status());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<LocationAckResponse> ping = () -> {
                ready.countDown();
                start.await();
                return trackingService.recordLocation(
                        bookingId,
                        new DriverLocationUpdateRequest(12.9716, 77.5946, null, null, null),
                        driverUserId
                );
            };
            Future<LocationAckResponse> f1 = pool.submit(ping);
            Future<LocationAckResponse> f2 = pool.submit(ping);
            ready.await();
            start.countDown();

            List<LocationAckResponse> results = List.of(f1.get(), f2.get());
            long persistedCount = results.stream().filter(LocationAckResponse::persisted).count();
            long throttledCount = results.stream().filter(LocationAckResponse::throttled).count();
            assertTrue(persistedCount <= 1L);
            assertEquals(2L, persistedCount + throttledCount);
        } finally {
            pool.shutdownNow();
        }
    }
}
