# PARCEL MITHRA — Deployment Requirements

The repository does not define a public Spring Boot backend host or API URL. Deploy the backend and set its public URL in the Vercel frontend environment before production API requests can succeed.

## Recommended Production Topology

- **Frontend (`frontend/web-app`)**: Vercel Root Directory `frontend/web-app`; build with `npm run build`; output directory `dist`. `vercel.json` supplies the React Router SPA fallback.
- **Backend (`backend/logistics-api`)**: Deploy on a Java 21 host, package with `mvn package -DskipTests`, and run with `SPRING_PROFILES_ACTIVE=prod`.
- **Database & Services**: Managed Supabase PostgreSQL (pooler URL with TLS), Supabase Auth, Supabase Storage (private KYC buckets), and Supabase Realtime.

## Frontend Environment (Vercel)

Set these names in the Production environment. The first value must be the public HTTPS URL of the deployed Spring Boot API, ending in `/api/v1`.

- `VITE_API_BASE_URL`
- `VITE_SUPABASE_URL`
- `VITE_SUPABASE_PUBLISHABLE_KEY`
- `VITE_GOOGLE_MAPS_API_KEY` (optional, if maps are enabled)

Only public browser-safe values belong in `VITE_*` variables. Keep database credentials and Supabase service-role credentials on the backend.

## Backend Environment

- `SPRING_PROFILES_ACTIVE=prod`
- `SERVER_PORT` (if required by the hosting provider)
- `SUPABASE_DB_URL`
- `SUPABASE_DB_USERNAME`
- `SUPABASE_DB_PASSWORD`
- `SUPABASE_JWT_ISSUER_URI` (Supabase Auth issuer URL ending in `/auth/v1`)
- `SUPABASE_JWKS_URI` (the corresponding Supabase Auth JWKS endpoint)
- `APP_CORS_ALLOWED_ORIGINS` (comma-separated exact origins, such as `https://parcel-mithra.vercel.app,https://www.parcelmithra.in`)

## Production Security Checklist

- Disable Swagger UI / API docs (`application-prod.yml` already sets `enabled: false`).
- Configure exact production origins in `APP_CORS_ALLOWED_ORIGINS`.
- Verify `SUPABASE_JWT_ISSUER_URI` and `SUPABASE_JWKS_URI` are set; production startup now requires both.
- Store `SUPABASE_DB_PASSWORD`, `RAZORPAY_KEY_SECRET`, and `RAZORPAY_WEBHOOK_SECRET` in a secret manager.
- Apply and audit RLS policies in Supabase before launch.
