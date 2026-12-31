package com.logistics.platform;

import com.logistics.platform.auth.service.PortalAccessPolicy;
import com.logistics.platform.config.AppIntegrationProperties;
import com.logistics.platform.security.SupabaseJwtAuthenticationConverter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SupabaseJwtAuthenticationConverterTest {

    private static Jwt jwt(String sub, Map<String, Object> extraClaims) {
        Jwt.Builder builder = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .subject(sub)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300));
        extraClaims.forEach(builder::claim);
        return builder.build();
    }

    private static DataSource dataSourceReturningRoles(List<String> roles) throws Exception {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenAnswer(inv -> {
            Connection conn = mock(Connection.class);
            PreparedStatement ps = mock(PreparedStatement.class);
            ResultSet rs = mock(ResultSet.class);
            ResultSetMetaData meta = mock(ResultSetMetaData.class);
            when(conn.prepareStatement(anyString())).thenReturn(ps);
            when(ps.executeQuery()).thenReturn(rs);
            when(rs.getMetaData()).thenReturn(meta);
            when(meta.getColumnCount()).thenReturn(1);
            int[] idx = {-1};
            when(rs.next()).thenAnswer(i -> ++idx[0] < roles.size());
            when(rs.getString(1)).thenAnswer(i -> roles.get(idx[0]));
            return conn;
        });
        return ds;
    }

    @Test
    void grantsSuperAdminFromDatabaseEvenWhenJwtLacksRoleClaim() throws Exception {
        SupabaseJwtAuthenticationConverter converter =
                new SupabaseJwtAuthenticationConverter(dataSourceReturningRoles(List.of("SUPER_ADMIN")));

        AbstractAuthenticationToken auth = converter.convert(jwt(UUID.randomUUID().toString(), Map.of()));

        assertThat(auth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_SUPER_ADMIN");
    }

    @Test
    void ignoresStaleJwtSuperAdminClaimWhenDatabaseOnlyHasCustomer() throws Exception {
        SupabaseJwtAuthenticationConverter converter =
                new SupabaseJwtAuthenticationConverter(dataSourceReturningRoles(List.of("CUSTOMER")));

        AbstractAuthenticationToken auth = converter.convert(jwt(
                UUID.randomUUID().toString(),
                Map.of("app_metadata", Map.of("role", "SUPER_ADMIN"), "user_role", "SUPER_ADMIN")
        ));

        assertThat(auth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_CUSTOMER");
    }

    @Test
    void failsClosedWithNoAuthoritiesWhenDatabaseThrowsError() throws Exception {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenThrow(new SQLException("database unavailable"));
        SupabaseJwtAuthenticationConverter converter = new SupabaseJwtAuthenticationConverter(ds);

        AbstractAuthenticationToken auth = converter.convert(jwt(
                UUID.randomUUID().toString(),
                Map.of("app_metadata", Map.of("role", "SUPER_ADMIN"))
        ));

        assertThat(auth.getAuthorities()).isEmpty();
    }

    @Test
    void rejectsNonUuidSubjectWhenDatabaseConfigured() throws Exception {
        SupabaseJwtAuthenticationConverter converter =
                new SupabaseJwtAuthenticationConverter(dataSourceReturningRoles(List.of("SUPER_ADMIN")));

        AbstractAuthenticationToken auth = converter.convert(jwt("not-a-uuid", Map.of()));

        assertThat(auth.getAuthorities()).isEmpty();
    }

    @Test
    void neverTrustsClientEditableUserMetadataWithoutDataSource() {
        SupabaseJwtAuthenticationConverter converter = new SupabaseJwtAuthenticationConverter();

        AbstractAuthenticationToken auth = converter.convert(jwt(
                UUID.randomUUID().toString(),
                Map.of("user_metadata", Map.of("role", "SUPER_ADMIN"))
        ));

        assertThat(auth.getAuthorities()).isEmpty();
    }

    @Test
    void grantsZeroAuthoritiesWhenDatabaseReturnsEmptyForSuspendedOrUnassignedUser() throws Exception {
        SupabaseJwtAuthenticationConverter converter =
                new SupabaseJwtAuthenticationConverter(dataSourceReturningRoles(List.of()));

        AbstractAuthenticationToken auth = converter.convert(jwt(
                UUID.randomUUID().toString(),
                Map.of("app_metadata", Map.of("role", "SUPER_ADMIN"))
        ));

        assertThat(auth.getAuthorities()).isEmpty();
    }

    @Test
    void handlesNonUrlParcelMithraOtpIssuerWithoutCrashingWhenDataSourceIsPresent() throws Exception {
        AppIntegrationProperties properties = new AppIntegrationProperties();
        properties.getAuth().setJwtIssuer("parcel-mithra-api");
        properties.getAuth().setDevTestSharedPortalsEnabled(false);
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("dev-db");
        PortalAccessPolicy policy = new PortalAccessPolicy(properties, env);

        SupabaseJwtAuthenticationConverter converter =
                new SupabaseJwtAuthenticationConverter(dataSourceReturningRoles(List.of("SUPER_ADMIN")), policy);

        AbstractAuthenticationToken auth = converter.convert(jwt(
                UUID.randomUUID().toString(),
                Map.of(
                        "iss", "parcel-mithra-api",
                        "user_role", "SUPER_ADMIN",
                        "app_metadata", Map.of("role", "SUPER_ADMIN", "provider", "mobile_otp")
                )
        ));

        assertThat(auth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_SUPER_ADMIN");
    }
}
