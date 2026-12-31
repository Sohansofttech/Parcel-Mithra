package com.logistics.platform.auth.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.auth.dto.AuthDtos.AuthSessionResponse;
import com.logistics.platform.auth.dto.AuthDtos.AuthUserDto;
import com.logistics.platform.auth.dto.AuthDtos.PublicAuthConfigDto;
import com.logistics.platform.auth.dto.AuthDtos.SendOtpRequest;
import com.logistics.platform.auth.dto.AuthDtos.SendOtpResponse;
import com.logistics.platform.auth.dto.AuthDtos.VerifyOtpRequest;
import com.logistics.platform.auth.util.CryptoUtils;
import com.logistics.platform.auth.util.PhoneNumberUtils;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.config.AppIntegrationProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * End-to-end Mobile OTP authentication service backed by PostgreSQL, Google reCAPTCHA v3,
 * Fast2SMS Smart OTP, and server-issued short-lived HS256 JWTs + hashed refresh tokens.
 *
 * <p>Security guarantees:
 * <ul>
 *   <li>Phone & IP rate limiting + resend cooldown enforced server-side in PostgreSQL.</li>
 *   <li>Single-use OTP challenges with strict expiry and bounded attempts.</li>
 *   <li>Never grants SUPER_ADMIN from client input — requires an assigned database role and
 *       {@code ADMIN_ALLOWED_PHONE_NUMBERS}, except for the explicit loopback dev/test phone.</li>
 *   <li>Sensitive Admin logins write immutable entries to {@code public.admin_audit_logs}.</li>
 * </ul>
 */
@Service
public class AuthOtpService {

    private static final Logger log = LoggerFactory.getLogger(AuthOtpService.class);
    private static final String DEFAULT_RECAPTCHA_ACTION = "otp_send";

    private final JdbcTemplate jdbc;
    private final AppIntegrationProperties properties;
    private final RecaptchaService recaptchaService;
    private final Fast2SmsClient fast2SmsClient;
    private final OtpTokenService tokenService;
    private final SupabaseAuthAdminClient supabaseAuthAdminClient;
    private final ObjectMapper objectMapper;
    private final Environment environment;
    private final PortalAccessPolicy portalAccessPolicy;

    public AuthOtpService(
            ObjectProvider<DataSource> dataSourceProvider,
            AppIntegrationProperties properties,
            RecaptchaService recaptchaService,
            Fast2SmsClient fast2SmsClient,
            OtpTokenService tokenService,
            SupabaseAuthAdminClient supabaseAuthAdminClient,
            ObjectMapper objectMapper,
            Environment environment,
            PortalAccessPolicy portalAccessPolicy
    ) {
        DataSource ds = dataSourceProvider.getIfAvailable();
        this.jdbc = ds != null ? new JdbcTemplate(ds) : null;
        this.properties = properties;
        this.recaptchaService = recaptchaService;
        this.fast2SmsClient = fast2SmsClient;
        this.tokenService = tokenService;
        this.supabaseAuthAdminClient = supabaseAuthAdminClient;
        this.objectMapper = objectMapper;
        this.environment = environment;
        this.portalAccessPolicy = portalAccessPolicy;
    }

    public PublicAuthConfigDto getPublicConfig() {
        AppIntegrationProperties.Integrations integrations = properties.getIntegrations();
        AppIntegrationProperties.Razorpay rzp = integrations.getRazorpay();
        boolean rzpSafe = rzp.isConfigured() && rzp.isTestKeyAllowed();
        return new PublicAuthConfigDto(
                fast2SmsClient.isConfigured(),
                isRecaptchaRequired(integrations.getRecaptcha()),
                integrations.getRecaptcha().getSiteKey(),
                integrations.getGoogleMaps().isConfigured(),
                rzpSafe,
                rzpSafe ? rzp.getKeyId() : "",
                rzp.getMode(),
                properties.getAuth().getOtpLength(),
                properties.getAuth().getOtpResendCooldownSeconds()
        );
    }

    private boolean isRecaptchaRequired(AppIntegrationProperties.Recaptcha recaptcha) {
        // Production rejects OTP requests without a configured verifier, so the public
        // config must still tell clients to obtain a token when the server is misconfigured.
        return recaptcha.isServerConfigured() || environment.acceptsProfiles(Profiles.of("prod"));
    }

