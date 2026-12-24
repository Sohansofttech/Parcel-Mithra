package com.logistics.platform.common.response;

import java.time.Instant;
import java.util.List;

/**
 * Standard envelope returned by all Parcel Mithra REST API endpoints.
 */
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        List<ErrorDetail> errors,
        Instant timestamp,
        String correlationId
) {
    public static <T> ApiResponse<T> ok(T data, String message, String correlationId) {
        return new ApiResponse<>(true, message, data, null, Instant.now(), correlationId);
    }

    public static <T> ApiResponse<T> ok(T data, String correlationId) {
        return ok(data, "OK", correlationId);
    }

    public static ApiResponse<Void> error(String message, List<ErrorDetail> errors, String correlationId) {
        return new ApiResponse<>(false, message, null, errors, Instant.now(), correlationId);
    }
}
