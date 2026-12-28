# PARCEL MITHRA — Canonical Database Schema Reconciliation (Audit & Design)

Target Supabase Project: **PARCEL MITHRA** (`nhhfccgxdngwkgklyfhh`, PostgreSQL 17, `ap-south-1` Mumbai)
Branch Audited: `feature/member-3-super-admin-portal` (HEAD `e4d06ee`)
Status: **DESIGN & RECONCILIATION COMPLETE — NO SQL EXECUTED, NO PRODUCTION SCRIPT GENERATED**

> [!IMPORTANT]
> Per team safety policy, **all existing migration files remain unchanged** until Members 1–6 approve this canonical design. Do **not** execute any migration set against `nhhfccgxdngwkgklyfhh` until reconciliation is signed off.

---

## 1. Repository Audit Summary (What Exists Today)

### Java Backend Database Access
- **JPA `@Entity` classes:** `0`
- **Spring Data `JpaRepository` interfaces:** `0`
- **Direct JDBC classes:** `1` — [PostgresAdminQueryService.java](../../backend/logistics-api/src/main/java/com/logistics/platform/admin/service/PostgresAdminQueryService.java) (lines 1–836, using `JdbcTemplate`)
- **Database profiles:** `application-dev-db.yml` and `application-prod.yml` (`ddl-auto: validate`, HikariCP, `sslmode=require`)
- **JWT role mapping:** [SupabaseJwtAuthenticationConverter.java](../../backend/logistics-api/src/main/java/com/logistics/platform/security/SupabaseJwtAuthenticationConverter.java) reads `app_metadata.role` with fallback to `user_role`

### Three Coexisting Draft Migration Sets (Conflict Source)

| Set | Path | Files | Tables | Enums | Policies | Matches Java Backend? |
| --- | --- | ---: | ---: | ---: | ---: | --- |
| `v0_legacy` | `database/migrations/001_initial_schema.sql` + `database/policies/001_rls_policies.sql` | 2 | 12 | 11 | 14 | **NO** (5/18 names, incompatible columns) |
| `v1_12table_supabase_cli` | `database/supabase/migrations/20261224140001..5_*.sql` (+ `database/manual/parcel_mithra_initial_schema_consolidated.sql`) | 5 | 12 | 11 | 17 | **NO** (security-hardened v0 baseline only) |
| `v1_33table_member3` | `database/migrations/001_core_identity_and_roles.sql` .. `016_storage_security_and_helpers.sql` | 16 | 33 | 11 | 45 | **YES — 18/18 tables & columns match** |

**Recommendation:** Adopt the **expanded 33-table schema + 2 missing tables from the 12-table baseline (`driver_earnings` and `reviews`) = 35-table Canonical Schema**, upgraded with all security hardening developed in `v1_12table_supabase_cli` (`private` schema, `SET search_path = ''`, `TO authenticated`, `(SELECT auth.uid())`, `REVOKE ALL` baseline, column-level grants, `auth.users` signup trigger, anti-spoofing tracking checks, and privileged-field triggers).

---

## 2. Complete Backend-to-Database Mapping (`PostgresAdminQueryService.java`)

Every table accessed by Java `JdbcTemplate` queries (all **18 / 18** exist in the 33-table schema):

