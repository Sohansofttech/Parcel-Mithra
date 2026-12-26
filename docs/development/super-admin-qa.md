# PARCEL MITHRA — Super Admin QA Checklist (Member 3)

## Authentication & Authorization
- [ ] Unauthenticated request to `/api/v1/admin/**` returns `401 UNAUTHORIZED`.
- [ ] `CUSTOMER` JWT calling `/api/v1/admin/dashboard` returns `403 FORBIDDEN`.
- [ ] `DRIVER` JWT calling `/api/v1/admin/kyc` returns `403 FORBIDDEN`.
- [ ] `SUPER_ADMIN` JWT with unconfigured DB returns honest `503 DATABASE_NOT_CONFIGURED`.
- [ ] Sign-out clears Supabase session and redirects to `/auth/login`.

## Super Admin Portal Routes
- [ ] `/super-admin/dashboard` — real KPI cards, retry on error, no fake metrics.
- [ ] `/super-admin/customers` — search, status filter, pagination, audited suspend/activate modal.
- [ ] `/super-admin/drivers` — search, KYC/availability filters, pagination.
- [ ] `/super-admin/vehicles` — registration search, category & compliance display.
- [ ] `/super-admin/bookings` — booking # search, lifecycle status filter, payment status.
- [ ] `/super-admin/kyc` — status filter, approve/reject modals enforcing mandatory rejection reason (min 5 chars).
- [ ] `/super-admin/service-zones` — zone list with coordinates and radius.
- [ ] `/super-admin/vehicle-categories` — payload specs and active status.
- [ ] `/super-admin/support` — ticket and dispute tabs with pagination.
- [ ] `/super-admin/notifications` — unread filter and mark-as-read action.
- [ ] `/super-admin/settings` — read-only `system_settings` inspection.
- [ ] `/super-admin/profile` — role badge, refresh session, sign out.
- [ ] `/admin` redirects cleanly to `/super-admin/dashboard`.

## Security & Hygiene
- [ ] Zero secrets in frontend `VITE_*` variables or Git history.
- [ ] `npm audit` reports `0` vulnerabilities.
- [ ] `npm run build` succeeds cleanly.
- [ ] `mvn test` passes all unit and security tests.
