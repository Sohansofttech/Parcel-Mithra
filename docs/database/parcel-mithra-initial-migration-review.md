# PARCEL MITHRA — Initial Database Migration Review & Deployment Guide

Target Supabase Project: **PARCEL MITHRA** (`nhhfccgxdngwkgklyfhh`, PostgreSQL 17, `ap-south-1` Mumbai)
Status: **Reviewed & Ready for Manual Execution — NOT Applied to Production**

> [!IMPORTANT]
> **Critical Schema Reconciliation Note (12-table vs. 33-table branch):**
> This repository currently contains **two distinct draft migration sets** (neither applied to Supabase):
> 1. **Baseline 12-table schema** (this review): `database/migrations/001_initial_schema.sql` + `database/policies/001_rls_policies.sql`, upgraded into production-conscious Supabase CLI migrations under `database/supabase/migrations/` and consolidated in `database/manual/parcel_mithra_initial_schema_consolidated.sql`.
> 2. **Member 3's 33-table expanded schema** (added in commit `e4d06ee`): `database/migrations/001_core_identity_and_roles.sql` .. `016_storage_security_and_helpers.sql`, which `PostgresAdminQueryService.java` currently queries (`customer_profiles`, `driver_profiles`, `booking_stops`, `pricing_rules`, `support_tickets`, `disputes`, `service_zones`, `vehicle_categories`, `admin_audit_logs`, `system_settings`).
>
> **Do NOT execute both migration sets on the same database.** Choose one canonical schema with the team (Members 1–6) before running DDL against `nhhfccgxdngwkgklyfhh`.

---

## 1. Security Defects Fixed from v0 Drafts

| Defect in v0 Draft (`001_initial_schema.sql` / `001_rls_policies.sql`) | Fix Applied in `database/supabase/migrations/` |
| --- | --- |
| **Infinite RLS recursion** on `profiles` (`WITH CHECK ... (SELECT role FROM profiles WHERE id = auth.uid())`) | Removed recursive subquery. Replaced with column-level `GRANT UPDATE (full_name, phone_e164, avatar_url)` **plus** `private.protect_profile_privileged_fields()` `BEFORE UPDATE` trigger blocking changes to `id`, `role`, `status`, and `email` by `anon`/`authenticated`. |
| **Deprecated `auth.role()`** on `fare_rules` policy | Replaced with `TO authenticated` plus anonymous-session check (`NOT COALESCE((auth.jwt() ->> 'is_anonymous')::BOOLEAN, FALSE)`). |
| **Missing `search_path`** on functions | Moved all 6 helper functions to non-exposed schema `private` with explicit `SET search_path = ''`. |
| **Missing Auth → Profile provisioning** | Added `private.handle_new_auth_user()` (`SECURITY DEFINER`, `SET search_path = ''`, revoked from `PUBLIC`/`anon`/`authenticated`) triggered `AFTER INSERT ON auth.users`. Hardcodes `role = 'CUSTOMER'` and `status = 'ACTIVE'`, ignoring any client `raw_user_meta_data.role`. |
| **Missing column-level grants & `REVOKE` baseline** | Explicitly revoked all table privileges from `PUBLIC`, `anon`, and `authenticated`, then granted only least-privilege `SELECT` and column-scoped `UPDATE`/`INSERT`. |
| **Notification tampering** | Restricted `UPDATE` on `notifications` to `(is_read, read_at)` and added `private.sync_notification_read_at()`. |
| **Driver self-activating before KYC** | Restricted `UPDATE` on `drivers` to `(availability_status)` with `WITH CHECK (kyc_status = 'APPROVED' OR availability_status = 'OFFLINE')`. |
| **Spoofed `driver_locations` visibility** | Added `b.driver_id = driver_locations.driver_id` inside the customer tracking `EXISTS` check. |
| **Missing FK covering indexes** | Added partial/full indexes for `drivers(kyc_verified_by)`, `bookings(vehicle_id)`, `bookings(fare_rule_id)`, `driver_earnings(booking_id)`, `reviews(customer_id)`, and `notifications(booking_id)`. |
| **Missing row-level checks** | Added positive/non-negative/ISO-currency checks on `profiles.full_name`, `drivers` KYC audit consistency, `vehicles` dimensions, `bookings` weight/duration/currency, `booking_locations.sequence_order`, `driver_locations` heading/speed/accuracy, `payments.currency`, `driver_earnings` non-zero/currency. |
| **Per-row `auth.uid()` evaluation** | Wrapped all `auth.uid()` calls in `(SELECT auth.uid())` for PostgreSQL InitPlan caching. |

---

## 2. Database Tables & Relationships (12 Tables)

