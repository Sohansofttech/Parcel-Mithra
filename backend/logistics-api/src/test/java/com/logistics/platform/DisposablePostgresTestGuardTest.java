package com.logistics.platform;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DisposablePostgresTestGuardTest {

    @Test
    void rejectsMissingOrBlankUrl() {
        IllegalStateException nullEx = assertThrows(IllegalStateException.class,
                () -> DisposablePostgresTestGuard.requireDisposableTestDbUrl(null, "TRACKING_IT_DB_URL"));
        assertTrue(nullEx.getMessage().contains("TRACKING_IT_DB_URL"));

        IllegalStateException blankEx = assertThrows(IllegalStateException.class,
                () -> DisposablePostgresTestGuard.requireDisposableTestDbUrl("   ", "DISPATCH_IT_DB_URL"));
        assertTrue(blankEx.getMessage().contains("DISPATCH_IT_DB_URL"));
    }

    @Test
    void rejectsSupabaseUrl() {
        IllegalStateException directEx = assertThrows(IllegalStateException.class,
                () -> DisposablePostgresTestGuard.requireDisposableTestDbUrl(
                        "jdbc:postgresql://db.nhhfccgxdngwkgklyfhh.supabase.co:5432/postgres?sslmode=require",
                        "TRACKING_IT_DB_URL"
                ));
        assertTrue(directEx.getMessage().contains("Supabase"));

        IllegalStateException poolerEx = assertThrows(IllegalStateException.class,
                () -> DisposablePostgresTestGuard.requireDisposableTestDbUrl(
                        "jdbc:postgresql://aws-0-ap-south-1.pooler.supabase.com:6543/parcel_mithra_test",
                        "TRACKING_IT_DB_URL"
                ));
        assertTrue(poolerEx.getMessage().contains("Supabase"));
    }

    @Test
    void rejectsRemoteNonLoopbackHostAndMultiHostUrls() {
        IllegalStateException remoteEx = assertThrows(IllegalStateException.class,
                () -> DisposablePostgresTestGuard.requireDisposableTestDbUrl(
                        "jdbc:postgresql://prod-db.internal:5432/parcel_mithra_test",
                        "TRACKING_IT_DB_URL"
                ));
        assertTrue(remoteEx.getMessage().contains("non-loopback"));

        assertThrows(IllegalStateException.class,
                () -> DisposablePostgresTestGuard.requireDisposableTestDbUrl(
                        "jdbc:postgresql://localhost,evil.example.com:5432/parcel_mithra_test",
                        "TRACKING_IT_DB_URL"
                ));
    }

    @Test
    void rejectsNonTestDatabaseNameOnLocalhost() {
        IllegalStateException defaultDbEx = assertThrows(IllegalStateException.class,
                () -> DisposablePostgresTestGuard.requireDisposableTestDbUrl(
                        "jdbc:postgresql://localhost:5432/postgres",
                        "TRACKING_IT_DB_URL"
                ));
        assertTrue(defaultDbEx.getMessage().contains("non-test database"));
    }

    @Test
    void rejectsMalformedUrl() {
        assertThrows(IllegalStateException.class,
                () -> DisposablePostgresTestGuard.requireDisposableTestDbUrl(
                        "not-a-jdbc-url",
                        "TRACKING_IT_DB_URL"
                ));

        assertThrows(IllegalStateException.class,
                () -> DisposablePostgresTestGuard.requireDisposableTestDbUrl(
                        "jdbc:postgresql://localhost:notaport/parcel_mithra_test",
                        "TRACKING_IT_DB_URL"
                ));
    }

    @Test
    void acceptsLocalDisposableTestDatabaseUrl() {
        String url1 = "jdbc:postgresql://localhost:5432/parcel_mithra_test";
        assertEquals(url1, DisposablePostgresTestGuard.requireDisposableTestDbUrl(url1, "TRACKING_IT_DB_URL"));

        String url2 = "jdbc:postgresql://127.0.0.1:5432/dispatch_test?sslmode=disable";
        assertEquals(url2, DisposablePostgresTestGuard.requireDisposableTestDbUrl(url2, "DISPATCH_IT_DB_URL"));
    }
}
