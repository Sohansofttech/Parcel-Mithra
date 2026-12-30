package com.logistics.platform;

import com.logistics.platform.dispatch.config.DispatchExpiryScheduler;
import com.logistics.platform.dispatch.service.PostgresDispatchService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DispatchExpirySchedulerTest {

    @Test
    void handlesTransientDataAccessExceptionWithoutPropagating() {
        PostgresDispatchService dispatchService = mock(PostgresDispatchService.class);
        when(dispatchService.expireStaleOffers())
                .thenThrow(new DataAccessResourceFailureException("Connection refused"));

        DispatchExpiryScheduler scheduler = new DispatchExpiryScheduler(dispatchService);

        assertDoesNotThrow(scheduler::sweepExpiredOffers);
        verify(dispatchService).expireStaleOffers();
    }

    @Test
    void doesNotSuppressUnrelatedProgrammingErrors() {
        PostgresDispatchService dispatchService = mock(PostgresDispatchService.class);
        when(dispatchService.expireStaleOffers())
                .thenThrow(new IllegalStateException("Unexpected bug"));

        DispatchExpiryScheduler scheduler = new DispatchExpiryScheduler(dispatchService);

        assertThrows(IllegalStateException.class, scheduler::sweepExpiredOffers);
    }
}
