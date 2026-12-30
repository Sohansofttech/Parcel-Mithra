# Parcel Mithra — End-to-End Portal Integration, OTP Authentication & System Testing Report

> **Repository:** `Sohansofttech/Parcel-Mithra`
> **Branch:** `feature/super-admin-complete-dashboard` (uncommitted working changes preserved; no commit, push, merge, deploy, or Supabase migration executed)
> **Date:** 2026-12-30
> **Backend:** Java 21 + Spring Boot 3.4.5 (sole application backend)
> **Frontend:** React + Vite + Tailwind CSS
> **Database:** Supabase PostgreSQL (RLS enabled)

Status legend: **PASS** (verified by automated test or static/code audit), **FAIL** (defect found, unresolved), **NOT VERIFIED** (requires live running server/DB/device test), **CONFIGURATION REQUIRED** (missing local/prod env var or manual setup), **BLOCKED** (requires explicit approval or external provider/migration).

---

## 1. Overall Architecture

| Layer | Technology | Status | Notes |
| --- | --- | --- | --- |
| Frontend Web App | React, JavaScript, Vite 6.4.6, Tailwind CSS, Axios | **PASS** | Single SPA serving Customer, Agent/Partner, and Super Admin portals via centralized `apiClient.js`. Zero Node.js backend introduced. |
| Application Backend | Java 21, Spring Boot 3.4.5, Spring Security, JDBC/JPA | **PASS** | 22 REST controllers under `/api/v1/**`. Composite JWT decoder supports both Mobile OTP HS256 JWT (`parcel-mithra-api`) and Supabase Auth ES256 JWKS. |
| Database | Supabase PostgreSQL | **PASS** (schema audit) / **NOT VERIFIED** (live) | 16 versioned migrations under `database/supabase/migrations/`; two additive migrations (`20261228130001`, `20261229150015`) are pending manual review/execution. |
| Live Tracking | HTTP Polling (`POLLING`, 15s interval) | **PASS** (mocked) / **NOT VERIFIED** (live) | **Not Supabase Realtime push.** Mobile OTP JWTs (`parcel-mithra-api`) do not carry Supabase `auth.uid()`, so polling through Spring Boot enforces authoritative access safely. |

---

## 2. Customer → Agent → Super Admin Data Flow

| Stage | Endpoint | Persistence / Notification | Status |
| --- | --- | --- | --- |
| Customer Quote & Booking | `POST /api/v1/customers/quotes`, `POST /api/v1/customers/bookings` | Creates `bookings`, `booking_stops`, `fare_breakdowns`, `booking_status_history` (`REQUESTED`), idempotency key | **PASS** (automated) / **NOT VERIFIED** (live) |
| Razorpay TEST Payment | `POST /api/v1/payments/orders`, `POST /api/v1/payments/verify` | Inserts `payments` (`PENDING` → `CAPTURED`), HMAC-SHA256 verified server-side, advances `DRAFT`/`REQUESTED` → `SEARCHING_DRIVER`, creates customer `IN_APP` notification | **PASS** (mocked) / **NOT VERIFIED** (live) |
| Agent Dispatch Offer & Accept | `GET /api/v1/driver/offers`, `POST /api/v1/driver/offers/{jobId}/accept` | Pessimistic row locks (`FOR UPDATE`) prevent double-accept; expires competing `OFFERED` rows; updates `bookings.driver_id` & `DRIVER_ASSIGNED`; generates hashed 4-digit **Pickup OTP**; sends `PICKUP_OTP` notification to customer | **PASS** (automated) / **NOT VERIFIED** (live) |
| Auto-Dispatch Matching | `DispatchService.dispatchBooking()` + `expireAndRetryStaleOffers()` | Finds `is_active`, `kyc_status='APPROVED'`, `availability_status='ONLINE'`, active/available/approved vehicle matching category, zero active trips; ranks by Haversine distance from latest `trip_locations` (fallback: rating & trips); creates `OFFERED` `driver_assignments` (120s expiry); retries on decline/expiry; keeps `SEARCHING_DRIVER` & notifies customer when none available | **PASS** (unit + code audit) / **NOT VERIFIED** (live DB) |
| Agent GPS Telemetry | `POST /api/v1/tracking/driver-location` | Validates lat/lng, driver ownership, active booking status; writes `public.trip_locations` (now wired from `DriverActiveTripPage` throttled at 15s) | **PASS** (MockMvc) / **NOT VERIFIED** (live device GPS) |
| Customer Tracking | `GET /api/v1/customers/bookings/{id}/tracking` *(added)* | Ownership-scoped (`b.customer_id = ?`); returns masked agent phone/reg, latest real `trip_locations` ping, `staleLocation` (>10m), `trackingMode: "POLLING"`, `recommendedPollSeconds: 15` | **PASS** (MockMvc) / **NOT VERIFIED** (live) |
| Pickup OTP & Trip Stages | `POST /api/v1/driver/trips/{tripId}/transition` | Validates stage machine; verifies SHA-256 Pickup OTP (max 5 failed attempts logged in `trip_tracking_events`); advances to `LOADING` → `IN_TRANSIT` → `ARRIVED_DROP` | **PASS** (automated) / **NOT VERIFIED** (live) |
| Proof of Delivery & Completion | `POST /api/v1/driver/trips/{tripId}/pod` | Stores `delivery_proofs`, sets `COMPLETED`, settles `driver_earnings` (incl. COD commission block logic), **now inserts customer `IN_APP` completion notification** | **PASS** (automated) / **NOT VERIFIED** (live) |
| Super Admin Control Centre | `/api/v1/admin/**` (19 modules) | Queries same `bookings`, `payments`, `driver_profiles`, `trip_locations`, `notifications`, `admin_audit_logs` tables; admin assign/cancel **now uses `FOR UPDATE` row locking and notifies both customer & driver** | **PASS** (MockMvc) / **NOT VERIFIED** (live) |

