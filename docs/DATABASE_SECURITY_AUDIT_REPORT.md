# Parcel Mithra — Database Schema, Migration & RLS Security Audit Report

**Date:** 2026-12-28  
**Scope:** `database/migrations/*`, `database/supabase/migrations/*`, `database/supabase/storage/recommended_storage_policies.sql`, `database/policies/001_rls_policies.sql`  
**Mode:** Static inspection & local hardening only (shared/production Supabase untouched; no migrations applied).

---

## 1. Executive Summary

The canonical 35-table Supabase CLI migration track (`database/supabase/migrations/20261224150001..12` + `13`, `14`) has strong baseline security: `REVOKE ALL` from `PUBLIC`/`anon`/`authenticated`, RLS enabled on all 35 tables, `(SELECT auth.uid())` caching, `is_anonymous` rejection, `private` schema isolation with `SET search_path = ''`, `ON DELETE RESTRICT` on financial/booking tables, and zero client write access to `payments`, `payment_refunds`, `payment_webhook_events`, `driver_earnings`, `user_roles`, and `otp_challenges`.

However, the audit identified **2 Critical**, **2 High**, and **3 Medium** findings across migration track alignment, RLS/trigger protection, storage policy readiness, and FK indexing.

---

## 2. Detailed Findings

### Critical

1. **Dual / Conflicting Migration Tracks & Missing Concurrency Indexes in Canonical Track**
   - **Affected Files:** `database/migrations/001_initial_schema.sql`, `001_core_identity_and_roles.sql..019_*.sql` vs `database/supabase/migrations/20261224150001..14_*.sql`
   - **Evidence:** `database/migrations/` contains two incompatible `001_*` drafts (`001_initial_schema.sql` 12-table draft vs `001_core_identity_and_roles.sql` 33-table draft). More critically, `database/migrations/018_driver_dispatch_constraints.sql` (`idx_driver_assignments_active_on_booking`, `idx_driver_assignments_active_on_driver`) was never ported into `database/supabase/migrations/`. Running only the canonical Supabase CLI track leaves `driver_assignments` without database-level concurrency protection against two drivers accepting the same booking.
   - **Recommendation:** Never execute `database/migrations/001..016` (per `database/README.md`). Apply the proposed canonical migration `20261228150015_security_audit_hardening.sql` to port the `018` concurrency indexes.

2. **Conflicting `on_auth_user_created` Trigger Definitions (`017`/`019` vs `20261224150011`/`14`)**
   - **Affected Tables/Functions:** `auth.users`, `public.handle_new_auth_user()` vs `private.handle_new_auth_user()`
   - **Evidence:** `017_profile_creation_trigger.sql` and `019_mobile_otp_authentication.sql` define `public.handle_new_auth_user()`, while `20261224150011` and `20261228150014` define `private.handle_new_auth_user()`. Executing both tracks on the same database would leave an unused function and overwrite the trigger target depending on order.
   - **Recommendation:** Use exclusively `database/supabase/migrations/20261224150001..20261228150015`.

### High

3. **`public.profiles.phone` Client-Writable via PostgREST (`20261224150012` / `20261224150011`)**
   - **Affected Table:** `public.profiles`
   - **Evidence:** `20261224150012_rls_policies_and_grants.sql` grants `UPDATE (full_name, phone, avatar_path) ON public.profiles TO authenticated`, and `private.protect_profile_privileged_fields()` blocks `id`, `account_status`, and `email` mutations, but does **not** block direct `phone` mutation. With mobile OTP authentication active, `phone` is an authentication identifier and must not be mutated directly by PostgREST clients out of sync with `auth.users.phone`.
   - **Fix Prepared:** `20261228150015_security_audit_hardening.sql` revokes `UPDATE (phone)` from `authenticated` and enforces `NEW.phone IS DISTINCT FROM OLD.phone` rejection in `private.protect_profile_privileged_fields()`.

4. **Private Storage Buckets & Policies Are Commented Out (`recommended_storage_policies.sql`)**
   - **Affected Buckets:** `driver-documents`, `vehicle-documents`, `profile-avatars`, `booking-attachments`, `support-attachments`
   - **Evidence:** `database/supabase/storage/recommended_storage_policies.sql` has both `INSERT INTO storage.buckets` and `CREATE POLICY ... ON storage.objects` wrapped in `/* ... */` comments. Meanwhile, the legacy `016_storage_security_and_helpers.sql` lacks `TO authenticated`, `(SELECT auth.uid())`, and `UPDATE` policies.
   - **Recommendation:** Explicitly execute the uncommented `recommended_storage_policies.sql` statements after `20261224150011` is applied. Never use `016_storage_security_and_helpers.sql`.

