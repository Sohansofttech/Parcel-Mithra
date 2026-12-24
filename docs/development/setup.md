# PARCEL MITHRA — Local Development Setup

## Prerequisites

- Java 21 (Eclipse Temurin / OpenJDK)
- Apache Maven 3.9+
- Node.js 20+ and npm 10+ (for React/Vite tooling only)

## Running the Backend (Without Database)

The `dev` profile starts cleanly without Supabase credentials so you can verify API wiring immediately:

```bash
cd backend/logistics-api
mvn spring-boot:run
```

Check health:

```bash
curl http://localhost:8080/api/v1/health
```

## Running the Backend (With Supabase PostgreSQL)

After explicit approval and manual migration execution:

1. Copy `backend/logistics-api/.env.example` to `.env` (or export variables in your shell).
2. Populate `SUPABASE_DB_URL`, `SUPABASE_DB_USERNAME`, `SUPABASE_DB_PASSWORD`, `SUPABASE_JWT_ISSUER`, and `SUPABASE_JWT_JWKS_URI`.
3. Run with the `dev-db` profile:

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev-db
```

## Running the Frontend

```bash
cd frontend/web-app
cp .env.example .env
npm install
npm run dev
```

Frontend runs at `http://localhost:5173` and probes `http://localhost:8080/api/v1/health`.