---

## 3. Fixes Applied During This Integration Audit

1. **Added Customer Live Tracking API & UI Wiring**
   - [CustomerBookingTrackingDto.java](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/backend/logistics-api/src/main/java/com/logistics/platform/booking/dto/CustomerBookingTrackingDto.java) *(new)*
   - [BookingService.java](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/backend/logistics-api/src/main/java/com/logistics/platform/booking/service/BookingService.java), [PostgresBookingService.java](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/backend/logistics-api/src/main/java/com/logistics/platform/booking/service/PostgresBookingService.java), [UnconfiguredBookingService.java](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/backend/logistics-api/src/main/java/com/logistics/platform/booking/service/UnconfiguredBookingService.java), [CustomerBookingController.java](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/backend/logistics-api/src/main/java/com/logistics/platform/booking/controller/CustomerBookingController.java) — Added `GET /api/v1/customers/bookings/{id}/tracking` with customer ownership check, masked driver phone/vehicle registration, stale-location detection (>10 min), and explicit `POLLING` mode (15s).
   - [customerService.js](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/frontend/web-app/src/services/api/customerService.js) & [CustomerTrackingPage.jsx](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/frontend/web-app/src/modules/customer/CustomerTrackingPage.jsx) — Polls `/customers/bookings/{id}/tracking` every 15s for active trips; displays assigned partner (masked), GPS coordinates, timestamp, ETA, and stale warning.
2. **Wired Real Device GPS Publishing in Agent Portal**
   - [driverTrackingService.js](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/frontend/web-app/src/services/driver/driverTrackingService.js) *(new)* — Posts real browser GPS coordinates to `POST /api/v1/tracking/driver-location`.
   - [useDriverLocationPermission.js](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/frontend/web-app/src/modules/driver/hooks/useDriverLocationPermission.js), [DriverPortalContext.jsx](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/frontend/web-app/src/modules/driver/context/DriverPortalContext.jsx), [DriverActiveTripPage.jsx](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/frontend/web-app/src/modules/driver/DriverActiveTripPage.jsx) — Captures `position.coords` from `getCurrentPosition`/`watchPosition` and publishes throttled updates (every 15s) during active trips (never fabricates coords; failures never block delivery progression).
3. **Fixed Customer Razorpay Checkout Bug & Flow**
   - [CustomerPaymentsPage.jsx](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/frontend/web-app/src/modules/customer/CustomerPaymentsPage.jsx) — Fixed broken call from non-existent `customerService.listBookings()` to `customerService.getBookings()` and fixed field mapping (`b.id` → `b.bookingId || b.id`, added `b.fareBreakdown?.totalInr` fallback).
   - [CustomerBookingPage.jsx](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/frontend/web-app/src/modules/customer/CustomerBookingPage.jsx) — Added **Pay Now (Razorpay Test)** button after booking creation and preserved `?bookingId=` on **Track Shipment**.
