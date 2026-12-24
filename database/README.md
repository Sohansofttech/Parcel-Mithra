# PARCEL MITHRA — Database Directory

Shared **Supabase PostgreSQL 17** schema for all three portals (`CUSTOMER`, `DRIVER`, `SUPER_ADMIN`).

Target Project: `nhhfccgxdngwkgklyfhh` (`ap-south-1`, Mumbai, India)

> **Safety Notice:**
> - Migrations are **NOT** executed automatically by Spring Boot (`spring.jpa.hibernate.ddl-auto=validate`).
> - Do **NOT** execute DDL against the live Supabase project without team review and explicit approval.
> - `001_initial_schema.sql` and `policies/001_rls_policies.sql` are the **superseded v0 foundation drafts**. Do **NOT** run them alongside the modular `001_core_identity_and_roles.sql` .. `016_storage_security_and_helpers.sql` suite.

## Modular Shared Migration Sequence (v1)

Apply strictly in order after approval:

1. `migrations/001_core_identity_and_roles.sql` — `profiles`, `user_roles`, enums, `set_updated_at()`
2. `migrations/002_customer_profiles_and_addresses.sql` — `customer_profiles`, `customer_addresses`
3. `migrations/003_driver_profiles_and_documents.sql` — `driver_profiles`, `driver_documents`, `driver_verifications`
4. `migrations/004_vehicle_fleet_and_categories.sql` — `vehicle_categories`, `vehicles`, `vehicle_documents`
5. `migrations/005_service_zones_and_coverage.sql` — `service_zones`, `service_zone_coverage`
6. `migrations/006_booking_and_booking_history.sql` — `bookings`, `booking_stops`, `booking_status_history`
7. `migrations/007_pricing_and_quotes.sql` — `pricing_rules`, `price_quotes`, `fare_breakdowns`
8. `migrations/008_dispatch_and_assignments.sql` — `driver_assignments`, `dispatch_events`
9. `migrations/009_trip_tracking.sql` — `trip_tracking_events`, `trip_locations`
10. `migrations/010_payments_and_refunds.sql` — `payments`, `payment_refunds`, `payment_webhook_events`
11. `migrations/011_support_and_disputes.sql` — `support_tickets`, `support_messages`, `disputes`
12. `migrations/012_notifications_and_announcements.sql` — `notifications`, `announcements`
13. `migrations/013_admin_audit_and_system_settings.sql` — `admin_audit_logs`, `system_settings`, `idempotency_keys`
14. `migrations/014_indexes_and_constraints.sql` — Performance & lookup indexes
15. `migrations/015_rls_policies_and_grants.sql` — `public.has_role()` helper + least-privilege RLS on all 33 tables
16. `migrations/016_storage_security_and_helpers.sql` — 5 private storage buckets + folder-scoped access policies

## Documentation

- [ER Diagram & Table Relationships](../docs/database/er-diagram.md)
- [Schema Plan](../docs/database/schema-plan.md)
- [Migration Execution Guide](../docs/database/migrations-guide.md)