| # | Table Queried by Java | Operations | Key Columns Expected by Java | In 12-Table? | In 33-Table? |
| ---: | --- | --- | --- | :---: | :---: |
| 1 | `public.profiles` | SELECT, UPDATE | `id`, `full_name`, `email`, `phone`, `account_status` (`::public.account_status`) | Name only* | **YES** |
| 2 | `public.customer_profiles` | SELECT | `id`, `user_id`, `customer_type`, `company_name`, `gst_number`, `default_city`, `billing_address`, `created_at` | NO (`customers`) | **YES** |
| 3 | `public.driver_profiles` | SELECT, UPDATE | `id`, `user_id`, `license_number`, `kyc_status` (`::public.kyc_status`), `availability_status`, `operating_city`, `rating_avg`, `completed_trips_count`, `is_active`, `created_at` | NO (`drivers`) | **YES** |
| 4 | `public.driver_documents` | SELECT, UPDATE | `id`, `driver_id`, `document_type`, `storage_bucket`, `storage_path`, `mime_type`, `file_size_bytes`, `verification_status` (`::public.kyc_status`), `rejection_reason`, `reviewed_by`, `reviewed_at`, `created_at` | NO | **YES** |
| 5 | `public.driver_verifications` | INSERT | `driver_id`, `document_id`, `previous_status`, `new_status`, `reason`, `reviewed_by`, `reviewed_at` | NO | **YES** |
| 6 | `public.vehicles` | SELECT | `id`, `driver_id`, `category_id`, `registration_number`, `make`, `model`, `payload_capacity_kg`, `compliance_status`, `is_available`, `is_active`, `created_at` | Name only* | **YES** |
| 7 | `public.vehicle_categories` | SELECT | `id`, `code`, `display_name`, `description`, `max_payload_kg`, `cargo_length_ft`, `cargo_width_ft`, `cargo_height_ft`, `sort_order`, `is_active` | NO | **YES** |
| 8 | `public.service_zones` | SELECT | `id`, `code`, `name`, `city`, `state`, `center_latitude`, `center_longitude`, `radius_km`, `is_active` | NO | **YES** |
| 9 | `public.bookings` | SELECT | `id`, `booking_number`, `customer_id`, `driver_id`, `vehicle_id`, `vehicle_category_id`, `status`, `goods_description`, `estimated_distance_km`, `quoted_amount_inr`, `final_amount_inr`, `created_at` | Name only* | **YES** |
| 10 | `public.booking_stops` | SELECT | `id`, `booking_id`, `stop_type`, `sequence_order`, `address_line`, `contact_name`, `contact_phone`, `latitude`, `longitude` | NO (`booking_locations`) | **YES** |
| 11 | `public.booking_status_history` | SELECT | `id`, `booking_id`, `from_status`, `to_status`, `reason`, `created_at` | NO | **YES** |
| 12 | `public.fare_breakdowns` | SELECT | `booking_id`, `base_fare_inr`, `distance_fare_inr`, `waiting_charge_inr`, `tax_inr`, `total_inr` | NO | **YES** |
| 13 | `public.payments` | SELECT | `booking_id`, `amount_inr`, `status`, `signature_verified`, `created_at` | Name only* | **YES** |
| 14 | `public.support_tickets` | SELECT | `id`, `ticket_number`, `requester_id`, `booking_id`, `category`, `subject`, `priority`, `status`, `created_at` | NO | **YES** |
| 15 | `public.disputes` | SELECT | `id`, `booking_id`, `raised_by`, `reason_code`, `status`, `description`, `created_at` | NO | **YES** |
| 16 | `public.notifications` | SELECT, UPDATE | `id`, `recipient_id`, `channel`, `category`, `title`, `body`, `is_read`, `read_at`, `created_at` | Name only* | **YES** |
| 17 | `public.admin_audit_logs` | SELECT, INSERT | `id`, `admin_user_id`, `action`, `resource_type`, `resource_id`, `reason`, `metadata` (`::JSONB`), `created_at` | NO | **YES** |
| 18 | `public.system_settings` | SELECT | `setting_key`, `setting_value`, `description`, `is_public`, `updated_at` | NO | **YES** |