4. **Hardened Razorpay Refund Guard**
   - [PaymentService.java](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/backend/logistics-api/src/main/java/com/logistics/platform/payment/service/PaymentService.java) — Rejects Razorpay refund calls with HTTP `409 RAZORPAY_PAYMENT_ID_MISSING` when `razorpay_payment_id` is null/blank.
5. **Cross-Portal Notifications & Row Locking**
   - [PostgresAdminOperationsService.java](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/backend/logistics-api/src/main/java/com/logistics/platform/admin/service/PostgresAdminOperationsService.java) — Added `FOR UPDATE OF b` / `FOR UPDATE` locking on admin assign/cancel, expired stale `OFFERED` rows on admin assignment, and inserted `IN_APP` notifications for both customer and assigned driver.
   - [PostgresDriverTripService.java](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/backend/logistics-api/src/main/java/com/logistics/platform/driver/service/PostgresDriverTripService.java) — Emits customer `IN_APP` notification upon Proof of Delivery completion.
6. **Added Cross-Portal Integration Tests**
   - [CrossPortalIntegrationTest.java](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/backend/logistics-api/src/test/java/com/logistics/platform/CrossPortalIntegrationTest.java) *(new)* — Verifies auth/RBAC/payload contracts across customer tracking, driver GPS telemetry, driver offer accept, and logout.
   - [OtpLoginAndPayments.test.jsx](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/frontend/web-app/src/modules/auth/__tests__/OtpLoginAndPayments.test.jsx) — Fixed `getBookings` mock and added test verifying pending unpaid bookings render the Razorpay Test checkout button.

---

## 4. OTP Authentication Results

| Check | Result | Evidence |
| --- | --- | --- |
| Mobile-only UI (no email/password or forgot-password) | **PASS** | `LoginPage.jsx` + `RegisterPage.jsx` verified by `OtpLoginAndPayments.test.jsx` |
| `POST /api/v1/auth/otp/send` + `verify` + `refresh` + `logout` | **PASS** (mocked) / **NOT VERIFIED** (live) | `OtpAuthController.java`, `AuthOtpService.java`, `OtpAndPaymentsSecurityTest.java` |
| Phone validation (`^[6-9][0-9]{9}$`) & Indian `+91` normalization | **PASS** | `PhoneNumberUtils` + frontend regex |
| Resend cooldown, hourly phone/IP rate limits, `pg_advisory_xact_lock` | **PASS** (code audit) | `AuthOtpService.java` lines 113, 357–408 |
| Single-use OTP consumption, expiry, max attempts | **PASS** (code audit + unit tests) | `AuthOtpService.java` lines 196–239 |
| Google reCAPTCHA v3 server verification (action + score + hostname) | **PASS** (mocked) / **CONFIGURATION REQUIRED** (live) | `RecaptchaService.java`; `VITE_GOOGLE_RECAPTCHA_SITE_KEY` missing in frontend `.env` |
| Admin allowlist double-lock (`ADMIN_ALLOWED_PHONE_NUMBERS`) | **CONFIGURATION REQUIRED** | Enforced fail-closed in `prod`; missing in local backend `.env` |
| Refresh token rotation & logout session revocation | **PASS** (code audit + 401 test) | `auth_sessions` SHA-256 hashed; `CrossPortalIntegrationTest.logoutRequiresAuthenticationAndRejectsAnonymousCalls` |

---

## 5. Fast2SMS Smart OTP Integration Results

- **Provider client:** [Fast2SmsClient.java](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/backend/logistics-api/src/main/java/com/logistics/platform/auth/service/Fast2SmsClient.java) calls official `POST /dev/otp/send` (`{mobile, otp_id, otp_length, otp_expiry}`) and `POST /dev/otp/verify` (`{mobile, otp}`) with `authorization: <API_KEY>` (no `Bearer` prefix).
- **Logging safety:** Never logs API keys, template IDs, OTP codes, raw phone numbers, or response bodies.
- **Automated test status:** **PASS** (mocked via `Fast2SmsClientTest`).
- **Live SMS delivery:** **NOT VERIFIED** (strictly skipped during automated testing — no real SMS sent).
- **Backend `.env` keys:** `FAST2SMS_API_KEY`, `FAST2SMS_OTP_ID`, `FAST2SMS_OTP_EXPIRY`, `FAST2SMS_OTP_LENGTH` are all `<SET>`.

