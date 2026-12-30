package com.logistics.platform;

import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.SubmitPodRequest;
import com.logistics.platform.tracking.dto.DriverActiveTripResponse;
import com.logistics.platform.tracking.dto.DriverLocationUpdateRequest;
import com.logistics.platform.tracking.dto.LocationAckResponse;
import com.logistics.platform.tracking.dto.TripTransitionRequest;
import com.logistics.platform.tracking.exception.PickupOtpRejectedException;
import com.logistics.platform.tracking.service.PodService;
import com.logistics.platform.tracking.service.TrackingService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.sql.DataSource;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real PostgreSQL integration tests for Stage D2 Trip Lifecycle & GPS Tracking.
 * Skipped in offline {@code mvn test} runs unless {@code TRACKING_IT_ENABLED=true}
 * is set against an isolated disposable PostgreSQL 17 test database with migrations 01-13 applied.
 */
@Tag("postgres-integration")
@SpringBootTest
@ActiveProfiles("dev-db")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "TRACKING_IT_ENABLED", matches = "true")
class PostgresTrackingIntegrationIT {

    @DynamicPropertySource
    static void configureDisposableTestDatabase(DynamicPropertyRegistry registry) {
        String validatedUrl = DisposablePostgresTestGuard.requireDisposableTestDbUrl(
                System.getenv("TRACKING_IT_DB_URL"),
                "TRACKING_IT_DB_URL"
        );
        registry.add("spring.datasource.url", () -> validatedUrl);
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("TRACKING_IT_DB_USERNAME", "postgres"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("TRACKING_IT_DB_PASSWORD", "postgres"));
        registry.add("spring.datasource.hikari.data-source-properties.sslmode", () -> "disable");
    }

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TrackingService trackingService;

    @Autowired
    private PodService podService;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeAll
    void verifyDisposableDatabase() {
        DisposablePostgresTestGuard.assertDataSourceIsDisposable(dataSource, "TRACKING_IT_DB_URL");
    }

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