    @Transactional
    public SendOtpResponse sendOtp(SendOtpRequest request, String clientIp, String userAgent) {
        requireDatabase();
        String tenDigits = PhoneNumberUtils.normalizeToTenDigits(request.phone());
        String phoneE164 = PhoneNumberUtils.toE164(tenDigits);

        // 1. Validate Google reCAPTCHA v3 with hardcoded server-expected action (never trust client action)
        RecaptchaService.RecaptchaResult captcha = recaptchaService.verify(
                request.recaptchaToken(), DEFAULT_RECAPTCHA_ACTION, clientIp
        );

        // 2. Serialize concurrent OTP sends per phone using Postgres transaction advisory lock
        jdbc.query("SELECT pg_advisory_xact_lock(hashtext(?))", (rs, i) -> null, "otp_send:" + tenDigits);

        // 3. Enforce resend cooldown & hourly phone/IP rate limits
        enforceSendRateLimits(tenDigits, clientIp);

        // 3. Dispatch OTP via Fast2SMS Smart OTP (never fake SMS delivery)
        AppIntegrationProperties.Auth authCfg = properties.getAuth();
        Fast2SmsClient.SendResult sent = fast2SmsClient.sendSmartOtp(
                tenDigits, authCfg.getOtpLength(), authCfg.getOtpExpiryMinutes()
        );

        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(authCfg.getOtpExpiryMinutes() * 60L);
        Instant resendAt = now.plusSeconds(authCfg.getOtpResendCooldownSeconds());
        UUID challengeId = UUID.randomUUID();

        // Mark any previous unconsumed challenges for this phone as consumed so only the latest works
        jdbc.update(
                "UPDATE public.auth_otp_challenges SET consumed_at = NOW() " +
                "WHERE phone_digits = ? AND consumed_at IS NULL",
                tenDigits
        );

        jdbc.update(
                "INSERT INTO public.auth_otp_challenges " +
                "(id, phone_digits, phone_e164, provider, provider_ref, purpose, expires_at, resend_available_at, " +
                " attempts_count, max_attempts, request_ip, user_agent, recaptcha_score, recaptcha_action) " +
                "VALUES (?, ?, ?, 'FAST2SMS_SMART_OTP', ?, 'LOGIN', ?, ?, 0, ?, ?, ?, ?, ?)",
                challengeId,
                tenDigits,
                phoneE164,
                sent.providerRef(),
                Timestamp.from(expiresAt),
                Timestamp.from(resendAt),
                authCfg.getOtpMaxAttempts(),
                truncate(clientIp, 64),
                truncate(userAgent, 300),
                captcha.score(),
                truncate(captcha.action(), 64)
        );

        return new SendOtpResponse(
                challengeId,
                PhoneNumberUtils.maskPhone(tenDigits),
                expiresAt,
                authCfg.getOtpResendCooldownSeconds(),
                "FAST2SMS_SMART_OTP"
        );
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthSessionResponse verifyOtp(VerifyOtpRequest request, String clientIp, String userAgent) {
        requireDatabase();
        String tenDigits = PhoneNumberUtils.normalizeToTenDigits(request.phone());
        String phoneE164 = PhoneNumberUtils.toE164(tenDigits);

        // Fetch the active challenge (either specific challengeId or latest for phone)
        List<Map<String, Object>> rows;
        if (request.challengeId() != null) {
            rows = jdbc.queryForList(
                    "SELECT * FROM public.auth_otp_challenges WHERE id = ? AND phone_digits = ? FOR UPDATE",
                    request.challengeId(), tenDigits
            );
        } else {
            rows = jdbc.queryForList(
                    "SELECT * FROM public.auth_otp_challenges WHERE phone_digits = ? AND consumed_at IS NULL " +
                    "ORDER BY created_at DESC LIMIT 1 FOR UPDATE",
                    tenDigits
            );
        }

        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "OTP_NOT_FOUND", "No active OTP request found. Please request a new OTP.");
        }

