# Customer Portal — Staging Smoke-Test Readiness Audit

**Worktree:** `C:\Users\Manoj Kumar M\OneDrive\Desktop\Parcel-Mithra-customer-portal`  
**Branch:** `feature/customer-portal-improvements`  
**Date:** 2026-12-28  
**Audit Mode:** Read-only inspection (no production/shared database connections, no migrations applied, no source files modified).

---

## 1. Environment Readiness Summary

- **Frontend (`frontend/web-app/.env`)**: Present, but contains **only** `VITE_CUSTOMER_PREVIEW`. All staging variables (`VITE_API_BASE_URL`, `VITE_SUPABASE_URL`, `VITE_SUPABASE_PUBLISHABLE_KEY`, `VITE_AUTH_REQUIRED`, `VITE_LOCAL_DEMO_MODE`) are missing.
- **Backend (`backend/logistics-api/.env`)**: **Not present** in this worktree. All database, JWT, CORS, and integration variables are unconfigured.
- **Production Profile (`application-prod.yml`)**: Enforces `ddl-auto: validate`, `sslmode=require`, explicit `APP_CORS_ALLOWED_ORIGINS`, and requires both `SUPABASE_JWT_ISSUER_URI` and `SUPABASE_JWKS_URI`.
- **Conclusion**: Both frontend and backend can be configured for an authorized staging environment once the missing variables below are populated and canonical migrations are applied.

---

## 2. Required Configuration Variables (Names Only — Never Commit Secrets)

### Frontend (`frontend/web-app/.env`)
- **Mandatory for Staging**:
  - `VITE_API_BASE_URL` (public HTTPS URL ending in `/api/v1` for production builds; `http://localhost:8080/api/v1` for local staging test)
  - `VITE_SUPABASE_URL`
  - `VITE_SUPABASE_PUBLISHABLE_KEY`
  - `VITE_AUTH_REQUIRED` (set `true` to enforce login locally)
  - `VITE_LOCAL_DEMO_MODE` (set `false` so direct portal bypass is disabled)
  - `VITE_CUSTOMER_PREVIEW` (set `false` or omit so Development Preview Mode is disabled)
- **Optional / Feature-Specific**:
  - `VITE_LOCAL_ADMIN_DASHBOARD_PREVIEW` (keep `false` for authenticated staging verification)
  - `VITE_AUTH_REDIRECT_URL` (optional email confirmation redirect override)
  - `VITE_GOOGLE_MAPS_API_KEY` (optional if using Google Maps UI picker)

### Backend (`backend/logistics-api/.env` or Staging Environment)
- **Mandatory for Staging**:
  - `SERVER_PORT`
  - `SPRING_PROFILES_ACTIVE` (`prod` for deployed staging, or `dev-db` for local staging DB test)
  - `APP_CORS_ALLOWED_ORIGINS`
  - `SUPABASE_DB_URL`
  - `SUPABASE_DB_USERNAME`
  - `SUPABASE_DB_PASSWORD`
  - `SUPABASE_JWT_ISSUER_URI` (must explicitly match staging Supabase Auth)
  - `SUPABASE_JWKS_URI` (must explicitly match staging Supabase Auth)
  - `LOCAL_SUPER_ADMIN_PREVIEW_ENABLED` (keep `false`)
- **Optional / Feature-Specific**:
  - `GOOGLE_MAPS_SERVER_API_KEY` (for server-side distance calculation on `POST /api/v1/customers/quotes` when Google Maps distance is enabled)
  - `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SUPABASE_SERVICE_ROLE_KEY`, `SUPABASE_STORAGE_BUCKET` (required only when exercising Supabase Storage signed-URL features)

---

## 3. Migration & PR Dependencies

### A. Canonical Migrations Available on Current Branch (`feature/customer-portal-improvements`)

| Migration File | Required By Customer Portal / Dependencies | Current Status |
|---|---|---|
| `20261224150001_schemas_extensions_and_types.sql` | All tables & enums | **Not applied** |
| `20261224150002_identity_and_roles.sql` | `profiles`, `user_roles` (`/auth/me`, JWT converter) | **Not applied** |
| `20261224150003_customers_and_addresses.sql` | `customer_profiles`, `customer_addresses` (`CustomerController`) | **Not applied** |
| `20261224150004_drivers_and_kyc.sql` | `driver_profiles` — **required dependency** for FKs in `05` (`vehicles.driver_id`) and `06` (`bookings.driver_id`) | **Not applied** |
| `20261224150005_fleet_and_zones.sql` | `vehicle_categories`, `service_zones`, `service_zone_coverage` (`VehicleController`, quotes); depends on `04` | **Not applied** |
| `20261224150006_bookings_and_pricing.sql` | `bookings`, `booking_stops`, `booking_status_history`, `pricing_rules`, `price_quotes`, `fare_breakdowns`; depends on `03`, `04`, `05` | **Not applied** |
| `20261224150010_indexes_and_constraints.sql` | Performance & FK indexes | **Not applied** |
| `20261224150011_functions_triggers_and_auth_hook.sql` | `private.handle_new_auth_user`, `public.custom_access_token_hook` | **Not applied** |
| `20261224150012_rls_policies_and_grants.sql` | RLS & least-privilege grants | **Not applied** |
| `20261226150013_booking_quote_binding_and_fare_snapshot.sql` | 1:1 `bookings.price_quote_id` & fare snapshot columns | **Not applied** |

