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
    API->>API: Read app_metadata.role (never user_metadata)
    API->>DB: Query via HikariCP (SSL required)
    DB-->>API: Rows
    API-->>U: ApiResponse<T>
```

## Critical Security Controls

- **Backend is authoritative**: React `ProtectedRoute` is strictly UX. Spring Security enforces `hasRole('SUPER_ADMIN')` on `/api/v1/admin/**` (both filter chain and `@PreAuthorize`).
- **Role escalation prevention**:
  - Frontend signup never sends a role claim.
  - Backend reads `app_metadata.role` (or `user_role`), never mutable `user_metadata`.
  - PostgreSQL `public.has_role()` checks `public.user_roles` with `SECURITY DEFINER` and `SET search_path = public`.
  - Column-level `GRANT UPDATE` restricts self-updates on `profiles` and `driver_profiles` so users cannot modify `account_status` or `kyc_status`.
- **Fail-closed defaults**:
  - When `SUPABASE_JWKS_URI` is blank, protected routes return `HTTP 401`.
  - When `DataSource` is not configured (`dev` profile), admin endpoints return `HTTP 503 DATABASE_NOT_CONFIGURED` instead of fake KPIs.
- **Private Storage**: All 5 buckets (`driver-documents`, `vehicle-documents`, `profile-avatars`, `booking-attachments`, `support-attachments`) are created with `public = FALSE`, MIME whitelists, and size caps.
- **Secrets handling**: Never commit `.env`, database passwords, Razorpay secrets, Google Maps server keys, or Supabase service-role keys.
- **External Integrations Pending Credentials**:
  - Razorpay order creation, HMAC-SHA256 signature verification, and webhook deduplication (`payment_webhook_events`) require `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, and `RAZORPAY_WEBHOOK_SECRET`.
  - Google Maps server-side route/distance validation requires `GOOGLE_MAPS_SERVER_API_KEY`.
