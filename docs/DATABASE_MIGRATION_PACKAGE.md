# Parcel Mithra — Database Migration Package (Team Review)

**Target:** Supabase PostgreSQL 17 (`nhhfccgxdngwkgklyfhh`, `ap-south-1`)  
**Status:** Review-ready local package — **NOT applied to shared Supabase**  
**Source of Truth:** `database/supabase/migrations/` (Do **NOT** execute `database/migrations/001..019` alongside this track).

---

## 1. Exact Canonical Migration Order & Dependencies

Execute strictly in filename timestamp order:

| Order | Migration File | Purpose & Dependencies |
|---|---|---|
| 1 | `20261224150001_schemas_extensions_and_types.sql` | `private` schema, `pgcrypto`, 12 ENUMs. |
| 2 | `20261224150002_identity_and_roles.sql` | `profiles`, `user_roles`, `admin_audit_logs`. Depends on `01` & `auth.users`. |
| 3 | `20261224150003_customers_and_addresses.sql` | `customer_profiles`, `customer_addresses`. Depends on `02`. |
| 4 | `20261224150004_drivers_and_kyc.sql` | `driver_profiles`, `driver_documents`, `driver_verifications`. Depends on `02`. |
| 5 | `20261224150005_fleet_and_zones.sql` | `vehicle_categories`, `vehicles`, `vehicle_documents`, `service_zones`, `service_zone_coverage`. Depends on `04`. |
| 6 | `20261224150006_bookings_and_pricing.sql` | `bookings`, `booking_stops`, `booking_status_history`, `pricing_rules`, `price_quotes`, `fare_breakdowns`. Depends on `03`, `04`, `05`. |
| 7 | `20261224150007_dispatch_and_tracking.sql` | `driver_assignments`, `dispatch_events`, `trip_tracking_events`, `trip_locations`. Depends on `04`, `05`, `06`. |
| 8 | `20261224150008_payments_earnings_and_reviews.sql` | `payments`, `payment_refunds`, `payment_webhook_events`, `driver_earnings`, `reviews`. Depends on `03`, `04`, `06`. |
| 9 | `20261224150009_support_notifications_platform.sql` | `support_tickets`, `support_messages`, `disputes`, `notifications`, `announcements`, `system_settings`, `idempotency_keys`. Depends on `02`, `05`, `06`, `08`. |
| 10 | `20261224150010_indexes_and_constraints.sql` | Operational, partial, and FK-covering indexes across all 35 tables. |
| 11 | `20261224150011_functions_triggers_and_auth_hook.sql` | `private` helpers, `updated_at` & protection triggers, `private.handle_new_auth_user`, `public.custom_access_token_hook`. |
| 12 | `20261224150012_rls_policies_and_grants.sql` | `REVOKE ALL`, least-privilege grants, RLS enabled & policies on all 35 tables. |
| 13 | `20261226150013_booking_quote_binding_and_fare_snapshot.sql` | Quote snapshot columns on `price_quotes`/`fare_breakdowns` and 1:1 `bookings.price_quote_id` binding. |
| 14 | `20261228150014_mobile_otp_authentication.sql` | `private.normalize_phone_e164()`, phone normalization on `profiles`, updated `private.handle_new_auth_user()`, backend-only `public.otp_challenges`. |
| 15 | `20261228150015_security_audit_hardening.sql` | Ported `driver_assignments` concurrency unique indexes, `profiles.phone` write protection, `idx_price_quotes_service_zone`. |

---

## 2. Read-Only Pre-Check SQL