*\* Column incompatibilities on shared table names between 12-table and 33-table:*
- **`profiles`**: `phone` vs `phone_e164`; `account_status` vs `status`; `avatar_path` vs `avatar_url`; 12-table has `role` column whereas 33-table normalizes into `user_roles`.
- **`vehicles`**: `category_id` (UUID FK → `vehicle_categories`) vs `category` (ENUM); 33-table adds `manufacture_year`, `compliance_status`, `is_available`, and normalizes docs into `vehicle_documents`.
- **`bookings`**: `vehicle_category_id` (UUID FK) vs `vehicle_category` (ENUM); `service_zone_id` (UUID FK) vs `city` (VARCHAR); `quoted_amount_inr`/`final_amount_inr` vs `estimated_fare_inr`/`final_fare_inr`.
- **`payments`**: `payment_method` vs `method`; FK `customer_id` references `customer_profiles(id)` vs `customers(id)`.
- **`notifications`**: `metadata` vs `metadata_json`; 33-table adds `category` (required by Java); `channel` is `VARCHAR(20)+CHECK` vs ENUM `notification_channel`.

### Minor Java Code Issues Found During Line-by-Line Audit
- **`PostgresAdminQueryService.listAuditLogs()` (lines 709–724):** Does not select `metadata` column and hardcodes `Collections.emptyMap()`.
- **`PostgresAdminQueryService.recordAudit()` (lines 742–748):** Builds JSON metadata via string concatenation rather than Jackson `ObjectMapper`.

---

## 3. Enum & Duplicate Conflict Audit

### Duplicate Definitions Across Repository
- **Within `v1_33table_member3` (`001`..`016`):** **0** duplicate tables, **0** duplicate enums, **0** duplicate policies.
- **Within `v1_12table_supabase_cli` (`20261224140001..5`):** **0** duplicate tables, **0** duplicate enums, **0** duplicate policies.
- **Cross-set collisions (DO NOT run sets together!):**
  - 5 colliding table names: `bookings`, `notifications`, `payments`, `profiles`, `vehicles`.
  - 6 shared identical enums: `account_status`, `booking_status`, `driver_availability`, `kyc_status`, `payment_method`, `payment_status`.
  - Renamed equivalent enums (MUST unify to one name each):
    - `app_role` (33-table) vs `user_role` (12-table) → **Canonical: `public.app_role`**
    - `booking_stop_type` (33-table) vs `location_stop_type` (12-table) → **Canonical: `public.booking_stop_type`**
  - Single-set enums to keep in canonical 35-table schema:
    - From 33-table: `driver_document_type`, `ticket_priority`, `ticket_status`
    - From 12-table: `earning_entry_type` (for `driver_earnings`), `notification_channel` (optional upgrade for `notifications.channel`)
    - Retire: `vehicle_category` ENUM (replaced by dynamic `public.vehicle_categories` table)

---

## 4. Missing Components Identified (To Merge Into Canonical 35-Table Schema)

1. **`public.driver_earnings`** (from 12-table baseline) — missing from 33-table! Required for Driver Portal earnings & payout ledger (`id`, `driver_id → driver_profiles(id)`, `booking_id → bookings(id)`, `entry_type public.earning_entry_type`, `amount_inr NUMERIC(12,2) <> 0`, `currency`, `description`, `settled_at`, timestamps).
2. **`public.reviews`** (from 12-table baseline) — missing from 33-table! Required for Customer/Driver ratings (`id`, `booking_id UNIQUE → bookings(id)`, `customer_id → customer_profiles(id)`, `driver_id → driver_profiles(id)`, `rating 1..5`, `comment`, timestamps).
3. **Hardened `private` schema & helpers** (missing from 33-table):
   - Move `public.set_updated_at()` and `public.has_role()` into non-exposed `private` schema with `SET search_path = ''`.
   - Add `private.handle_new_auth_user()` (`AFTER INSERT ON auth.users`, `SECURITY DEFINER`, `SET search_path = ''`) to atomically create `profiles`, `user_roles` (`role = 'CUSTOMER'`), and `customer_profiles` — ignoring any client-supplied role in `raw_user_meta_data`.
   - Add `private.protect_profile_privileged_fields()` and `private.protect_driver_privileged_fields()` `BEFORE UPDATE` triggers.
   - Add `private.sync_notification_read_at()` trigger.