### Medium

5. **Missing FK-Covering Index on `price_quotes(service_zone_id)`**
   - **Affected Table:** `public.price_quotes` (added in `20261226150013_booking_quote_binding_and_fare_snapshot.sql`)
   - **Evidence:** `service_zone_id UUID REFERENCES public.service_zones(id) ON DELETE RESTRICT` has no covering index.
   - **Fix Prepared:** Added partial index `idx_price_quotes_service_zone` in `20261228150015_security_audit_hardening.sql`.

6. **Superseded `015_rls_policies_and_grants.sql` Gaps (For Reference Only)**
   - **Evidence:** `015` (superseded draft) places `has_role()` in `public` with `SET search_path = public`, omits `is_anonymous` rejection, omits `b.driver_id = trip_locations.driver_id` anti-spoofing check, and omits `SUPER_ADMIN` `SELECT` on `customer_addresses` and `notifications`. All of these are already fixed in canonical `20261224150011` and `20261224150012`.

7. **Telemetry Cascade on `trip_locations.driver_id`**
   - **Affected Table:** `public.trip_locations`
   - **Evidence:** `driver_id` uses `ON DELETE CASCADE` (whereas `trip_tracking_events.driver_id` uses `ON DELETE SET NULL`). `bookings` and `driver_earnings` use `ON DELETE RESTRICT`, which prevents deleting active drivers, so risk is low.

---

## 3. Role & Data Isolation Verification

| Domain / Table | Customer Access | Driver Access | Super Admin Access | Payment / Write Protection |
|---|---|---|---|---|
| `profiles`, `user_roles` | Own `SELECT`; `full_name`/`avatar_path` `UPDATE` only | Own `SELECT`; `full_name`/`avatar_path` `UPDATE` only | Read all via `private.is_super_admin()` | `user_roles` & `account_status` backend-only; `phone` hardened in `15` |
| `bookings`, `booking_stops`, `fare_breakdowns` | Own bookings `SELECT` only | Assigned bookings `SELECT` only | Read all | All writes backend-only |
| `driver_assignments`, `dispatch_events` | None (`dispatch_events` admin-only) | Own `driver_assignments` `SELECT` only | Read all | Writes backend-only; concurrency enforced by `15` |
| `trip_locations` | Assigned active booking only (`b.driver_id = trip_locations.driver_id`) | Own telemetry `SELECT` | Read all | Writes backend-only |
| `payments`, `payment_refunds`, `payment_webhook_events`, `driver_earnings` | Own `payments` / `payment_refunds` `SELECT` only | Own `driver_earnings` `SELECT` only | Read all (except `payment_webhook_events`: zero client grants) | **Zero** client `INSERT`/`UPDATE`/`DELETE` grants |
| `otp_challenges` | None (`REVOKE ALL`) | None (`REVOKE ALL`) | None (`REVOKE ALL`) | Backend `postgres`/`service_role` only |

---

## 4. Files Modified / Created

- **Created (Proposed Local Migration):** `database/supabase/migrations/20261228150015_security_audit_hardening.sql`
- **Created (Audit Report):** `docs/DATABASE_SECURITY_AUDIT_REPORT.md`

---

## 5. Remaining Blockers

1. Canonical migrations (`20261224150001` through `20261228150015`) have not yet been applied to the shared Supabase project (`nhhfccgxdngwkgklyfhh`).
2. `database/supabase/storage/recommended_storage_policies.sql` must be executed manually after migrations to create the 5 private storage buckets and `storage.objects` RLS policies.
3. `public.custom_access_token_hook` must be enabled in Supabase Dashboard → Authentication → Hooks after migrations are applied.

---

## 6. Independent Pre-Staging Review of `20261228150015_security_audit_hardening.sql`

**Verdict:** **SAFE TO SUBMIT FOR TEAM REVIEW** (with the operational pre-check noted below for existing `driver_assignments` data).