---

## 6. Role-Based Portal Connectivity

| Role | Portal Route | Protected Backend Prefix | Status |
| --- | --- | --- | --- |
| `CUSTOMER` | `/customer/*` | `/api/v1/customers/**`, `/api/v1/payments/{orders,verify,my}` | **PASS** (MockMvc) / **NOT VERIFIED** (live) |
| `DRIVER` | `/driver/*` | `/api/v1/driver/**`, `/api/v1/drivers/**`, `/api/v1/vehicles/**`, `/api/v1/tracking/**` | **PASS** (MockMvc) / **NOT VERIFIED** (live) |
| `SUPER_ADMIN` | `/super-admin/*` | `/api/v1/admin/**`, `/api/v1/payments/admin/**` | **PASS** (MockMvc) / **NOT VERIFIED** (live) |

- Cross-role isolation verified by `CrossPortalIntegrationTest`, `AdminOperationsControllerSecurityTest`, `OtpAndPaymentsSecurityTest`, `SuperAdminRouteInventoryTest`, and `ProtectedRoute.test.jsx`.
- **Customer Notifications page:** `/customer/notifications` now renders `CustomerNotificationsPage` backed by `GET /api/v1/customers/notifications`, `/unread-count`, `PATCH /{id}/read`, and `PATCH /read-all` (`PASS` in MockMvc + Vitest; `NOT VERIFIED` live).

---

## 7. Tracking & Google Maps Results

| Feature | Status | Details |
| --- | --- | --- |
| Agent GPS → Spring Boot (`POST /api/v1/tracking/driver-location`) | **PASS** (MockMvc) / **NOT VERIFIED** (live device) | Throttled to 15s during active trips; rejects unauthenticated (401), customer (403), invalid coords (400), non-owner, and non-active bookings |
| Customer Tracking (`GET /api/v1/customers/bookings/{id}/tracking`) | **PASS** (MockMvc) / **NOT VERIFIED** (live) | **HTTP Polling (15s)**; masked agent phone & vehicle plate; stale warning (>10 min) |
| Super Admin Live Tracking (`GET /api/v1/admin/live-tracking`) | **PASS** (MockMvc) / **NOT VERIFIED** (live) | **HTTP Polling (15s)** with auto-refresh toggle and stale count badge |
| Supabase Realtime Push | **NOT VERIFIED / NOT ENABLED** | Custom HS256 OTP JWT does not populate Supabase `auth.uid()` for Realtime RLS. Polling is used truthfully instead |
| Google Maps JS API (Interactive Map) | **PASS** (fallback + build) / **CONFIGURATION REQUIRED** (live key referrer) | Reusable `GoogleDeliveryMap.jsx` embedded in `CustomerTrackingPage`, `DriverActiveTripPage`, and `AdminLiveTrackingPage` using strictly browser key `VITE_GOOGLE_MAPS_API_KEY` (never server key). Supports single-route markers + polyline and multi-delivery Super Admin fleet markers. Falls back cleanly if key missing or `gm_authFailure`. Browser GPS pauses in background tabs / locked screens (documented inline). |

---

## 8. Delivery Completion OTP Status

- **Pickup OTP (4-digit, sender → driver):** **PASS** (implemented in `PostgresDriverOfferService.acceptOffer` & verified in `PostgresDriverTripService.transitionTrip` with SHA-256 hash and 5-attempt lockout).
- **Drop-off Delivery Completion OTP (`public.delivery_completion_otps`, 6-digit, distinct from Login OTP & Pickup OTP):** **PASS** (MockMvc + code audit) / **NOT VERIFIED** (live DB).
  - Customer requests OTP: `POST /api/v1/customers/bookings/{id}/delivery-otp` (salted HMAC-SHA256 hash stored only, 15-min expiry, max 5 attempts, prior active OTP invalidated, `IN_APP` notification sent, `trip_tracking_events` logged).
  - Agent verifies OTP: `POST /api/v1/driver/trips/{tripId}/verify-delivery-otp` (locks booking & OTP row `FOR UPDATE`, verifies driver ownership + `IN_TRANSIT`/`ARRIVED_DROP` stage + constant-time HMAC match, single-use consume, logs `DELIVERY_OTP_VERIFIED` / `DELIVERY_OTP_FAILED` + `booking_status_history`).
  - POD guard: `PostgresDriverTripService.submitProofOfDelivery()` blocks completion with `409 DELIVERY_OTP_REQUIRED` if the customer requested a drop-off OTP that is not yet verified, and notifies both Customer and Super Admin upon completion.
  - UI wired in `CustomerTrackingPage.jsx` and `DriverActiveTripPage.jsx`.
  - Requires pending migration `20261228130001_otp_tracking_and_auth_sessions.sql` applied on target Supabase DB.

