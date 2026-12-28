# PARCEL MITHRA — Canonical 35-Table Migration Execution Guide

Target: **Supabase PostgreSQL 17** (`nhhfccgxdngwkgklyfhh`, `ap-south-1` Mumbai)
Status: **Ready for team review & manual execution — NOT applied to production.**

## Option A — Supabase SQL Editor (Single Atomic Run)

1. Confirm target project **PARCEL MITHRA** (`nhhfccgxdngwkgklyfhh`) is empty and backed up.
2. Open **SQL Editor → New Query**.
3. Paste the full contents of `database/manual/parcel_mithra_canonical_35_table_consolidated.sql`.
4. Click **Run** (wrapped in `BEGIN; ... COMMIT;` — rolls back automatically on any error).
5. Enable the **Custom Access Token Hook**:
   - Go to **Authentication → Hooks → Customize Access Token (JWT) Claims**.
   - Select `public.custom_access_token_hook`.
   - Save. New/refreshed JWTs now include trusted `app_metadata.role` and `user_role` from `public.user_roles`.
6. *(Optional manual step)* Create the 5 private Storage buckets (`driver-documents`, `vehicle-documents`, `profile-avatars`, `booking-attachments`, `support-attachments`) and run Step 2 of `database/supabase/storage/recommended_storage_policies.sql`.
7. Run **Database → Advisors → Security & Performance** and verify zero critical warnings.

## Option B — Supabase CLI (Versioned Migrations)

```bash
supabase link --project-ref nhhfccgxdngwkgklyfhh
supabase db push --dry-run
supabase db push
```
*(Uses `database/supabase/migrations/20261224150001..12_*.sql`.)*

## Connecting Spring Boot (`dev-db` / `prod`)

1. Copy exact JDBC connection details from Supabase Dashboard → **Connect** (use Session Pooler for IPv4-only environments with `sslmode=require`).
2. Populate `backend/logistics-api/.env` (never commit):
   - `SUPABASE_DB_URL`
   - `SUPABASE_DB_USERNAME`
   - `SUPABASE_DB_PASSWORD`
   - `SUPABASE_JWT_ISSUER_URI`
   - `SUPABASE_JWKS_URI`
3. Start with `--spring.profiles.active=dev-db`.
4. Probe `GET /api/v1/health` and verify `"databaseStatus":"CONNECTED"` and `"authStatus":"CONFIGURED"`.

> **Never** use `ddl-auto=update` in production and **never** mix Flyway with Supabase CLI on the same database.