Run [pre_staging_migration_prechecks.sql](file:///c:/Users/Manoj%20Kumar%20M/OneDrive/Desktop/Parcel-Mithra/database/tests/pre_staging_migration_prechecks.sql) before applying any migration:
- **Checks 1–2**: Must return `0` rows (no duplicate active `driver_assignments` per booking or driver).
- **Checks 3–4**: Verify no legacy `public.handle_new_auth_user` or `public.has_role` conflicts exist.
- **Checks 5–8**: Confirm existing tables, indexes, `profiles` privileges, and zero phone normalization collisions.

---

## 3. Manual Storage Bucket & RLS Setup (Separate Step)

After migrations `01`–`15` succeed:
1. Open [recommended_storage_policies.sql](file:///c:/Users/Manoj%20Kumar%20M/OneDrive/Desktop/Parcel-Mithra/database/supabase/storage/recommended_storage_policies.sql).
2. Uncomment **STEP 1** (creates 5 private buckets: `driver-documents`, `vehicle-documents`, `profile-avatars`, `booking-attachments`, `support-attachments`).
3. Uncomment **STEP 2** (creates `SELECT`, `INSERT`, and `UPDATE` policies on `storage.objects` scoped to `(storage.foldername(name))[1] = (SELECT auth.uid())::TEXT OR private.is_super_admin()`).
4. Execute manually in Supabase SQL Editor.

---

## 4. Staging Execution Checklist

1. **Backup**: Take a manual Supabase database snapshot/backup before any DDL.
2. **Pre-checks**: Run `database/tests/pre_staging_migration_prechecks.sql` (read-only) and verify 0 blocking rows.
3. **Apply Migrations**: Run `20261224150001` through `20261228150015` in exact order (`supabase db push` or SQL Editor).
4. **Storage Setup**: Execute `recommended_storage_policies.sql` (buckets + `storage.objects` policies).
5. **Auth Hook & Phone Auth**:
   - Enable **Custom Access Token Hook** (`public.custom_access_token_hook`) in **Authentication → Hooks**.
   - Enable **Authentication → Providers → Phone** (with Test Phone Numbers for staging or live SMS credentials from Kiran).
6. **Post-Migration Verification**:
   - Re-run `pre_staging_migration_prechecks.sql` to confirm `otp_challenges` RLS, `driver_assignments` unique indexes, `idx_price_quotes_service_zone`, and revoked `profiles.phone` update grant.
   - Start Spring Boot with `dev-db` / staging profile (`ddl-auto: validate`) and verify startup + `/api/v1/health` + OTP login/registration.

---

## 5. Rollback / Recovery Plan

- **Before Execution**: Restore from the pre-migration Supabase snapshot if a full schema revert is needed.
- **Targeted Non-Destructive Revert for Migrations `14` & `15`** (preserves all user data):
  ```sql
  -- Revert 20261228150015 index/grant additions if required
  DROP INDEX IF EXISTS public.idx_price_quotes_service_zone;
  DROP INDEX IF EXISTS public.idx_driver_assignments_expires_at;
  DROP INDEX IF EXISTS public.idx_driver_assignments_active_on_driver;
  DROP INDEX IF EXISTS public.idx_driver_assignments_active_on_booking;
  -- Note: Keep profiles.phone protection unless explicitly rolling back OTP auth.

  -- Revert 20261228150014 otp_challenges (only if no audit retention needed)
  DROP TABLE IF EXISTS public.otp_challenges;
  ```
- **Never** run `rollback_35_table_guidance.sql` on staging/production with real user data (it drops all 35 tables).

---

## 6. Operations Requiring DBA / Team-Lead Approval

| Operation | Approver Required |
|---|---|
| Applying `20261224150001..20261228150015` to shared/staging/production Supabase | **Team Lead + DBA** |
| Resolving any pre-existing duplicate `driver_assignments` rows (if Pre-checks 1–2 return rows) | **DBA / Backend Lead** |
| Resolving any duplicate `profiles.phone` collisions (if Pre-check 8 returns rows) | **DBA / Team Lead** |
| Creating private storage buckets & executing `recommended_storage_policies.sql` | **Team Lead / Infra** |
| Enabling `public.custom_access_token_hook` & configuring live SMS provider credentials | **Team Lead (Kiran)** |
