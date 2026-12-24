package com.logistics.platform.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.response.ApiResponse;
import com.logistics.platform.common.response.ErrorDetail;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;

@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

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
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiResponse<Void> body = ApiResponse.error(
                "Authentication required",
                List.of(ErrorDetail.of("UNAUTHORIZED", "Valid Bearer JWT token is required.")),
                MDC.get(ApiConstants.CORRELATION_ID_MDC_KEY)
        );
        objectMapper.writeValue(response.getWriter(), body);
    }
}
