# PARCEL MITHRA — Database Directory (Canonical 35-Table Schema)

Shared **Supabase PostgreSQL 17** database for all three portals (`CUSTOMER`, `DRIVER`, `SUPER_ADMIN`).

Target Project: `nhhfccgxdngwkgklyfhh` (`ap-south-1`, Mumbai, India)
Status: **Canonical design complete & statically validated — NOT yet executed on Supabase.**

## Source of Truth (Use ONLY One of These)

- **Supabase CLI (versioned migrations):** `database/supabase/migrations/20261224150001..12_*.sql`
- **Manual Supabase SQL Editor (single atomic transaction):** `database/manual/parcel_mithra_canonical_35_table_consolidated.sql`
- **Manual Storage buckets & policies (run after migrations):** `database/supabase/storage/recommended_storage_policies.sql`
- **Rollback reference (commented out, destructive):** `database/manual/rollback_35_table_guidance.sql`

> **Do NOT execute superseded drafts:**
> - `database/migrations/001_initial_schema.sql` & `database/policies/001_rls_policies.sql` (legacy v0 12-table drafts)
> - `database/migrations/001_core_identity_and_roles.sql`..`016_*.sql` (earlier unhardened 33-table drafts)
> - `database/archive/12table_draft/` (archived hardened 12-table draft)
>
> Spring Boot uses `spring.jpa.hibernate.ddl-auto=validate` and never mutates the database automatically.

## Canonical 35-Table Migration Sequence

1. `20261224150001_schemas_extensions_and_types.sql` — `private` schema, `pgcrypto`, 12 ENUMs
2. `20261224150002_identity_and_roles.sql` — `profiles`, `user_roles`, `admin_audit_logs`
3. `20261224150003_customers_and_addresses.sql` — `customer_profiles`, `customer_addresses`
4. `20261224150004_drivers_and_kyc.sql` — `driver_profiles`, `driver_documents`, `driver_verifications`
5. `20261224150005_fleet_and_zones.sql` — `vehicle_categories`, `vehicles`, `vehicle_documents`, `service_zones`, `service_zone_coverage`
6. `20261224150006_bookings_and_pricing.sql` — `bookings`, `booking_stops`, `booking_status_history`, `pricing_rules`, `price_quotes`, `fare_breakdowns`
7. `20261224150007_dispatch_and_tracking.sql` — `driver_assignments`, `dispatch_events`, `trip_tracking_events`, `trip_locations`
8. `20261224150008_payments_earnings_and_reviews.sql` — `payments`, `payment_refunds`, `payment_webhook_events`, `driver_earnings`, `reviews`
9. `20261224150009_support_notifications_platform.sql` — `support_tickets`, `support_messages`, `disputes`, `notifications`, `announcements`, `system_settings`, `idempotency_keys`
10. `20261224150010_indexes_and_constraints.sql` — Operational, partial & FK-covering indexes
11. `20261224150011_functions_triggers_and_auth_hook.sql` — `private` helpers, triggers, safe signup provisioning, `public.custom_access_token_hook`
12. `20261224150012_rls_policies_and_grants.sql` — `REVOKE ALL`, least-privilege grants, RLS on all 35 tables

## Documentation

- [Canonical Schema Reconciliation](../docs/database/canonical-schema-reconciliation.md)
- [ER Diagram & Relationships](../docs/database/er-diagram.md)
- [Migration Execution Guide](../docs/database/migrations-guide.md)
- [Auth, Custom Access Token Hook & RLS](../docs/security/auth-and-rls.md)