| # | Table | Primary Key | Key Foreign Keys | Purpose |
| --- | --- | --- | --- | --- |
| 1 | `public.profiles` | `id` (UUID) | `id → auth.users(id)` (`ON DELETE CASCADE`) | Core account profile, server-managed `role` & `status`. |
| 2 | `public.customers` | `id` (UUID) | `profile_id → profiles(id)` (UNIQUE, `CASCADE`) | Individual/business shipper details (optional 15-char GSTIN). |
| 3 | `public.drivers` | `id` (UUID) | `profile_id → profiles(id)` (UNIQUE, `CASCADE`); `kyc_verified_by → profiles(id)` (`SET NULL`) | Driver license, KYC state, availability, rating, trips. |
| 4 | `public.vehicles` | `id` (UUID) | `driver_id → drivers(id)` (`RESTRICT`) | Fleet vehicle category, registration, payload, doc paths. |
| 5 | `public.fare_rules` | `id` (UUID) | — | Versioned city + vehicle category pricing slabs (INR). |
| 6 | `public.bookings` | `id` (UUID) | `customer_id → customers(id)` (`RESTRICT`); `driver_id → drivers(id)`, `vehicle_id → vehicles(id)`, `fare_rule_id → fare_rules(id)` (`SET NULL`) | Core shipment lifecycle record with unique `idempotency_key`. |
| 7 | `public.booking_locations` | `id` (UUID) | `booking_id → bookings(id)` (`CASCADE`) | Ordered `PICKUP`/`WAYPOINT`/`DROP` stops (`UNIQUE(booking_id, sequence_order)`). |
| 8 | `public.driver_locations` | `id` (UUID) | `driver_id → drivers(id)` (`CASCADE`); `booking_id → bookings(id)` (`SET NULL`) | Driver GPS telemetry points for active trips. |
| 9 | `public.payments` | `id` (UUID) | `booking_id → bookings(id)`, `customer_id → customers(id)` (`RESTRICT`) | Razorpay order/payment IDs & `signature_verified` flag (no card details). |
| 10 | `public.driver_earnings` | `id` (UUID) | `driver_id → drivers(id)` (`RESTRICT`); `booking_id → bookings(id)` (`SET NULL`) | Append-oriented driver payout ledger. |
| 11 | `public.reviews` | `id` (UUID) | `booking_id → bookings(id)` (UNIQUE, `CASCADE`); `customer_id → customers(id)`, `driver_id → drivers(id)` (`RESTRICT`) | Single 1–5 rating per completed booking. |
| 12 | `public.notifications` | `id` (UUID) | `recipient_id → profiles(id)` (`CASCADE`); `booking_id → bookings(id)` (`SET NULL`) | User notifications (`IN_APP`/`SMS`/`EMAIL`/`PUSH`). |

**11 PostgreSQL ENUMs:** `user_role`, `account_status`, `kyc_status`, `driver_availability`, `vehicle_category`, `location_stop_type`, `booking_status`, `payment_status`, `payment_method`, `earning_entry_type`, `notification_channel`.

**6 `private` helper functions:** `set_updated_at()`, `current_app_role()`, `is_super_admin()`, `protect_profile_privileged_fields()`, `sync_notification_read_at()`, `handle_new_auth_user()`.

---

## 3. RLS Policies Explained (17 Policies, 12 Tables)

Every table has `ENABLE ROW LEVEL SECURITY` and zero `anon` privileges.

| Table | Policy | Cmd | Rule Summary |
| --- | --- | --- | --- |
| `profiles` | `profiles_select_own` | SELECT | Own row (`id = auth.uid()`) or `SUPER_ADMIN` |
| `profiles` | `profiles_update_own` | UPDATE | Own row only; `USING` + `WITH CHECK`; column grant restricts to `full_name, phone_e164, avatar_url` + trigger locks `id/role/status/email` |
| `customers` | `customers_select_own` | SELECT | Own row or `SUPER_ADMIN` |
| `customers` | `customers_update_own` | UPDATE | Own row only; column grant restricts to `company_name, gst_number, billing_address, default_city` |
| `drivers` | `drivers_select_own` | SELECT | Own row or `SUPER_ADMIN` |
| `drivers` | `drivers_update_own` | UPDATE | Own row only; column grant restricts to `availability_status`; cannot go `ONLINE`/`ON_TRIP` unless `kyc_status = 'APPROVED'` |
| `vehicles` | `vehicles_select_owner_or_admin` | SELECT | Owning driver or `SUPER_ADMIN` (backend writes only) |
| `fare_rules` | `fare_rules_select_authenticated` | SELECT | Active rules for non-anonymous authenticated users; all rules for `SUPER_ADMIN` |
| `bookings` | `bookings_select_participants` | SELECT | Booking customer, assigned driver, or `SUPER_ADMIN` (backend writes only) |
| `booking_locations` | `booking_locations_select_participants` | SELECT | Booking participants (`customer` or assigned `driver`) or `SUPER_ADMIN` |
| `driver_locations` | `driver_locations_select_authorized` | SELECT | Owning driver, or customer of active assigned booking where `b.driver_id = driver_locations.driver_id`, or `SUPER_ADMIN` |
| `payments` | `payments_select_owner_or_admin` | SELECT | Owning customer or `SUPER_ADMIN` (zero client writes) |
| `driver_earnings` | `driver_earnings_select_owner_or_admin` | SELECT | Owning driver or `SUPER_ADMIN` (zero client writes) |
| `reviews` | `reviews_select_participants` | SELECT | Booking customer, reviewed driver, or `SUPER_ADMIN` |
| `reviews` | `reviews_insert_customer_completed` | INSERT | Only booking's customer when `bookings.status = 'COMPLETED'` and `driver_id` matches |
| `notifications` | `notifications_select_recipient` | SELECT | Recipient or `SUPER_ADMIN` |
| `notifications` | `notifications_update_read_recipient` | UPDATE | Recipient only; column grant restricts to `is_read, read_at` |

