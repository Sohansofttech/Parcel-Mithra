package com.logistics.platform.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.common.response.ErrorDetail;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;

@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final Logger log = LoggerFactory.getLogger(RestAuthenticationEntryPoint.class);

    private final ObjectMapper objectMapper;

    public RestAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException
    ) throws IOException {
        String authorization = request.getHeader("Authorization");
        boolean bearerHeaderPresent = authorization != null
                && authorization.regionMatches(true, 0, "Bearer ", 0, 7)
                && authorization.length() > 7;
        log.warn("Authentication rejected: method={}, path={}, bearerHeaderPresent={}, exceptionType={}, category={}",
                request.getMethod(),
                request.getRequestURI(),
                bearerHeaderPresent,
                authException.getClass().getSimpleName(),
                classifyFailure(authException, bearerHeaderPresent));

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiResponse<Void> body = ApiResponse.error(
                "Authentication required",
                List.of(ErrorDetail.of("UNAUTHORIZED", "Valid Bearer JWT token is required.")),
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        );
        objectMapper.writeValue(response.getWriter(), body);
    }

    /** Logs only a bounded category. Never log the Authorization header or raw decoder message. */
    private static String classifyFailure(AuthenticationException exception, boolean bearerHeaderPresent) {
        if (!bearerHeaderPresent) {
            return "MISSING_BEARER_HEADER";
        }

        StringBuilder diagnostic = new StringBuilder();
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (current.getMessage() != null) {
                diagnostic.append(current.getMessage().toLowerCase(java.util.Locale.ROOT)).append(' ');
            }
        }
        String value = diagnostic.toString();
        if (value.contains("expired") || value.contains("expiration")) {
            return "JWT_EXPIRED";
        }
        if (value.contains("issuer") || value.contains("iss claim")) {
            return "JWT_ISSUER_REJECTED";
        }
        if (value.contains("audience") || value.contains("aud claim")) {
            return "JWT_AUDIENCE_REJECTED";
        }
        if (value.contains("signature") || value.contains("signing key") || value.contains("jwk")) {
            return "JWT_SIGNATURE_OR_JWKS_REJECTED";
        }
        if (value.contains("jwt") || value.contains("bearer")) {
            return "JWT_REJECTED";
        }
        return "AUTHENTICATION_REQUIRED";
    }
}