    @Test
    void otpFailuresCommitOnlyAuditEventAndLockOutAfterFiveAttemptsAgainstPostgres() {
        String otpBookingEnv = System.getenv("TRACKING_IT_OTP_BOOKING_ID");
        if (otpBookingEnv == null || otpBookingEnv.isBlank()) {
            return;
        }
        UUID bookingId = UUID.fromString(otpBookingEnv);
        UUID driverUserId = UUID.fromString(System.getenv("TRACKING_IT_DRIVER_USER_ID"));

        for (int attempt = 1; attempt <= 5; attempt++) {
            assertThrows(PickupOtpRejectedException.class, () -> trackingService.transitionTrip(
                    bookingId,
                    new TripTransitionRequest("LOADING", "0000", null, 12.9716, 77.5946),
                    driverUserId
            ));
        }
        assertThrows(PickupOtpRejectedException.class, () -> trackingService.transitionTrip(
                bookingId,
                new TripTransitionRequest("LOADING", "0000", null, 12.9716, 77.5946),
                driverUserId
        ));

        Long failedCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.trip_tracking_events WHERE booking_id = ? AND event_type = 'PICKUP_OTP_FAILED'",
                Long.class,
                bookingId
        );
        String bookingStatus = jdbc.queryForObject(
                "SELECT status::TEXT FROM public.bookings WHERE id = ?",
                String.class,
                bookingId
        );
        assertEquals(5L, failedCount);
        assertEquals(BookingStatus.DRIVER_ARRIVED_PICKUP.name(), bookingStatus);
    }

    @Test
    void podSubmissionCompletesBookingWritesProofAndEarningsAndReleasesResourcesAgainstPostgres() {
        String podBookingEnv = System.getenv("TRACKING_IT_POD_BOOKING_ID");
        if (podBookingEnv == null || podBookingEnv.isBlank()) {
            return;
        }
        UUID bookingId = UUID.fromString(podBookingEnv);
        UUID driverUserId = UUID.fromString(System.getenv("TRACKING_IT_DRIVER_USER_ID"));

        DriverTripHistoryItemDto completed = podService.submitProofOfDelivery(
                driverUserId,
                bookingId,
                new SubmitPodRequest("Vikram", "POD-IT-1", "handover.jpg", null, null, null, true)
        );
        assertEquals(BookingStatus.COMPLETED.name(), completed.status());

        Long proofCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.delivery_proofs WHERE booking_id = ?",
                Long.class,
                bookingId
        );
        Long earningsCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.driver_earnings WHERE booking_id = ?",
                Long.class,
                bookingId
        );
        assertEquals(1L, proofCount);
        assertTrue(earningsCount != null && earningsCount >= 1L);
    }

    @Test
    void concurrentDuplicatePodSubmissionCreatesSingleProofAndEarningsAndConsistentStateAgainstPostgres() throws Exception {
        String podBookingEnv = System.getenv("TRACKING_IT_CONCURRENT_POD_BOOKING_ID");
        if (podBookingEnv == null || podBookingEnv.isBlank()) {
            return;
        }
        UUID bookingId = UUID.fromString(podBookingEnv);
        UUID driverUserId = UUID.fromString(System.getenv("TRACKING_IT_DRIVER_USER_ID"));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Callable<Boolean> task = () -> {
                ready.countDown();
                start.await();
                try {
                    podService.submitProofOfDelivery(
                            driverUserId,
                            bookingId,
                            new SubmitPodRequest("Vikram", "POD-RACE-1", "handover.jpg", null, null, null, true)
                    );
                    return true;
                } catch (RuntimeException ex) {
                    return false;
                }
            };
            Future<Boolean> f1 = pool.submit(task);
            Future<Boolean> f2 = pool.submit(task);
            ready.await();
            start.countDown();

            int successes = (Boolean.TRUE.equals(f1.get()) ? 1 : 0) + (Boolean.TRUE.equals(f2.get()) ? 1 : 0);
            assertEquals(1, successes);

            Long proofCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM public.delivery_proofs WHERE booking_id = ?",
                    Long.class,
                    bookingId
            );
            List<String> paymentMethods = jdbc.query(
                    "SELECT payment_method::TEXT FROM public.payments WHERE booking_id = ? ORDER BY created_at DESC LIMIT 1",
                    (rs, i) -> rs.getString("payment_method"),
                    bookingId
            );
            String paymentMethod = paymentMethods.isEmpty() ? "RAZORPAY_UPI" : paymentMethods.getFirst();
            Long payoutCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM public.driver_earnings WHERE booking_id = ? AND entry_type = 'TRIP_PAYOUT'::public.earning_entry_type",
                    Long.class,
                    bookingId
            );
            Long commissionCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM public.driver_earnings WHERE booking_id = ? AND entry_type = 'PLATFORM_COMMISSION'::public.earning_entry_type",
                    Long.class,
                    bookingId
            );
            String bookingStatus = jdbc.queryForObject(
                    "SELECT status::TEXT FROM public.bookings WHERE id = ?",
                    String.class,
                    bookingId
            );
            assertEquals(1L, proofCount);
            if ("CASH_ON_DELIVERY".equals(paymentMethod)) {
                assertEquals(0L, payoutCount);
                assertEquals(1L, commissionCount);
            } else {
                assertEquals(1L, payoutCount);
                assertEquals(1L, commissionCount);
            }
            assertEquals(BookingStatus.COMPLETED.name(), bookingStatus);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void podSubmissionRollsBackAllChangesWhenDownstreamEarningsWriteFailsAgainstPostgres() {
        String podBookingEnv = System.getenv("TRACKING_IT_ROLLBACK_POD_BOOKING_ID");
        if (podBookingEnv == null || podBookingEnv.isBlank()) {
            return;
        }
        UUID bookingId = UUID.fromString(podBookingEnv);
        UUID driverUserId = UUID.fromString(System.getenv("TRACKING_IT_DRIVER_USER_ID"));

        // Inject a temporary trigger in the isolated disposable test DB that fails on driver_earnings insert
        jdbc.execute(
                "CREATE OR REPLACE FUNCTION public.it_fail_driver_earnings_insert() RETURNS trigger AS $$ " +
                "BEGIN RAISE EXCEPTION 'Simulated downstream earnings failure'; END; $$ LANGUAGE plpgsql"
        );
        jdbc.execute(
                "CREATE TRIGGER trg_it_fail_driver_earnings " +
                "BEFORE INSERT ON public.driver_earnings " +
                "FOR EACH ROW EXECUTE FUNCTION public.it_fail_driver_earnings_insert()"
        );
        try {
            assertThrows(RuntimeException.class, () -> podService.submitProofOfDelivery(
                    driverUserId,
                    bookingId,
                    new SubmitPodRequest("Vikram", "POD-RB-1", "handover.jpg", null, null, null, true)
            ));

            Long proofCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM public.delivery_proofs WHERE booking_id = ?",
                    Long.class,
                    bookingId
            );
            Long earningsCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM public.driver_earnings WHERE booking_id = ?",
                    Long.class,
                    bookingId
            );
            String bookingStatus = jdbc.queryForObject(
                    "SELECT status::TEXT FROM public.bookings WHERE id = ?",
                    String.class,
                    bookingId
            );
            assertEquals(0L, proofCount);
            assertEquals(0L, earningsCount);
            assertTrue(!BookingStatus.COMPLETED.name().equals(bookingStatus));
        } finally {
            jdbc.execute("DROP TRIGGER IF EXISTS trg_it_fail_driver_earnings ON public.driver_earnings");
            jdbc.execute("DROP FUNCTION IF EXISTS public.it_fail_driver_earnings_insert()");
        }
    }
}