4. **Hardened RLS & Grants fixes** needed in 33-table `015_rls_policies_and_grants.sql`:
   - Add explicit `REVOKE ALL ON ALL TABLES IN SCHEMA public FROM PUBLIC, anon, authenticated;` baseline.
   - Add explicit `TO authenticated` and `(SELECT auth.uid())` InitPlan wrapping on **every** policy.
   - Reject anonymous Supabase sessions (`is_anonymous = true`) inside `private.has_role()`.
   - Split `customer_addresses_all_own` (`FOR ALL`) into explicit `SELECT`, `INSERT`, `UPDATE`, `DELETE` policies.
   - Restrict `customer_profiles` `UPDATE` to non-ID columns via column-level `GRANT`.
   - Restrict `driver_profiles` `UPDATE` to `(availability_status, operating_city)` with `WITH CHECK (kyc_status = 'APPROVED' OR availability_status = 'OFFLINE')`.
   - Restrict `notifications` `UPDATE` to `(is_read, read_at)`.
   - Add `b.driver_id = trip_locations.driver_id` anti-spoofing check on `trip_locations_select_authorized`.
   - Add RLS policies for `driver_earnings` (driver read own / admin read all; zero client writes) and `reviews` (participants read / customer insert on `COMPLETED` booking).
   - Add missing `booking_locations`-equivalent covering indexes: `driver_earnings`, `reviews`, and `fk` indexes on `reviewed_by`, `kyc_verified_by`, `assigned_to`, `changed_by`, `raised_by`, `created_by`, `updated_by`.
5. **Storage policy hardening** needed in 33-table `016_storage_security_and_helpers.sql`:
   - Move bucket creation into commented manual step (or confirm explicit team approval before executing).
   - Add explicit `TO authenticated`, `(SELECT auth.uid())`, and `FOR UPDATE` policies (needed for Storage upserts).

---

## 5. Canonical 35-Table Schema Inventory

| Domain | Canonical Tables (35 Total) |
| --- | --- |
| **Identity & Access (3)** | `profiles`, `user_roles`, `admin_audit_logs` |
| **Customer (2)** | `customer_profiles`, `customer_addresses` |
| **Driver & KYC (3)** | `driver_profiles`, `driver_documents`, `driver_verifications` |
| **Fleet & Vehicles (3)** | `vehicle_categories`, `vehicles`, `vehicle_documents` |
| **Operations / Zones (2)** | `service_zones`, `service_zone_coverage` |
| **Bookings (3)** | `bookings`, `booking_stops`, `booking_status_history` |
| **Pricing (3)** | `pricing_rules`, `price_quotes`, `fare_breakdowns` |
| **Dispatch (2)** | `driver_assignments`, `dispatch_events` |
| **GPS Tracking (2)** | `trip_tracking_events`, `trip_locations` |
| **Payments & Earnings (4)** | `payments`, `payment_refunds`, `payment_webhook_events`, `driver_earnings` *(new)* |
| **Reviews (1)** | `reviews` *(new)* |
| **Support & Disputes (3)** | `support_tickets`, `support_messages`, `disputes` |
| **Notifications (2)** | `notifications`, `announcements` |
| **Platform (2)** | `system_settings`, `idempotency_keys` |

- **No Uncontrolled Statuses** / **Two-Wheeler-Only Fleet**: In the canonical 35-table migrations (`20261224150005`, `20261224150006`), `vehicle_categories.code` is restricted to `MOTORCYCLE`, `SCOOTER`, and `ELECTRIC_TWO_WHEELER`, with payload/estimated weight capped at `<= 50.00 kg`.

---

## 6. Ordered Canonical Migration Dependency Plan

Once the team approves, replace/consolidate into a single ordered Supabase CLI sequence:

