package com.logistics.platform.common.response;

/**
 * Structured field or domain error detail inside {@link ApiResponse#errors()}.
 */
public record ErrorDetail(
        String code,
        String field,
        String message
) {
    public static ErrorDetail of(String code, String message) {
        return new ErrorDetail(code, null, message);
    }
}