---

## 4. Storage Preparation (Private Buckets — Manual Creation Only)

Template: [recommended_storage_policies.sql](../../database/supabase/storage/recommended_storage_policies.sql)

Recommended **private** buckets (`public = FALSE`):
- `driver-documents` (10 MB, `image/jpeg`, `image/png`, `application/pdf`)
- `vehicle-documents` (10 MB, `image/jpeg`, `image/png`, `application/pdf`)
- `profile-avatars` (2 MB, `image/jpeg`, `image/png`, `image/webp`)
- `support-attachments` (10 MB, `image/jpeg`, `image/png`, `application/pdf`)

Path convention: `<bucket>/<auth_user_uuid>/<filename>`. Policies grant folder-scoped `SELECT`, `INSERT`, and `UPDATE` (required for upsert) to the owner, plus `SELECT` to `SUPER_ADMIN` for KYC/support review. Generate time-limited signed URLs on the Java backend.

---

## 5. Java 21 + Spring Boot Compatibility Review

- **IDs:** All `UUID` primary/foreign keys map cleanly to `java.util.UUID`.
- **Timestamps:** All `TIMESTAMPTZ` columns map cleanly to `java.time.Instant` (`hibernate.jdbc.time_zone: UTC`).
- **Money/Metrics:** `NUMERIC(12, 2)` / `NUMERIC(10, 2)` map cleanly to `java.math.BigDecimal`.
- **PostgreSQL ENUMs:** Hibernate 6 supports `@JdbcTypeCode(SqlTypes.NAMED_ENUM)` with `@Enumerated(EnumType.STRING)` (or cast `?::public.<enum_name>` in `JdbcTemplate`).
- **Config:** `spring.jpa.hibernate.ddl-auto=validate` and HikariCP `sslmode=require` are already configured in `application-dev-db.yml` and `application-prod.yml`.
- **JWT Claims Mismatch to Note:**
  - `SupabaseJwtAuthenticationConverter.java` reads `app_metadata.role` **with fallback to `user_role`**.
  - SQL `private.current_app_role()` reads **strictly** `auth.jwt() -> 'app_metadata' ->> 'role'` (safer). Verify whether the team will use Supabase Auth Custom Access Token Hooks to populate `user_role` or keep roles strictly in `app_metadata.role`.
- **Action Needed on `PostgresAdminQueryService.java`:** Currently queries the 33-table schema (`customer_profiles`, `driver_profiles`, `booking_stops`, `pricing_rules`, `support_tickets`, `disputes`, `service_zones`, `vehicle_categories`, `admin_audit_logs`, `system_settings`). It must be aligned with whichever canonical schema the team adopts.

---

## 6. Pre-Deployment Checklist

1. Confirm live project `nhhfccgxdngwkgklyfhh` is empty and has no unexpected tables/migrations.
2. Confirm team decision: **12-table baseline** vs. **33-table Member 3 expanded schema**.
3. Confirm `backend/logistics-api/.env` holds only local credentials and is git-ignored.
4. Confirm Supabase Auth **Anonymous Sign-Ins** are disabled (or policies already reject `is_anonymous = true`).
5. Confirm no frontend code references `SUPABASE_SERVICE_ROLE_KEY` or `SUPABASE_DB_PASSWORD`.
6. Review [parcel_mithra_initial_schema_consolidated.sql](../../database/manual/parcel_mithra_initial_schema_consolidated.sql) line by line.

---