### B. Additional Canonical / Draft Migrations Present on Current Branch
- `20261228130001_otp_tracking_and_auth_sessions.sql` (**pending review / not applied** — `auth_otp_challenges`, `auth_sessions`, `delivery_completion_otps`, `booking_tracking_state`, `profiles.{phone_verified_at,last_login_at}`)
- `20261228150014_driver_portal_extensions.sql` (**REVIEWED DRAFT — not approved / not applied** — `driver_profiles.cash_*`, `driver_bank_accounts`, `driver_payouts`, `delivery_proofs`, vehicle/booking extensions)
- `20261229150015_super_admin_dashboard_extensions.sql` (**REVIEWED DRAFT — not approved / not applied** — Super Admin pricing/audit extensions, preferences, saved filters, dispute evidence/history, report exports)
- `20261231170000_admin_workflows_financial_support.sql` (**REVIEWED DRAFT — not approved / not applied** — COD settlements, bank/vehicle review audit columns, `chk_driver_bank_rejection_reason`, column-scoped support ticket/message RLS)

*(Note: legacy draft names `20261228150014_mobile_otp_authentication.sql` and `20261228150015_security_audit_hardening.sql` from earlier unmerged PR #11 do not exist in `database/supabase/migrations/` on this branch.)*

### C. Unmerged PR #12 (`ci/modernize-github-actions`)
- Updates GitHub Actions workflow versions in `.github/workflows/ci.yml` only; **not** a database prerequisite.

*(Catalog seed data for `vehicle_categories`, `service_zones`, `service_zone_coverage`, and `pricing_rules` must also exist in staging PostgreSQL for quote and booking creation to succeed.)*

---

## 4. Test Execution Instructions (Authorized Staging Only)

1. Confirm Team Lead & DBA have applied canonical migrations (`20261224150001`–`20261226150013`, plus approved drafts `20261228130001`, `20261228150014`, `20261229150015`, `20261231170000` where required) and enabled `public.custom_access_token_hook` in the **staging** Supabase project.
2. Populate `backend/logistics-api/.env` and `frontend/web-app/.env` pointing **exclusively** to the authorized staging Supabase project, with `VITE_AUTH_REQUIRED=true`, `VITE_LOCAL_DEMO_MODE=false`, and `VITE_CUSTOMER_PREVIEW=false`.
3. Start Spring Boot (`SPRING_PROFILES_ACTIVE=prod` or `dev-db` with explicit staging `SUPABASE_JWT_*`) and verify `GET /api/v1/health` returns `databaseStatus: "CONNECTED"` and `authStatus: "CONFIGURED"`.
4. Start Vite (`npm run dev`) or serve the production build (`npm run build && npm run preview`) and execute all 13 smoke-test cases below using a dedicated **staging test customer account**.

---

## 5. Step-by-Step Smoke-Test Cases & Expected Results

| # | Workflow | Action | Expected Result |
|---|---|---|---|
| 1 | **Customer Login & Auth** | Sign in at `/auth/login` with staging test customer | Supabase session created; `GET /api/v1/auth/me` returns `CUSTOMER`; redirects to `/customer`. |
| 2 | **Overview Data Loading** | Load `/customer` | `GET /customers/me`, `GET /customers/me/addresses`, `GET /customers/bookings` return `200`; no `DEVELOPMENT PREVIEW` or `DemoDataBanner`. |
| 3 | **Saved Address CRUD** | On `/customer/addresses`, add, edit, set default, and delete a test address | `POST`, `PUT`, `DELETE /api/v1/customers/me/addresses` persist changes and reflect on reload. |
| 4 | **Vehicle Categories** | Open `/customer/book` | `GET /api/v1/vehicles/categories` returns active two-wheeler categories (`<= 50 kg`). |
| 5 | **Pickup/Drop Validation** | Submit identical coordinates or weight `> 50 kg` | Client validation blocks submission with clear field errors; no quote API call made. |
| 6 | **Server-Authoritative Quote** | Enter distinct Bengaluru coordinates & click **Get Fare Quote** | `POST /api/v1/customers/quotes` returns `quoteId`, `distanceKm`, `durationMin`, itemized fare, and `expiresAt`. |
| 7 | **Booking Creation & Idempotency** | Click **Confirm & Create Booking** (and verify retry with same `idempotencyKey`) | `POST /api/v1/customers/bookings` returns `201` with `bookingNumber`; duplicate `idempotencyKey` does not create a second booking. |
| 8 | **Booking List & Pagination** | Open `/customer/bookings` | `GET /api/v1/customers/bookings?page=0&size=10` lists bookings; Next/Previous work when `totalPages > 1`. |
| 9 | **Booking Status Filters** | Click Overview **Active Shipments** / **Delivered** cards or filter tabs | `/customer/bookings?status=ACTIVE` and `?status=COMPLETED` filter displayed bookings accurately. |
| 10 | **Booking Details & Cancellation** | Open **View Details**, then cancel the test booking with a reason | `GET /customers/bookings/{id}` shows stops & `fareBreakdown`; `POST /customers/bookings/{id}/cancel` transitions status to `CANCELLED_BY_CUSTOMER`. |
| 11 | **Tracking Status Display** | Open `/customer/tracking?bookingId=<id>` | Displays `<ShipmentProgress />` matching real `BookingResponse.status` and honest GPS-pending notice. |
| 12 | **Sign-Out & Protected Routes** | Click **Sign out**, refresh `/customer`, and test `DRIVER`/`SUPER_ADMIN` isolation | Redirects to `/auth/login`; refreshing `/customer` stays blocked; `/driver` & `/super-admin` return unauthorized/forbidden. |
| 13 | **Customer Profile Update** | On `/customer/profile`, edit `customerType`, `companyName`, `gstNumber`, `billingAddress`, `defaultCity` and save; also test invalid GSTIN & unauthenticated/wrong-role request | `PUT /api/v1/customers/me` returns `200`, updated fields persist across reload via `GET /api/v1/customers/me`; invalid GSTIN fails validation (`400`/inline error) and unauthorized/mismatched-role requests return `401`/`403`. |

---

## 6. Security & Environment Precautions

> **WARNING — `application-dev-db.yml` Shared-Project JWT Fallback:**  
> `backend/logistics-api/src/main/resources/application-dev-db.yml` defines fallback defaults for `SUPABASE_JWT_ISSUER_URI` and `SUPABASE_JWKS_URI` pointing to the shared Supabase project (`nhhfccgxdngwkgklyfhh`). **Never** rely on those fallback values for staging. Always set explicit staging-specific `SUPABASE_JWT_ISSUER_URI` and `SUPABASE_JWKS_URI` (or use `SPRING_PROFILES_ACTIVE=prod`), and verify that `SUPABASE_DB_URL`, `SUPABASE_JWT_ISSUER_URI`, `SUPABASE_JWKS_URI`, `VITE_SUPABASE_URL`, and `VITE_API_BASE_URL` all belong to the exact same staging environment. Changing the Spring profile alone does **not** guarantee staging isolation.

- **Frontend Demo-Mode Precautions**:
  - Set `VITE_AUTH_REQUIRED=true`, `VITE_LOCAL_DEMO_MODE=false`, `VITE_CUSTOMER_PREVIEW=false`, and `VITE_LOCAL_ADMIN_DASHBOARD_PREVIEW=false` for authenticated staging verification.
  - Local demo/preview modes exist solely for unauthenticated UI inspection and must **never** be mistaken for real authentication or backend integration.
- **Test Data & Payment Hygiene**:
  - Use a dedicated staging test customer account and clean up synthetic test bookings after verification.
  - Do not trigger real payment gateway charges or live driver dispatch offers during Customer Portal smoke tests.

---

## 7. Blockers Requiring Kiran's Approval

1. **Database Migrations**: Approval to apply canonical migrations (`20261224150001`–`20261226150013`, plus draft migrations `20261228130001`, `20261228150014`, `20261229150015`, `20261231170000` after team review) and seed catalog data (`vehicle_categories`, `service_zones`, `service_zone_coverage`, `pricing_rules`) to the staging Supabase database.
2. **Staging Credentials**: Provisioning staging `SUPABASE_DB_*`, `SUPABASE_JWT_*`, `VITE_SUPABASE_*`, and `GOOGLE_MAPS_SERVER_API_KEY` values.
3. **Supabase Auth Hook & Provider**: Enabling `public.custom_access_token_hook` (and Phone Auth / Test OTPs if testing mobile OTP) in the staging Supabase Dashboard.
4. **Pending Backend Modules**: `payment/`, `tracking/`, and `notification/` controllers remain unimplemented on `origin/main`.