        Map<String, Object> challenge = rows.getFirst();
        UUID challengeId = (UUID) challenge.get("id");
        Timestamp consumedAt = (Timestamp) challenge.get("consumed_at");
        Timestamp expiresAt = (Timestamp) challenge.get("expires_at");
        int attempts = ((Number) challenge.get("attempts_count")).intValue();
        int maxAttempts = ((Number) challenge.get("max_attempts")).intValue();
        String provider = String.valueOf(challenge.get("provider"));

        if (consumedAt != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "OTP_ALREADY_USED", "This OTP has already been used. Please request a new one.");
        }
        if (expiresAt.toInstant().isBefore(Instant.now())) {
            jdbc.update("UPDATE public.auth_otp_challenges SET consumed_at = NOW() WHERE id = ?", challengeId);
            throw new ApiException(HttpStatus.BAD_REQUEST, "OTP_EXPIRED", "This OTP has expired. Please request a new OTP.");
        }
        if (attempts >= maxAttempts) {
            jdbc.update("UPDATE public.auth_otp_challenges SET consumed_at = NOW() WHERE id = ?", challengeId);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "OTP_MAX_ATTEMPTS", "Maximum verification attempts exceeded. Please request a new OTP.");
        }

        // Verify OTP code
        boolean verified;
        if ("SERVER_HASHED".equals(provider)) {
            String storedHash = (String) challenge.get("otp_hash");
            String salt = (String) challenge.get("otp_salt");
            String candidate = CryptoUtils.hashOtp(request.otp().trim(), salt, properties.getAuth().getOtpHashPepper());
            verified = CryptoUtils.constantTimeEquals(storedHash, candidate);
        } else {
            verified = fast2SmsClient.verifySmartOtp(tenDigits, request.otp().trim());
        }

        if (!verified) {
            int nextAttempts = attempts + 1;
            jdbc.update(
                    "UPDATE public.auth_otp_challenges SET attempts_count = ?, consumed_at = CASE WHEN ? >= max_attempts THEN NOW() ELSE NULL END WHERE id = ?",
                    nextAttempts, nextAttempts, challengeId
            );
            int remaining = Math.max(0, maxAttempts - nextAttempts);
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_OTP",
                    remaining > 0
                            ? "Invalid OTP. " + remaining + " attempt" + (remaining == 1 ? "" : "s") + " remaining."
                            : "Invalid OTP. Maximum attempts reached; please request a new OTP."
            );
        }

        // Single-use consume
        jdbc.update(
                "UPDATE public.auth_otp_challenges SET verified_at = NOW(), consumed_at = NOW(), attempts_count = attempts_count + 1 WHERE id = ?",
                challengeId
        );

        // Resolve the selected portal only after OTP verification, then authorize it server-side.
        UUID userId = findOrProvisionUserByPhone(tenDigits, phoneE164, request.fullName());
        AuthUserDto user = loadAuthoritativeUser(userId);

        if (!"ACTIVE".equals(user.accountStatus())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "Your account is " + user.accountStatus().toLowerCase() + ". Contact support.");
        }

        RoleName role = portalAccessPolicy.parseRequestedPortal(request.requestedPortal());
        boolean assignedRole = hasAssignedRole(userId, role)
                || (role == RoleName.CUSTOMER && RoleName.CUSTOMER.name().equals(user.role()));

        // A new applicant is provisioned as CUSTOMER. OTP alone never grants DRIVER:
        // existing drivers need both an assigned DB role and approved KYC.
        if (role == RoleName.DRIVER) {
            boolean customerRoleAssigned = hasAssignedRole(userId, RoleName.CUSTOMER)
                    || RoleName.CUSTOMER.name().equals(user.role());
            role = DriverPortalLoginPolicy.resolve(
                    role, assignedRole, customerRoleAssigned, user.driverId(), user.driverKycStatus()
            );
            assignedRole = role == RoleName.CUSTOMER ? customerRoleAssigned : assignedRole;
        }
        if (!portalAccessPolicy.isAuthorizedForPortal(role, tenDigits, assignedRole)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "PORTAL_ACCESS_DENIED",
                    "This account is not authorized for the selected portal.");
        }
        user = withRole(user, role);
        // Admin allowlist double-lock: enforce server allowlist (fail closed in prod if unset)
        if (role == RoleName.SUPER_ADMIN) {
            enforceAdminPhoneAllowlist(tenDigits);
            jdbc.update(
                    "INSERT INTO public.admin_audit_logs (admin_user_id, action, resource_type, resource_id, reason, metadata) " +
                    "VALUES (?, 'ADMIN_OTP_LOGIN', 'AUTH_SESSION', ?, 'Verified Mobile OTP login', ?::jsonb)",
                    userId,
                    userId,
                    toJsonMetadata(Map.of("ip", clientIp != null ? truncate(clientIp, 64) : ""))
            );
        }

        jdbc.update(
                "UPDATE public.profiles SET phone_verified_at = COALESCE(phone_verified_at, NOW()), last_login_at = NOW() WHERE id = ?",
                userId
        );

        return createSession(user, role, clientIp, userAgent);
    }

    @Transactional
    public AuthSessionResponse refresh(String rawRefreshToken, String clientIp, String userAgent) {
        requireDatabase();
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Refresh token required.");
        }
        String tokenHash = CryptoUtils.sha256Hex(rawRefreshToken.trim());
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, user_id, role_snapshot::TEXT AS role_snapshot, expires_at, revoked_at " +
                "FROM public.auth_sessions WHERE refresh_token_hash = ? FOR UPDATE",
                tokenHash
        );
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Session expired. Please sign in again.");
        }
        Map<String, Object> row = rows.getFirst();
        UUID sessionId = (UUID) row.get("id");
        UUID userId = (UUID) row.get("user_id");
        Timestamp expiresAt = (Timestamp) row.get("expires_at");
        Timestamp revokedAt = (Timestamp) row.get("revoked_at");

        if (revokedAt != null || expiresAt.toInstant().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED", "Session expired. Please sign in again.");
        }

        // Rotate refresh token (invalidate old session row)
        jdbc.update("UPDATE public.auth_sessions SET revoked_at = NOW(), last_used_at = NOW() WHERE id = ?", sessionId);

        AuthUserDto user = loadAuthoritativeUser(userId);
        if (!"ACTIVE".equals(user.accountStatus())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "Account is not active.");
        }
        String roleSnapshot = (String) row.get("role_snapshot");
        RoleName role = portalAccessPolicy.parseRequestedPortal(
                roleSnapshot == null || roleSnapshot.isBlank() ? user.role() : roleSnapshot
        );
        String tenDigits = user.phone() == null ? "" : PhoneNumberUtils.normalizeToTenDigits(user.phone());
        boolean assignedRole = hasAssignedRole(userId, role)
                || (role == RoleName.CUSTOMER && RoleName.CUSTOMER.name().equals(user.role()));
        if (!portalAccessPolicy.isAuthorizedForPortal(role, tenDigits, assignedRole)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "PORTAL_ACCESS_DENIED",
                    "This account is no longer authorized for the selected portal.");
        }
        user = withRole(user, role);
        if (role == RoleName.SUPER_ADMIN && user.phone() != null && !user.phone().isBlank()) {
            enforceAdminPhoneAllowlist(PhoneNumberUtils.normalizeToTenDigits(user.phone()));
        } else if (role == RoleName.SUPER_ADMIN) {
            enforceAdminPhoneAllowlist("");
        }
        return createSession(user, role, clientIp, userAgent);
    }

    @Transactional
    public void logout(UUID userId, UUID sessionId) {
        if (jdbc == null) {
            return;
        }
        if (sessionId != null) {
            jdbc.update("UPDATE public.auth_sessions SET revoked_at = NOW() WHERE id = ? AND user_id = ?", sessionId, userId);
        } else {
            jdbc.update("UPDATE public.auth_sessions SET revoked_at = NOW() WHERE user_id = ? AND revoked_at IS NULL", userId);
        }
    }

    @Transactional(readOnly = true)
    public AuthUserDto getCurrentUser(UUID userId) {
        requireDatabase();
        return loadAuthoritativeUser(userId);
    }

    private AuthSessionResponse createSession(AuthUserDto user, RoleName role, String clientIp, String userAgent) {
        UUID sessionId = UUID.randomUUID();
        String refreshToken = CryptoUtils.generateOpaqueToken();
        String refreshHash = CryptoUtils.sha256Hex(refreshToken);
        Instant refreshExpiry = Instant.now().plusSeconds(Math.max(3600L, properties.getAuth().getRefreshTokenTtlSeconds()));

        jdbc.update(
                "INSERT INTO public.auth_sessions (id, user_id, refresh_token_hash, role_snapshot, device_info, ip_address, expires_at) " +
                "VALUES (?, ?, ?, ?::public.app_role, ?, ?, ?)",
                sessionId,
                user.id(),
                refreshHash,
                role.name(),
                truncate(userAgent, 300),
                truncate(clientIp, 64),
                Timestamp.from(refreshExpiry)
        );

        OtpTokenService.IssuedToken issued = tokenService.issueAccessToken(user.id(), user.phone(), role, sessionId);
        return new AuthSessionResponse(
                issued.accessToken(),
                refreshToken,
                issued.expiresAt(),
                issued.expiresInSeconds(),
                "Bearer",
                user
        );
    }

    private void enforceSendRateLimits(String tenDigits, String clientIp) {
        AppIntegrationProperties.Auth cfg = properties.getAuth();

        // Resend cooldown check
        List<Timestamp> lastResends = jdbc.query(
                "SELECT resend_available_at FROM public.auth_otp_challenges " +
                "WHERE phone_digits = ? ORDER BY created_at DESC LIMIT 1",
                (rs, i) -> rs.getTimestamp(1),
                tenDigits
        );
        if (!lastResends.isEmpty() && lastResends.getFirst() != null) {
            Instant available = lastResends.getFirst().toInstant();
            if (available.isAfter(Instant.now())) {
                long waitSec = Math.max(1L, Duration.between(Instant.now(), available).toSeconds());
                throw new ApiException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "OTP_COOLDOWN",
                        "Please wait " + waitSec + " seconds before requesting another OTP."
                );
            }
        }

        // Per-phone hourly limit
        Long phoneCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.auth_otp_challenges WHERE phone_digits = ? AND created_at > NOW() - INTERVAL '1 hour'",
                Long.class,
                tenDigits
        );
        if (phoneCount != null && phoneCount >= cfg.getOtpMaxPerPhonePerHour()) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "OTP_PHONE_RATE_LIMIT",
                    "Too many OTP requests for this number. Please try again later."
            );
        }

        // Per-IP hourly limit
        if (clientIp != null && !clientIp.isBlank()) {
            Long ipCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM public.auth_otp_challenges WHERE request_ip = ? AND created_at > NOW() - INTERVAL '1 hour'",
                    Long.class,
                    truncate(clientIp, 64)
            );
            if (ipCount != null && ipCount >= cfg.getOtpMaxPerIpPerHour()) {
                throw new ApiException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "OTP_IP_RATE_LIMIT",
                        "Too many OTP requests from this network. Please try again later."
                );
            }
        }
    }

    private UUID findOrProvisionUserByPhone(String tenDigits, String phoneE164, String fullName) {
        List<UUID> existing = jdbc.query(
                "SELECT id FROM public.profiles " +
                "WHERE right(regexp_replace(COALESCE(phone, ''), '\\D', '', 'g'), 10) = ? LIMIT 1",
                (rs, i) -> rs.getObject(1, UUID.class),
                tenDigits
        );
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }

        // Check Supabase Auth admin API for an existing auth.users row or create one (CUSTOMER only!)
        UUID authUserId = supabaseAuthAdminClient.findUserIdByPhone(phoneE164);
        if (authUserId == null) {
            authUserId = supabaseAuthAdminClient.createConfirmedPhoneUser(phoneE164, fullName);
        }

        String safeName = (fullName != null && !fullName.isBlank()) ? fullName.trim() : "Parcel Mithra User";
        if (safeName.length() > 150) {
            safeName = safeName.substring(0, 150);
        }

        jdbc.update(
                "INSERT INTO public.profiles (id, full_name, phone, account_status, phone_verified_at) " +
                "VALUES (?, ?, ?, 'ACTIVE'::public.account_status, NOW()) " +
                "ON CONFLICT (id) DO UPDATE SET phone = COALESCE(public.profiles.phone, EXCLUDED.phone)",
                authUserId, safeName, phoneE164
        );
        jdbc.update(
                "INSERT INTO public.user_roles (user_id, role) VALUES (?, 'CUSTOMER'::public.app_role) " +
                "ON CONFLICT (user_id, role) DO NOTHING",
                authUserId
        );
        jdbc.update(
                "INSERT INTO public.customer_profiles (user_id, default_city) VALUES (?, 'Bengaluru') " +
                "ON CONFLICT (user_id) DO NOTHING",
                authUserId
        );
        return authUserId;
    }

    private AuthUserDto loadAuthoritativeUser(UUID userId) {
        List<AuthUserDto> users = jdbc.query(
                "SELECT p.id, p.full_name, p.phone, p.account_status::TEXT AS account_status, " +
                "COALESCE((SELECT ur.role::TEXT FROM public.user_roles ur WHERE ur.user_id = p.id " +
                "          ORDER BY CASE ur.role WHEN 'SUPER_ADMIN' THEN 1 WHEN 'DRIVER' THEN 2 WHEN 'CUSTOMER' THEN 3 ELSE 99 END LIMIT 1), 'CUSTOMER') AS role, " +
                "cp.id AS customer_id, " +
                "dp.id AS driver_id, " +
                "dp.kyc_status::TEXT AS driver_kyc_status, " +
                "dp.availability_status::TEXT AS driver_availability " +
                "FROM public.profiles p " +
                "LEFT JOIN public.customer_profiles cp ON cp.user_id = p.id " +
                "LEFT JOIN public.driver_profiles dp ON dp.user_id = p.id " +
                "WHERE p.id = ?",
                (rs, i) -> new AuthUserDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("full_name"),
                        rs.getString("phone"),
                        rs.getString("role"),
                        rs.getString("account_status"),
                        rs.getObject("customer_id", UUID.class),
                        rs.getObject("driver_id", UUID.class),
                        rs.getString("driver_kyc_status"),
                        rs.getString("driver_availability")
                ),
                userId
        );
        if (users.isEmpty()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "PROFILE_NOT_FOUND", "Account profile not found.");
        }
        return users.getFirst();
    }

    private boolean hasAssignedRole(UUID userId, RoleName role) {
        Boolean assigned = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM public.user_roles WHERE user_id = ? AND role = ?::public.app_role)",
                Boolean.class,
                userId,
                role.name()
        );
        return Boolean.TRUE.equals(assigned);
    }

    private static AuthUserDto withRole(AuthUserDto user, RoleName role) {
        return new AuthUserDto(
                user.id(), user.fullName(), user.phone(), role.name(), user.accountStatus(),
                user.customerId(), user.driverId(), user.driverKycStatus(), user.driverAvailability()
        );
    }

    private void requireDatabase() {
        if (jdbc == null) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "DATABASE_UNAVAILABLE",
                    "Authentication requires a database connection (run with dev-db or prod profile)."
            );
        }
    }

    private void enforceAdminPhoneAllowlist(String tenDigits) {
        if (portalAccessPolicy.isDevTestSharedPortalPhone(tenDigits)) {
            return;
        }
        Set<String> allowlist = properties.getAuth().getNormalizedAdminPhoneAllowlist();
        boolean isProd = environment.acceptsProfiles(Profiles.of("prod"));
        if (allowlist.isEmpty()) {
            if (isProd) {
                log.error("ADMIN_ALLOWED_PHONE_NUMBERS is empty in production; blocking SUPER_ADMIN login.");
                throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_ALLOWLIST_NOT_CONFIGURED",
                        "Admin access is disabled until ADMIN_ALLOWED_PHONE_NUMBERS is configured on the server.");
            }
            return;
        }
        if (tenDigits == null || tenDigits.isBlank() || !allowlist.contains(tenDigits)) {
            log.warn("Blocked SUPER_ADMIN login/refresh for phone {} not in ADMIN_ALLOWED_PHONE_NUMBERS.",
                    PhoneNumberUtils.maskPhone(tenDigits));
            throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_PHONE_NOT_ALLOWED",
                    "This number is not authorized for Admin access.");
        }
    }

    private String toJsonMetadata(Map<String, Object> metadata) {
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