1. `schemas_extensions_and_types` — `private` schema, `pgcrypto`, **13 canonical enums** (`app_role`, `account_status`, `kyc_status`, `driver_availability`, `booking_stop_type`, `booking_status`, `driver_document_type`, `payment_status`, `payment_method`, `earning_entry_type`, `ticket_status`, `ticket_priority`, `notification_channel`).
2. `identity_and_roles` — `profiles`, `user_roles`.
3. `customers_and_addresses` — `customer_profiles`, `customer_addresses`.
4. `drivers_and_kyc` — `driver_profiles`, `driver_documents`, `driver_verifications`.
5. `fleet_and_zones` — `vehicle_categories`, `vehicles`, `vehicle_documents`, `service_zones`, `service_zone_coverage`.
6. `bookings_and_pricing` — `bookings`, `booking_stops`, `booking_status_history`, `pricing_rules`, `price_quotes`, `fare_breakdowns`.
7. `dispatch_and_tracking` — `driver_assignments`, `dispatch_events`, `trip_tracking_events`, `trip_locations`.
8. `payments_earnings_and_reviews` — `payments`, `payment_refunds`, `payment_webhook_events`, `driver_earnings`, `reviews`.
9. `support_notifications_platform` — `support_tickets`, `support_messages`, `disputes`, `notifications`, `announcements`, `admin_audit_logs`, `system_settings`, `idempotency_keys`.
10. `indexes_and_constraints` — all composite + FK-covering + partial indexes.
11. `private_functions_and_triggers` — `set_updated_at()`, `has_role()`, `handle_new_auth_user()`, privileged-field triggers, `sync_notification_read_at()`.
12. `rls_and_grants` — `REVOKE ALL`, `ENABLE ROW LEVEL SECURITY` on all 35 tables, least-privilege grants, hardened policies.
13. `storage_policies_template` — manual bucket creation + hardened `storage.objects` policies (kept separate).

---

## 7. Files That Will Need Modification (After Team Approval)

- **Archive / deprecate (do not run):** `database/migrations/001_initial_schema.sql`, `database/policies/001_rls_policies.sql`, `database/supabase/migrations/20261224140001..5_*.sql`, `database/manual/parcel_mithra_initial_schema_consolidated.sql`.
- **Replace/update with canonical 35-table Supabase CLI suite:** `database/migrations/001`..`016` (or move to `database/supabase/migrations/` with timestamp prefixes).
- **Update Java minor bugs:** [PostgresAdminQueryService.java](../../backend/logistics-api/src/main/java/com/logistics/platform/admin/service/PostgresAdminQueryService.java) (`listAuditLogs()` metadata selection & `recordAudit()` Jackson JSON serialization).
- **Update docs once finalized:** `docs/database/schema-plan.md`, `docs/database/er-diagram.md`, `database/README.md`.

---

## 8. Unresolved Questions Requiring Team Approval (Members 1–6)

1. **Schema choice:** Confirm adoption of the **35-table canonical schema** (`33-table Member 3 + driver_earnings + reviews`) over the 12-table baseline.
2. **Role source of truth (JWT vs. DB table):**
   - SQL `private.has_role()` reads `public.user_roles`.
   - Java `SupabaseJwtAuthenticationConverter.java` reads JWT `app_metadata.role` (with fallback to `user_role`).
   - Decide: Sync `public.user_roles` → `auth.users.raw_app_meta_data.role`, **or** add a Supabase Custom Access Token Hook reading `public.user_roles` (recommended so DB is single source of truth)? Also confirm whether `user_role` fallback should be removed or standardized.
3. **Notification channel type:** Keep `VARCHAR(20)+CHECK` (matches current Java query with no cast) or switch to `public.notification_channel` ENUM (requires Java cast `::TEXT` / `::public.notification_channel`)?
4. **Migration runner strategy:** Standardize on **Supabase CLI (`database/supabase/migrations/`)** or **Flyway** inside Spring Boot? (Never run both on the same database.)
5. **Storage bucket creation:** Confirm manual creation in Supabase Dashboard vs. SQL `INSERT INTO storage.buckets`.
6. **File cleanup approval:** Confirm whether superseded v0 drafts (`001_initial_schema.sql`, `001_rls_policies.sql`) and the 12-table consolidated script should be moved to `database/archive/` once the 35-table canonical script is finalized.
