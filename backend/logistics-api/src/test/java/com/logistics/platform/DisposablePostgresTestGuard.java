package com.logistics.platform;

import com.zaxxer.hikari.HikariDataSource;

import javax.sql.DataSource;
import java.net.URI;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Set;

/**
 * Fail-closed safety guard for gated PostgreSQL integration tests.
 * Ensures integration tests only connect to an explicitly configured,
 * local loopback, disposable test database and never to Supabase,
 * production, or shared databases inherited from {@code .env}.
 */
final class DisposablePostgresTestGuard {

    private static final String JDBC_POSTGRES_PREFIX = "jdbc:postgresql://";
    private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "::1", "[::1]");

    private DisposablePostgresTestGuard() {
    }

    static String requireDisposableTestDbUrl(String rawUrl, String envVarName) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalStateException(
                    envVarName + " must be set to an isolated local disposable PostgreSQL test URL " +
                    "(e.g. jdbc:postgresql://localhost:5432/parcel_mithra_test)."
            );
        }

        String trimmed = rawUrl.trim();
        if (!trimmed.startsWith(JDBC_POSTGRES_PREFIX)) {
            throw new IllegalStateException(
                    envVarName + " must start with '" + JDBC_POSTGRES_PREFIX + "'."
            );
        }

        URI uri;
        try {
            uri = URI.create(trimmed.substring("jdbc:".length()));
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Malformed " + envVarName + ": " + ex.getMessage(), ex);
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalStateException(
                    envVarName + " must specify a single valid loopback host."
            );
        }

        String normalizedHost = host.toLowerCase(Locale.ROOT);
        if (normalizedHost.contains("supabase")) {
            throw new IllegalStateException(
                    "Refusing to run integration tests against Supabase host: " + host
            );
        }
        if (!LOOPBACK_HOSTS.contains(normalizedHost)) {
            throw new IllegalStateException(
                    "Refusing to run integration tests against non-loopback host: " + host +
                    ". Only localhost / 127.0.0.1 / ::1 disposable test databases are permitted."
            );
        }

        String rawPath = uri.getPath();
        String dbName = rawPath != null && rawPath.startsWith("/") ? rawPath.substring(1) : rawPath;
        if (dbName == null || dbName.isBlank() || dbName.contains("/")) {
            throw new IllegalStateException(
                    envVarName + " must specify a single dedicated test database name."
            );
        }
        String lowerDbName = dbName.toLowerCase(Locale.ROOT);
        if ("postgres".equals(lowerDbName) || !lowerDbName.contains("test")) {
            throw new IllegalStateException(
                    "Refusing to run integration tests against non-test database '" + dbName +
                    "'. Database name must explicitly contain 'test' (e.g. parcel_mithra_test)."
            );
        }

        return trimmed;
    }

    static void assertDataSourceIsDisposable(DataSource dataSource, String envVarName) {
        if (dataSource instanceof HikariDataSource hikari) {
            requireDisposableTestDbUrl(hikari.getJdbcUrl(), envVarName + " (HikariDataSource.jdbcUrl)");
        }
        try (Connection connection = dataSource.getConnection()) {
            String metaUrl = connection.getMetaData().getURL();
            requireDisposableTestDbUrl(metaUrl, envVarName + " (Connection.metaData.URL)");
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to verify DataSource JDBC URL safety: " + ex.getMessage(), ex);
        }
    }
}