## 7. Exact Instructions to Execute Manually in Supabase

### Option A — Supabase SQL Editor (Single Atomic Run)
1. Open Supabase Dashboard → Project **PARCEL MITHRA** (`nhhfccgxdngwkgklyfhh`).
2. Go to **SQL Editor** → **New Query**.
3. Paste the entire contents of `database/manual/parcel_mithra_initial_schema_consolidated.sql`.
4. Click **Run**. Verify zero errors (single `BEGIN; ... COMMIT;` transaction rolls back automatically if anything fails).
5. Run **Database → Advisors → Security & Performance** to confirm zero critical warnings.
6. *(Optional manual step)* Create the 4 private Storage buckets in **Storage → Buckets**, then uncomment and run Step 2 of `database/supabase/storage/recommended_storage_policies.sql`.

### Option B — Supabase CLI (Versioned Migrations)
```bash
# Run from database/supabase parent directory after linking your project:
supabase link --project-ref nhhfccgxdngwkgklyfhh
supabase db push --dry-run
supabase db push
```
*(Requires installing Supabase CLI and authenticating with a scoped token.)*

---

## 8. Post-Migration Verification Test Plan

Run in a disposable dev/staging branch (never pollute production with fake data):

1. **RLS enabled check:** Query `pg_tables WHERE schemaname = 'public'` and confirm `rowsecurity = true` on all 12 tables.
2. **Recursion check:** Sign in as User A (`CUSTOMER`) and execute `UPDATE public.profiles SET full_name = 'Updated' WHERE id = auth.uid();` → must succeed with zero recursion error.
3. **Role escalation block:** As User A, execute `UPDATE public.profiles SET role = 'SUPER_ADMIN' WHERE id = auth.uid();` → must fail with `42501 permission denied` (column grant + trigger).
4. **Status tampering block:** As User A, attempt `UPDATE public.profiles SET status = 'SUSPENDED'` → must fail with `42501`.
5. **Customer isolation:** As Customer A, `SELECT * FROM public.customers;` and `SELECT * FROM public.bookings;` and `SELECT * FROM public.payments;` → must return only Customer A's rows.
6. **Driver isolation:** As Driver A, `SELECT * FROM public.driver_earnings;` and `SELECT * FROM public.vehicles;` → must return only Driver A's rows.
7. **Driver KYC lock:** As unapproved Driver A (`kyc_status = 'PENDING'`), `UPDATE public.drivers SET availability_status = 'ONLINE'` → must fail RLS `WITH CHECK`.
8. **Payments immutability:** As Customer A, `INSERT`/`UPDATE`/`DELETE` on `public.payments` → must fail with `42501`.
9. **Live-location gating:** As Customer A with a `COMPLETED` booking (or another customer's booking), `SELECT * FROM public.driver_locations;` → must return `0` rows.
10. **Non-admin blocked from `SUPER_ADMIN` scope:** As Customer A / Driver A, confirm `SELECT private.is_super_admin();` returns `false`.
11. **Signup trigger check:** Register a new test user via Supabase Auth sending `data: { full_name: 'Test', role: 'SUPER_ADMIN' }` → verify `public.profiles.role = 'CUSTOMER'` and a `public.customers` row was created.
12. **Advisor check:** Re-run Supabase Security & Performance Advisors and confirm no `search_path`, `auth.role()`, or missing-RLS warnings.

---

## 9. Assumptions, Limitations & Unresolved Decisions

- **Unresolved Decision 1 (Schema unification):** Decide between the 12-table baseline (`database/supabase/migrations/`) and the 33-table Member 3 schema (`database/migrations/001_core_identity_and_roles.sql`..`016_*.sql`).
- **Unresolved Decision 2 (Missing Super Admin tables in 12-table baseline):** The 12-table baseline does not include `admin_audit_logs`, `support_tickets`, `disputes`, `service_zones`, `vehicle_categories`, or `system_settings`.
- **Unresolved Decision 3 (Driver signup flow):** `handle_new_auth_user()` always creates `CUSTOMER` profiles. Driver onboarding needs a backend endpoint (Member 4) to create the `drivers` row and update `profiles.role` + `auth.users.raw_app_meta_data.role`.
- **Unresolved Decision 4 (JWT refresh lag):** Updating `auth.users.raw_app_meta_data.role` takes effect only after token refresh/re-login.
- **Limitation:** PostgreSQL syntax was statically validated via Python (no live PostgreSQL 17 instance or `psql` is installed in this workspace, and no SQL was executed against `nhhfccgxdngwkgklyfhh`).
- **Retention:** `driver_locations` will grow rapidly in Bengaluru traffic; plan a scheduled retention/archival job or PostGIS upgrade once dispatch tracking goes live.