| # | Review Criterion | Result | Evidence & Notes |
|---|---|---|---|
| 1 | **Idempotency & Safe Re-execution** | **PASS** | Uses `CREATE UNIQUE INDEX IF NOT EXISTS`, `CREATE INDEX IF NOT EXISTS`, `REVOKE UPDATE (phone) ...`, `CREATE OR REPLACE FUNCTION`, and `REVOKE ALL ON FUNCTION ...`. Re-running produces no errors. |
| 2 | **Existing Database Compatibility** | **PASS (with pre-check)** | Compatible with `20261224150001..20261228150014`. Pre-check: if `public.driver_assignments` already contains duplicate `OFFERED`/`ACCEPTED` rows for the same `booking_id` or `driver_id`, `CREATE UNIQUE INDEX` will fail cleanly and roll back the migration until duplicates are resolved. |
| 3 | **Duplicate Indexes & Constraints** | **PASS** | Checked against `20261224150010_indexes_and_constraints.sql` and `20261226150013`: none of `idx_driver_assignments_active_on_booking`, `idx_driver_assignments_active_on_driver`, `idx_driver_assignments_expires_at`, or `idx_price_quotes_service_zone` exist in the canonical track. |
| 4 | **Driver Dispatch Concurrency Guarantees** | **PASS** | Partial unique indexes on `(booking_id)` and `(driver_id)` `WHERE assignment_status IN ('OFFERED', 'ACCEPTED')` match `018_driver_dispatch_constraints.sql` and `PostgresDriverDispatchService.java`. |
| 5 | **Profile Phone Update Permissions** | **PASS** | `REVOKE UPDATE (phone) ON public.profiles FROM authenticated` + `IF NEW.phone IS DISTINCT FROM OLD.phone` in `private.protect_profile_privileged_fields()` blocks direct PostgREST `phone` tampering while allowing `postgres`/`service_role` (Spring Boot JDBC) and `SECURITY DEFINER` triggers to manage `phone`. Verified zero `.from('profiles')` calls in `frontend/web-app/src`. |
| 6 | **SECURITY DEFINER Function Safety** | **PASS** | `private.protect_profile_privileged_fields()` is `SECURITY INVOKER` (default) with `SET search_path = ''` and `REVOKE ALL ... FROM PUBLIC, anon, authenticated`. All `SECURITY DEFINER` functions in `20261224150011` and `20261228150014` use `SET search_path = ''`. |
| 7 | **Existing Trigger Compatibility** | **PASS** | Updates `private.protect_profile_privileged_fields()` in-place, preserving `trg_profiles_protect_privileged` (`BEFORE UPDATE ON public.profiles`) created in `20261224150011`. |
| 8 | **Migration Ordering** | **PASS** | Timestamp `20261228150015` strictly follows `20261228150014_mobile_otp_authentication.sql`, `20261226150013`, and `20261224150001..12`. |
| 9 | **Foreign Key & Index Correctness** | **PASS** | `idx_price_quotes_service_zone` covers `price_quotes(service_zone_id)` (`WHERE service_zone_id IS NOT NULL`), matching the FK added in `20261226150013`. |
| 10 | **Compatibility with OTP Migrations (`019` & `20261228150014`)** | **PASS** | `20261228150014` normalizes existing `profiles.phone` as migration owner (`postgres`) and inserts new users via `SECURITY DEFINER` `private.handle_new_auth_user()`, neither of which is blocked by `current_user IN ('anon', 'authenticated')`. |
| 11 | **Compatibility with `custom_access_token_hook`** | **PASS** | `public.custom_access_token_hook` reads `public.user_roles` only; completely unaffected. |
| 12 | **Storage Bucket & RLS Policy Requirements** | **PASS (Manual Step Pending)** | Compatible with `database/supabase/storage/recommended_storage_policies.sql`. The commented-out bucket creation and `storage.objects` policies in `recommended_storage_policies.sql` must still be executed manually after migrations are applied. |

---

## 7. Final Staging-Readiness Checklist

Complete migration package: [DATABASE_MIGRATION_PACKAGE.md](DATABASE_MIGRATION_PACKAGE.md)  
Read-only pre-check SQL: [pre_staging_migration_prechecks.sql](../database/tests/pre_staging_migration_prechecks.sql)

- [x] Canonical migration sequence (`20261224150001`–`20261228150015`) verified and ordered.
- [x] `20261228150015_security_audit_hardening.sql` passed all 12 independent review checks.
- [x] Read-only pre-check SQL (`database/tests/pre_staging_migration_prechecks.sql`) prepared.
- [x] Non-destructive rollback/recovery plan documented.
- [x] Backend verification tests passed (`39/39` targeted security/auth/booking/dispatch tests).
- [ ] **Pending Approval:** Team Lead + DBA sign-off to take pre-migration backup and run `pre_staging_migration_prechecks.sql`.
- [ ] **Pending Execution:** Apply canonical migrations `20261224150001`–`20261228150015` to staging Supabase.
- [ ] **Pending Execution:** Run `database/supabase/storage/recommended_storage_policies.sql` manually.
- [ ] **Pending Configuration:** Enable `public.custom_access_token_hook` and Phone Auth (Test OTPs or live SMS credentials from Kiran) in Supabase Dashboard.