---

## 9. Razorpay TEST Mode Results

| Check | Status | Details |
| --- | --- | --- |
| TEST mode enforced (`rzp_test_` prefix) | **PASS** | Confirmed `RAZORPAY_KEY_ID` starts with `rzp_test_`; `RazorpayClient` blocks `rzp_live_` unless `RAZORPAY_LIVE_APPROVED=true` |
| Backend secret isolation | **PASS** | Zero matches for `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, `rzp_test_`, or `rzp_live_` in `frontend/web-app/src` |
| Order creation (`POST /api/v1/payments/orders`) | **PASS** (mocked) / **NOT VERIFIED** (live) | Locks booking row, derives authoritative fare from DB, prevents duplicate captured payment |
| Signature verification (`POST /api/v1/payments/verify`) | **PASS** (mocked) / **NOT VERIFIED** (live) | Constant-time HMAC-SHA256 verification before marking `CAPTURED` |
| Webhook HMAC + deduplication (`POST /api/v1/payments/webhook`) | **PASS** (mocked) / **NOT VERIFIED** (live) | Verifies HMAC **before** touching DB; rejects invalid signature with `401`; deduplicates via `payment_webhook_events.external_event_id` |
| Refund guard (`POST /api/v1/payments/admin/{id}/razorpay-refund`) | **PASS** (mocked) / **NOT VERIFIED** (live) | SUPER_ADMIN only; now rejects blank `razorpay_payment_id` with `409`; no real refunds executed |

---

## 10. Database Compatibility & Pending Migrations

- **Baseline tables aligned:** `profiles`, `user_roles`, `customer_profiles`, `driver_profiles`, `driver_documents`, `driver_assignments`, `vehicles`, `vehicle_categories`, `service_zones`, `pricing_rules`, `bookings`, `booking_stops`, `booking_status_history`, `fare_breakdowns`, `delivery_proofs`, `trip_locations`, `payments`, `payment_refunds`, `payment_webhook_events`, `driver_earnings`, `support_tickets`, `disputes`, `notifications`, `admin_audit_logs`, `system_settings`.
- **CHECK constraint verified:** `payment_refunds.status IN ('INITIATED', 'PROCESSED', 'FAILED')` matches `PostgresAdminOperationsService`.
- **RLS policies:** Enabled across baseline and additive migrations; no `permitAll()` on `/admin/**`, `/driver/**`, `/customers/**`, `/tracking/**`, or `/payments/admin/**`.
- **Pending additive migrations (NOT executed on shared Supabase):**
  1. [20261228130001_otp_tracking_and_auth_sessions.sql](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/database/supabase/migrations/20261228130001_otp_tracking_and_auth_sessions.sql) — `auth_otp_challenges`, `auth_sessions`, `delivery_completion_otps`, `booking_tracking_state`, `profiles.{phone_verified_at,last_login_at}`. Also documents security hardening note: `REVOKE UPDATE (phone) ON public.profiles FROM authenticated;`.
  2. [20261229150015_super_admin_dashboard_extensions.sql](file:///c:/Users/91897/Desktop/Kiran_documents/PORTER/logistics-platform/database/supabase/migrations/20261229150015_super_admin_dashboard_extensions.sql) — optional extended admin tables (`dispute_evidence`, `dispute_status_history`, `report_exports`, etc.; service gracefully guards with `tableExists()`).

---

## 11. Security Findings & Secret Exposure Audit

- **Git ignore check:** **PASS** — `backend/logistics-api/.env` and `frontend/web-app/.env` are ignored by `.gitignore`; only `.env.example` templates are tracked.
- **Frontend source secret scan:** **PASS** — Zero secrets, tokens, or `rzp_test_`/`rzp_live_` values found in `frontend/web-app/src`. (The single string hit `FAST2SMS_API_KEY` at `LoginPage.jsx:228` is a harmless UI config-pending hint label.)
- **Residual hardening item (LOW/MEDIUM):** Existing migration `20261224150012` grants `UPDATE (full_name, phone, avatar_path)` on `public.profiles` to `authenticated`. Because Mobile OTP authenticates by phone number, apply `REVOKE UPDATE (phone) ON public.profiles FROM authenticated;` during the next reviewed DB migration.

---

## 12. Automated Test & Build Results

| Suite | Command / Runner | Result | Status |
| --- | --- | --- | --- |
| Backend Maven `test` | Java 21, ByteBuddy `-javaagent`, Surefire | **338 / 338 passed**, 0 failures, 0 errors, 0 skipped (`01:56 min`, `BUILD SUCCESS`) | **PASS** |
| Frontend Vitest | `vitest.mjs run` via Node *(npm not on PATH)* | **17 / 17 test files**, **75 / 75 tests passed** (`42.94s`) | **PASS** |
| Frontend Vite build | `vite.js build` via Node *(npm not on PATH)* | **1,806 modules transformed**, zero warnings (`41.81s`) | **PASS** |
| Whitespace / patch check | `git diff --check` | Exit code `0` (LF/CRLF advisories only) | **PASS** |
| Live HTTP / DB E2E smoke test | Port `8080` status check | `PORT_8080 = NOT_LISTENING` inside sandbox | **NOT VERIFIED** |

---

## 13. Missing Environment Variables (Key Names Only — Zero Values)

- **Backend `backend/logistics-api/.env`:** Missing `APP_OTP_HASH_PEPPER`, `ADMIN_ALLOWED_PHONE_NUMBERS`, `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`, `GOOGLE_RECAPTCHA_SITE_KEY`. (Already `<SET>`: `SUPABASE_DB_*`, `SUPABASE_JWKS_URI`, `FAST2SMS_*`, `GOOGLE_RECAPTCHA_SECRET_KEY`, `GOOGLE_RECAPTCHA_ALLOWED_HOSTNAMES`, `GOOGLE_MAPS_SERVER_API_KEY`, `RAZORPAY_*` [TEST prefix], `APP_CORS_ALLOWED_ORIGINS`, `APP_JWT_SECRET`.)
- **Frontend `frontend/web-app/.env`:** Missing `VITE_GOOGLE_RECAPTCHA_SITE_KEY`. Duplicate key lines exist for `VITE_API_BASE_URL`, `VITE_SUPABASE_URL`, and `VITE_SUPABASE_PUBLISHABLE_KEY` (empty lines followed by populated lines — clean these up locally).

---

## 14. Deployment Blockers & Four-Feature Summary

| Core Feature | Status | Notes |
| --- | --- | --- |
| 1. Delivery Completion OTP | **PASS** (MockMvc + code) / **NOT VERIFIED** (live DB) | Requires migration `20261228130001` applied manually |
| 2. Customer Notifications | **PASS** (MockMvc + Vitest) / **NOT VERIFIED** (live DB) | Reuses `public.notifications`; emits across all 8 lifecycle events |
| 3. Automatic Agent Dispatch | **PASS** (unit + code) / **NOT VERIFIED** (live DB) | Scheduler enabled opt-in via `app.dispatch.scheduler-enabled=true` |
| 4. Interactive Google Maps | **PASS** (component + fallback) / **CONFIGURATION REQUIRED** (live key referrer) | Browser GPS pauses in background tabs / locked screens |

### Remaining Deployment Steps
1. **Rebuild & restart backend from `feature/super-admin-complete-dashboard`** (`backend/logistics-api/run-dev-db.ps1`) so the running JVM serves all new controllers (`AdminOperationsController`, `OtpAuthController`, `PaymentController`, `CustomerNotificationController`, tracking, and delivery OTP endpoints).
2. **Apply pending Supabase migrations manually** after review (`20261228130001`, `20261229150015`) and revoke direct client `UPDATE (phone)` on `public.profiles`.
3. **Populate missing env vars** listed in §13 before live OTP, reCAPTCHA v3, Supabase user provisioning, or Admin login verification.
4. **Optional background dispatch retry:** Set `app.dispatch.scheduler-enabled=true` in runtime config when ready for automatic 30s expiry/retry polling.
5. **Execute controlled live E2E test** (Scenario A–N) using isolated test accounts, approved test phone, Razorpay TEST card/UPI, HTTP-referrer-restricted Google Maps browser key, and real device GPS once the backend is running with `dev-db` / staging Supabase.
