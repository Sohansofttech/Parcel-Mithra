package com.logistics.platform.tracking.exception;

import com.logistics.platform.common.exception.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Narrowly scoped exception thrown when pickup OTP verification fails or exceeds
 * the maximum allowed attempts, allowing only the {@code PICKUP_OTP_FAILED} audit
 * event to commit while all other {@link ApiException}s roll back normally.
 */
public class PickupOtpRejectedException extends ApiException {

    public PickupOtpRejectedException(HttpStatus status, String errorCode, String message) {
        super(status, errorCode, message);
    }
}
