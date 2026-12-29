package com.logistics.platform;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.service.TripStateMachine;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TripStateMachineTest {

    @Test
    void returnsExpectedAllowedTransitionsPerStage() {
        assertEquals(
                List.of("HEADING_TO_PICKUP", "DRIVER_ARRIVED_PICKUP", "CANCELLED_BY_DRIVER"),
                TripStateMachine.allowedTransitionsFor("DRIVER_ASSIGNED")
        );
        assertEquals(
                List.of("DRIVER_ARRIVED_PICKUP", "CANCELLED_BY_DRIVER"),
                TripStateMachine.allowedTransitionsFor("HEADING_TO_PICKUP")
        );
        assertEquals(
                List.of("LOADING", "CANCELLED_BY_DRIVER"),
                TripStateMachine.allowedTransitionsFor("DRIVER_ARRIVED_PICKUP")
        );
        assertEquals(List.of("IN_TRANSIT"), TripStateMachine.allowedTransitionsFor("LOADING"));
        assertEquals(List.of("COMPLETED"), TripStateMachine.allowedTransitionsFor("IN_TRANSIT"));
        assertEquals(List.of("COMPLETED"), TripStateMachine.allowedTransitionsFor("ARRIVED_DROP"));
    }

    @Test
    void permitsValidForwardAndPreLoadingCancellations() {
        assertDoesNotThrow(() -> TripStateMachine.validateTransition("DRIVER_ASSIGNED", "HEADING_TO_PICKUP"));
        assertDoesNotThrow(() -> TripStateMachine.validateTransition("DRIVER_ASSIGNED", "DRIVER_ARRIVED_PICKUP"));
        assertDoesNotThrow(() -> TripStateMachine.validateTransition("HEADING_TO_PICKUP", "DRIVER_ARRIVED_PICKUP"));
        assertDoesNotThrow(() -> TripStateMachine.validateTransition("DRIVER_ARRIVED_PICKUP", "LOADING"));
        assertDoesNotThrow(() -> TripStateMachine.validateTransition("DRIVER_ARRIVED_PICKUP", "CANCELLED_BY_DRIVER"));
        assertDoesNotThrow(() -> TripStateMachine.validateTransition("LOADING", "IN_TRANSIT"));
    }

    @Test
    void rejectsSkippedStagesAndCancelAfterLoadingWith409() {
        for (String[] pair : new String[][]{
                {"DRIVER_ASSIGNED", "LOADING"},
                {"DRIVER_ASSIGNED", "IN_TRANSIT"},
                {"HEADING_TO_PICKUP", "LOADING"},
                {"DRIVER_ARRIVED_PICKUP", "IN_TRANSIT"},
                {"LOADING", "CANCELLED_BY_DRIVER"},
                {"IN_TRANSIT", "CANCELLED_BY_DRIVER"},
                {"ARRIVED_DROP", "CANCELLED_BY_DRIVER"}
        }) {
            ApiException ex = assertThrows(
                    ApiException.class,
                    () -> TripStateMachine.validateTransition(pair[0], pair[1])
            );
            assertEquals(HttpStatus.CONFLICT, ex.getStatus());
            assertEquals("INVALID_TRIP_TRANSITION", ex.getErrorCode());
        }
    }

    @Test
    void rejectsDirectCompletedTransitionWithoutPod() {
        ApiException ex = assertThrows(
                ApiException.class,
                () -> TripStateMachine.validateTransition("IN_TRANSIT", "COMPLETED")
        );
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("POD_REQUIRED", ex.getErrorCode());
    }
}
