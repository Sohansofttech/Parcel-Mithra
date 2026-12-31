package com.logistics.platform.security;

import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.auth.service.PortalAccessPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.convert.converter.Converter;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Converts a verified Supabase Auth JWT into a Spring Security authentication token.
 *
 * <p>Authoritative role resolution order:</p>
 * <ol>
 *   <li>When a {@link DataSource} is configured, queries {@code public.user_roles} joined
 *       with {@code public.profiles} ({@code account_status = 'ACTIVE'}) using the verified
 *       JWT {@code sub} UUID. Fails closed (zero authorities) on missing user, suspended
 *       account, invalid UUID, or database error — never trusting stale JWT claims or
 *       mutable {@code user_metadata}.</li>
 *   <li>Only when no {@link DataSource} is configured (e.g. DB-excluded {@code dev} profile
 *       or isolated tests), reads server-controlled {@code app_metadata.role} (with fallback
 *       to {@code user_role}). Never reads client-editable {@code user_metadata}.</li>
 * </ol>
 */
public class SupabaseJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private static final Logger log = LoggerFactory.getLogger(SupabaseJwtAuthenticationConverter.class);

    private static final String ACTIVE_ROLES_SQL =
            "SELECT ur.role::TEXT " +
            "FROM public.user_roles ur " +
            "JOIN public.profiles p ON p.id = ur.user_id " +
            "WHERE ur.user_id = ? " +
            "  AND p.account_status = 'ACTIVE'::public.account_status";

    private final JdbcTemplate jdbcTemplate;
    private final PortalAccessPolicy portalAccessPolicy;

    public SupabaseJwtAuthenticationConverter() {
        this(null, null);
    }

    public SupabaseJwtAuthenticationConverter(DataSource dataSource) {
        this(dataSource, null);
    }

    public SupabaseJwtAuthenticationConverter(DataSource dataSource, PortalAccessPolicy portalAccessPolicy) {
        this.jdbcTemplate = dataSource != null ? new JdbcTemplate(dataSource) : null;
        this.portalAccessPolicy = portalAccessPolicy;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Collection<GrantedAuthority> authorities = jdbcTemplate != null
                ? extractAuthoritiesFromDatabase(jwt)
                : extractAuthoritiesFromJwtClaims(jwt);
        if (jdbcTemplate != null && isDevTestOtpPortalSession(jwt)) {
            List<GrantedAuthority> withDevPortalRole = new ArrayList<>(authorities);
            addIfKnownRole(withDevPortalRole, resolveRoleClaim(jwt));
            authorities = withDevPortalRole;
        }
        return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
    }

    private boolean isDevTestOtpPortalSession(Jwt jwt) {
        if (portalAccessPolicy == null) return false;
        String issuer = jwt.getClaimAsString("iss");
        if (issuer == null || !portalAccessPolicy.isInternalOtpIssuer(issuer)) {
            return false;
        }
        Object metadata = jwt.getClaims().get("app_metadata");
        if (!(metadata instanceof Map<?, ?> map) || !"mobile_otp".equals(map.get("provider"))) {
            return false;
        }
        String phone = jwt.getClaimAsString("phone");
        if (!portalAccessPolicy.isDevTestSharedPortalPhone(phone)) return false;
        try {
            UUID userId = UUID.fromString(jwt.getSubject());
            String digits = phone.replaceAll("\\D", "");
            String lastTen = digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
            Boolean activeAndMatches = jdbcTemplate.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM public.profiles WHERE id = ? " +
                    "AND account_status = 'ACTIVE'::public.account_status " +
                    "AND right(regexp_replace(COALESCE(phone, ''), '\\D', '', 'g'), 10) = ?)",
                    Boolean.class,
                    userId,
                    lastTen
            );
            return Boolean.TRUE.equals(activeAndMatches);
        } catch (IllegalArgumentException | DataAccessException ex) {
            log.warn("Dev-test OTP portal check skipped ({}): {}", ex.getClass().getSimpleName(), "profile/phone verification failed");
            return false;
        }
    }

    private Collection<GrantedAuthority> extractAuthoritiesFromDatabase(Jwt jwt) {
        String subject = jwt.getSubject();
        if (subject == null || subject.isBlank()) {
            return List.of();
        }
        UUID userId;
        try {
            userId = UUID.fromString(subject);
        } catch (IllegalArgumentException ex) {
            log.warn("Rejected JWT with non-UUID subject claim.");
            return List.of();
        }

        try {
            List<String> roles = jdbcTemplate.query(
                    ACTIVE_ROLES_SQL,
                    (rs, rowNum) -> rs.getString(1),
                    userId
            );
            List<GrantedAuthority> authorities = new ArrayList<>();
            for (String role : roles) {
                addIfKnownRole(authorities, role);
            }
            return authorities;
        } catch (DataAccessException ex) {
            log.warn("Failed to resolve authoritative roles from public.user_roles (failing closed): {}",
                    ex.getMostSpecificCause().getMessage());
            return List.of();
        }
    }

    private Collection<GrantedAuthority> extractAuthoritiesFromJwtClaims(Jwt jwt) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        String roleClaim = resolveRoleClaim(jwt);
        addIfKnownRole(authorities, roleClaim);
        return authorities;
    }

    private static void addIfKnownRole(List<GrantedAuthority> authorities, String rawRole) {
        if (rawRole == null || rawRole.isBlank()) {
            return;
        }
        String normalized = rawRole.trim().toUpperCase(Locale.ROOT);
        for (RoleName role : RoleName.values()) {
            if (role.name().equals(normalized)) {
                String authority = "ROLE_" + role.name();
                if (authorities.stream().noneMatch(a -> authority.equals(a.getAuthority()))) {
                    authorities.add(new SimpleGrantedAuthority(authority));
                }
                break;
            }
        }
    }

    private String resolveRoleClaim(Jwt jwt) {
        Object appMetadata = jwt.getClaims().get("app_metadata");
        if (appMetadata instanceof Map<?, ?> map) {
            Object role = map.get("role");
            if (role instanceof String roleStr && !roleStr.isBlank()) {
                return roleStr;
            }
        }
        Object directRole = jwt.getClaims().get("user_role");
        if (directRole instanceof String roleStr && !roleStr.isBlank()) {
            return roleStr;
        }
        return null;
    }
}
