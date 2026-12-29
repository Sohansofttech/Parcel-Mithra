package com.logistics.platform;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.dispatch.service.DispatchService;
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

/**
 * Real PostgreSQL concurrency integration tests for {@code FOR UPDATE} locking.
 * Skipped in offline {@code mvn test} runs unless {@code SUPABASE_DB_URL} and
 * {@code DISPATCH_IT_BOOKING_ASSIGNMENT_A} / {@code DISPATCH_IT_DRIVER_USER_A}
 * are provided against a migrated PostgreSQL instance.
 */
@Tag("postgres-integration")
@SpringBootTest
@ActiveProfiles("dev-db")
@EnabledIfEnvironmentVariable(named = "DISPATCH_CONCURRENCY_IT_ENABLED", matches = "true")
class PostgresDispatchConcurrencyIT {

    @Autowired
    private DispatchService dispatchService;

    @Test
    void concurrentAcceptOnSameBookingAllowsOnlyOneWinner() throws Exception {
        UUID assignmentA = UUID.fromString(System.getenv("DISPATCH_IT_ASSIGNMENT_A"));
        UUID driverUserA = UUID.fromString(System.getenv("DISPATCH_IT_DRIVER_USER_A"));
        UUID assignmentB = UUID.fromString(System.getenv("DISPATCH_IT_ASSIGNMENT_B"));
        UUID driverUserB = UUID.fromString(System.getenv("DISPATCH_IT_DRIVER_USER_B"));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Callable<Boolean> taskA = () -> attemptAccept(assignmentA, driverUserA, ready, start);
            Callable<Boolean> taskB = () -> attemptAccept(assignmentB, driverUserB, ready, start);

            Future<Boolean> fA = pool.submit(taskA);
            Future<Boolean> fB = pool.submit(taskB);
            ready.await();
            start.countDown();

            long successes = List.of(fA.get(), fB.get()).stream().filter(Boolean::booleanValue).count();
            assertEquals(1L, successes);
        } finally {
            pool.shutdownNow();
        }
    }

    private boolean attemptAccept(UUID assignmentId, UUID userId, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        start.await();
        try {
            dispatchService.acceptOffer(assignmentId, userId);
            return true;
        } catch (ApiException ex) {
            return false;
        }
    }
}
