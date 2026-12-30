package com.logistics.platform.security;

import com.logistics.platform.admin.dto.AdminOpsDtos.DashboardOverviewDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.PayoutSummaryDto;
import com.logistics.platform.admin.dto.AdminOpsDtos.SystemHealthDto;
import com.logistics.platform.admin.service.AdminOperationsService;
import com.logistics.platform.auth.dto.AuthDtos.AuthSessionResponse;
import com.logistics.platform.auth.dto.AuthDtos.AuthUserDto;
import com.logistics.platform.auth.service.AuthOtpService;
import com.logistics.platform.auth.service.OtpTokenService;
import com.logistics.platform.common.constants.ApiConstants;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.response.PageResponse;
import com.logistics.platform.config.AppIntegrationProperties;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the full Spring Security filter chain when BOTH Supabase JWKS settings
 * AND Parcel Mithra custom HS256 OTP JWT settings are active simultaneously.
 */
@SpringBootTest(properties = {
        "app.auth.jwt-secret=composite-integration-test-secret-at-least-32-bytes!",
        "app.auth.jwt-issuer=parcel-mithra-api",
        "app.supabase.jwt.issuer=https://test-project.supabase.co/auth/v1",
        "app.supabase.jwt.jwks-uri=https://test-project.supabase.co/auth/v1/.well-known/jwks.json"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class CompositeJwtSecurityIntegrationTest {

    private static final String TEST_SECRET = "composite-integration-test-secret-at-least-32-bytes!";
    private static final String WRONG_SECRET = "different-invalid-signing-secret-at-least-32-bytes!";
    private static final String ISSUER = "parcel-mithra-api";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OtpTokenService otpTokenService;

    @Autowired
    private AppIntegrationProperties properties;

    @MockitoBean
    private AdminOperationsService adminOperationsService;

    @MockitoBean
    private AuthOtpService authOtpService;

    @BeforeEach
    void stubAdminOps() {
        PageResponse<?> empty = new PageResponse<>(List.of(), 0, 20, 0L, 0, false, false);
        when(adminOperationsService.getDashboardOverview(anyInt())).thenReturn(new DashboardOverviewDto(
                1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13,
                BigDecimal.TEN, BigDecimal.ONE, 0, 1, 0, 0, BigDecimal.ONE, BigDecimal.TEN,
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()
        ));
        when(adminOperationsService.getLiveTracking(any(), any())).thenReturn(List.of());
        when(adminOperationsService.listUsers(any(), any(), any(), any(), anyInt(), anyInt())).thenAnswer(i -> empty);
        when(adminOperationsService.listAgents(any(), any(), any(), anyInt(), anyInt())).thenAnswer(i -> empty);
        when(adminOperationsService.listPayments(any(), any(), any(), anyInt(), anyInt())).thenAnswer(i -> empty);
        when(adminOperationsService.listRefunds(any(), anyInt(), anyInt())).thenAnswer(i -> empty);
        when(adminOperationsService.listPricingRules(any(), any())).thenReturn(List.of());
        when(adminOperationsService.getPayoutSummary()).thenReturn(new PayoutSummaryDto(
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false
        ));
        when(adminOperationsService.listAgentEarnings(any(), anyInt(), anyInt())).thenAnswer(i -> empty);
        when(adminOperationsService.listPayouts(any(), anyInt(), anyInt())).thenAnswer(i -> empty);
        when(adminOperationsService.listAnnouncements(anyInt(), anyInt())).thenAnswer(i -> empty);
        when(adminOperationsService.searchAuditLogs(any(), any(), any(), any(), anyInt(), anyInt())).thenAnswer(i -> empty);
        when(adminOperationsService.getSystemHealth()).thenReturn(new SystemHealthDto("dev", false, Instant.now(), List.of()));
    }

    @Test
    void superAdminOtpHs256JwtPassesFilterChainEvenWithSupabaseJwksConfigured() throws Exception {
        UUID adminId = UUID.randomUUID();
        String token = otpTokenService.issueAccessToken(
                adminId, "+919000000001", RoleName.SUPER_ADMIN, UUID.randomUUID()
        ).accessToken();

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard/overview")
                        .param("days", "14")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalCustomers").value(1));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/live-tracking")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        String[] routes = {
                "/admin/users",
                "/admin/agents",
                "/admin/payments",
                "/admin/refunds",
                "/admin/pricing-rules",
                "/admin/payouts/summary",
                "/admin/payouts/agents",
                "/admin/payouts",
                "/admin/announcements",
                "/admin/audit-logs/search",
                "/admin/system/health"
        };
        for (String route : routes) {
            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + route)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void refreshedOtpAccessTokenWorksOnDashboardOverview() throws Exception {
        UUID adminId = UUID.randomUUID();
        OtpTokenService.IssuedToken refreshed = otpTokenService.issueAccessToken(
                adminId, "+919000000001", RoleName.SUPER_ADMIN, UUID.randomUUID()
        );
        AuthUserDto user = new AuthUserDto(
                adminId, "Admin User", "+919000000001", "SUPER_ADMIN", "ACTIVE",
                null, null, null, null
        );
        when(authOtpService.refresh(eq("opaque-refresh-credential"), any(), any()))
                .thenReturn(new AuthSessionResponse(
                        refreshed.accessToken(),
                        "rotated-opaque-refresh-credential",
                        refreshed.expiresAt(),
                        refreshed.expiresInSeconds(),
                        "Bearer",
                        user
                ));

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"opaque-refresh-credential\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value(refreshed.accessToken()));

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard/overview")
                        .param("days", "14")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshed.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void customerAndDriverPortalsStayIsolatedWithOtpHs256Jwts() throws Exception {
        String customerToken = otpTokenService.issueAccessToken(
                UUID.randomUUID(), "+919000000002", RoleName.CUSTOMER, UUID.randomUUID()
        ).accessToken();
        String driverToken = otpTokenService.issueAccessToken(
                UUID.randomUUID(), "+919000000003", RoleName.DRIVER, UUID.randomUUID()
        ).accessToken();

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.primaryRole").value("CUSTOMER"));
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/driver/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.primaryRole").value("DRIVER"));
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsExpiredWrongSignatureWrongIssuerMissingExpAndRefreshTokensWith401() throws Exception {
        Instant now = Instant.now();
        String expired = signCustom(ISSUER, TEST_SECRET, UUID.randomUUID().toString(),
                now.minusSeconds(600), now.minusSeconds(120), Map.of("token_use", "access"), JOSEObjectType.JWT);
        String wrongSig = signCustom(ISSUER, WRONG_SECRET, UUID.randomUUID().toString(),
                now.minusSeconds(10), now.plusSeconds(300), Map.of("token_use", "access"), JOSEObjectType.JWT);
        String wrongIssuer = signCustom("evil-issuer", TEST_SECRET, UUID.randomUUID().toString(),
                now.minusSeconds(10), now.plusSeconds(300), Map.of("token_use", "access"), JOSEObjectType.JWT);
        String missingExp = signCustom(ISSUER, TEST_SECRET, UUID.randomUUID().toString(),
                now.minusSeconds(10), null, Map.of("token_use", "access"), JOSEObjectType.JWT);
        String refreshJwt = signCustom(ISSUER, TEST_SECRET, UUID.randomUUID().toString(),
                now.minusSeconds(10), now.plusSeconds(300), Map.of("token_use", "refresh"), JOSEObjectType.JWT);
        String refreshTyp = signCustom(ISSUER, TEST_SECRET, UUID.randomUUID().toString(),
                now.minusSeconds(10), now.plusSeconds(300), Map.of("token_use", "access"), new JOSEObjectType("refresh+jwt"));

        for (String badToken : List.of(expired, wrongSig, wrongIssuer, missingExp, refreshJwt, refreshTyp, "opaque-refresh-token")) {
            mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/admin/dashboard/overview")
                            .param("days", "14")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + badToken))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errors[0].code").value("UNAUTHORIZED"));
        }
    }

    private static String signCustom(
            String issuer,
            String secret,
            String subject,
            Instant iat,
            Instant exp,
            Map<String, Object> claimsMap,
            JOSEObjectType type
    ) throws Exception {
        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject(subject)
                .issueTime(Date.from(iat))
                .claim("user_role", "SUPER_ADMIN")
                .claim("app_metadata", Map.of("role", "SUPER_ADMIN", "provider", "mobile_otp"));
        if (exp != null) {
            builder.expirationTime(Date.from(exp));
        }
        claimsMap.forEach(builder::claim);
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.HS256).type(type).build();
        SignedJWT jwt = new SignedJWT(header, builder.build());
        jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }
}
