# PARCEL MITHRA — Migration Execution & Safety Guide

> **Current Status:** Migrations `001`–`016` are **CREATED AND REVIEWED IN GIT**, and have **NOT** been executed against the live Supabase project (`nhhfccgxdngwkgklyfhh`).

## Pre-Execution Checklist

1. Reinspect live Supabase tables and migration history via Supabase Dashboard or MCP plugin.
2. Confirm team agreement (Member 4, Member 5, Member 6) on shared entities and column names.
3. Confirm you are **NOT** running the superseded v0 drafts (`001_initial_schema.sql`, `policies/001_rls_policies.sql`).
4. Run inside a transaction per file or via Supabase CLI `supabase db push` in a staging/dev branch first.

## Execution Order

Run strictly in numeric order:

`001_core_identity_and_roles.sql` → `002_customer_profiles_and_addresses.sql` → `003_driver_profiles_and_documents.sql` → `004_vehicle_fleet_and_categories.sql` → `005_service_zones_and_coverage.sql` → `006_booking_and_booking_history.sql` → `007_pricing_and_quotes.sql` → `008_dispatch_and_assignments.sql` → `009_trip_tracking.sql` → `010_payments_and_refunds.sql` → `011_support_and_disputes.sql` → `012_notifications_and_announcements.sql` → `013_admin_audit_and_system_settings.sql` → `014_indexes_and_constraints.sql` → `015_rls_policies_and_grants.sql` → `016_storage_security_and_helpers.sql`

## Connecting Spring Boot After Migration

1. Open Supabase Dashboard → Project `nhhfccgxdngwkgklyfhh` → **Connect**.
2. Copy the exact JDBC connection details (use **Session Pooler** on IPv4-only environments with `?sslmode=require`).
3. Set `SUPABASE_DB_URL`, `SUPABASE_DB_USERNAME`, `SUPABASE_DB_PASSWORD`, `SUPABASE_JWT_ISSUER_URI`, and `SUPABASE_JWKS_URI` in `backend/logistics-api/.env`.
4. Start the backend with `--spring.profiles.active=dev-db`.
5. Verify `GET /api/v1/health` reports `"databaseStatus":"CONNECTED"` and `"authStatus":"CONFIGURED"`.

> **Never** use `spring.jpa.hibernate.ddl-auto=update` in production.
