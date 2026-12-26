# PARCEL MITHRA — Security, Auth & RLS Architecture

## Authentication Flow

```mermaid
sequenceDiagram
    participant U as Browser (React)
    participant SA as Supabase Auth
    participant API as Spring Boot API
    participant DB as Supabase PostgreSQL

    U->>SA: Sign in (email/password)
    SA-->>U: Signed JWT + Refresh Token
    U->>API: GET /api/v1/admin/dashboard (Bearer JWT)
    API->>SA: Verify signature via JWKS + issuer + expiry
    API->>DB: Verify active role in public.user_roles + profiles
    DB-->>API: Role = SUPER_ADMIN (account_status = ACTIVE)
    API->>DB: Query via HikariCP (SSL required)
    DB-->>API: Rows
    API-->>U: ApiResponse<T>
```

## First Super Admin Bootstrap Procedure

No Super Admin password or account is hardcoded or auto-seeded. Provision the first `SUPER_ADMIN` manually:

1. Ensure the canonical 35-table migrations have been applied to Supabase PostgreSQL.
2. Create the operator user in **Supabase Dashboard → Authentication → Users** (email confirmed, strong password).
3. Review and manually execute [bootstrap_first_super_admin.sql](../../database/manual/bootstrap_first_super_admin.sql) in the **Supabase SQL Editor** after replacing `REPLACE_WITH_ADMIN_EMAIL`. This atomically activates `public.profiles`, inserts `'SUPER_ADMIN'` into `public.user_roles`, sets server-controlled `auth.users.raw_app_meta_data.role = 'SUPER_ADMIN'`, and records a `BOOTSTRAP_SUPER_ADMIN` entry in `public.admin_audit_logs`.
4. Enable the **Custom Access Token Hook** (`public.custom_access_token_hook`) under **Supabase Dashboard → Authentication → Hooks**.
5. Configure `frontend/web-app/.env`:
   - `VITE_SUPABASE_URL`
   - `VITE_SUPABASE_PUBLISHABLE_KEY`
   - `VITE_API_BASE_URL=http://localhost:8080/api/v1`
   - `VITE_AUTH_REQUIRED=true` *(enables `/auth/login` and role-guarded portal routes locally; production builds always enforce auth)*
6. Configure `backend/logistics-api/.env`:
   - `SPRING_PROFILES_ACTIVE=dev-db`
   - `SUPABASE_JWT_ISSUER_URI=https://<project-ref>.supabase.co/auth/v1`
   - `SUPABASE_JWKS_URI=https://<project-ref>.supabase.co/auth/v1/.well-known/jwks.json`
7. Restart the backend and frontend, visit `/auth/login`, sign in with the bootstrapped account, and access all Super Admin management pages.

## Critical Security Controls

- **Backend is authoritative**: React `ProtectedRoute` is strictly UX. Spring Security enforces `hasRole('SUPER_ADMIN')` on `/api/v1/admin/**` (both filter chain and `@PreAuthorize`).
- **Role escalation prevention**:
  - Frontend signup never sends a role claim.
  - When a `DataSource` is configured, `SupabaseJwtAuthenticationConverter` verifies roles directly against `public.user_roles` joined with `public.profiles` (`account_status = 'ACTIVE'`) using the verified JWT `sub` UUID, failing closed on missing rows, suspended accounts, or DB errors.
  - Mutable client `user_metadata` is never trusted for role claims.
  - Only when no `DataSource` is configured (`dev` profile) does the converter fall back to `app_metadata.role` / `user_role`.
  - PostgreSQL `private.has_role()` checks `public.user_roles` with `SECURITY DEFINER` and `SET search_path = ''`.
  - Column-level `GRANT UPDATE` restricts self-updates on `profiles` and `driver_profiles` so users cannot modify `account_status` or `kyc_status`.
- **Automatic token refresh**: Axios intercepts `401` responses on authenticated requests, deduplicates concurrent refreshes via `supabase.auth.refreshSession()`, and retries once with the refreshed access token.
- **Fail-closed defaults**:
  - When `SUPABASE_JWKS_URI` is blank, protected routes return `HTTP 401`.
  - When `DataSource` is not configured (`dev` profile), admin endpoints return `HTTP 503 DATABASE_NOT_CONFIGURED` instead of fake KPIs.
- **Private Storage**: All 5 buckets (`driver-documents`, `vehicle-documents`, `profile-avatars`, `booking-attachments`, `support-attachments`) are created with `public = FALSE`, MIME whitelists, and size caps.
- **Secrets handling**: Never commit `.env`, database passwords, Razorpay secrets, Google Maps server keys, or Supabase service-role keys.
- **External Integrations Pending Credentials**:
  - Razorpay order creation, HMAC-SHA256 signature verification, and webhook deduplication (`payment_webhook_events`) require `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, and `RAZORPAY_WEBHOOK_SECRET`.
  - Google Maps server-side route/distance validation requires `GOOGLE_MAPS_SERVER_API_KEY`.
