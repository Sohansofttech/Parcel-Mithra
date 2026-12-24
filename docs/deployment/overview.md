# PARCEL MITHRA — Deployment Overview (Planned)

No deployment pipelines are executed during the foundation phase.

## Recommended Production Topology

- **Frontend (`frontend/web-app`)**: Build with `npm run build` and deploy static `dist/` assets behind a CDN with SPA fallback routing.
- **Backend (`backend/logistics-api`)**: Package with `mvn package -DskipTests`, containerize on a Java 21 slim runtime, and run with `SPRING_PROFILES_ACTIVE=prod`.
- **Database & Services**: Managed Supabase PostgreSQL (pooler URL with TLS), Supabase Auth, Supabase Storage (private KYC buckets), and Supabase Realtime.

## Production Security Checklist

- Disable Swagger UI / API docs (`application-prod.yml` already sets `enabled: false`).
- Configure exact production origins in `APP_CORS_ALLOWED_ORIGINS`.
- Verify `SUPABASE_JWT_ISSUER` and `SUPABASE_JWT_JWKS_URI` are set.
- Store `SUPABASE_DB_PASSWORD`, `RAZORPAY_KEY_SECRET`, and `RAZORPAY_WEBHOOK_SECRET` in a secret manager.
- Apply and audit RLS policies in Supabase before launch.
