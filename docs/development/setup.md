# PARCEL MITHRA — Local Development Setup

## Prerequisites

- Java 21 (Eclipse Temurin / OpenJDK)
- Apache Maven 3.9+
- Node.js 20+ and npm 10+ (for React/Vite tooling only)

## Backend (`backend/logistics-api`)

### Start without database (`dev` profile)

The `dev` profile starts cleanly without Supabase credentials so you can verify API wiring immediately. DataSource auto-configuration is excluded in this profile.

```powershell
cd backend/logistics-api
mvn spring-boot:run
```

Check health:

```bash
curl http://localhost:8080/api/v1/health
```

### Important: `.env` files are not loaded automatically

Spring Boot does **not** read `.env` files automatically. The `application.yml` reads variables from JVM system properties and operating-system environment variables only (`${VAR:default}`). Copying `.env.example` to `.env` is not sufficient by itself — you must export the variables into your shell session before running Maven.

### Load database credentials (PowerShell)

Use these steps on Windows PowerShell. Do not print or log password values.

```powershell
cd backend/logistics-api

# Copy the template if you have not already
if (-not (Test-Path .env)) { Copy-Item .env.example .env }

# Edit .env with your local Supabase PostgreSQL credentials, then load them:
Get-Content .env | Where-Object { $_ -match '=' -and -not ($_ -match '^\s*#') } | ForEach-Object {
    $parts = $_.Split('=', 2)
    [Environment]::SetEnvironmentVariable($parts[0].Trim(), $parts[1].Trim(), [EnvironmentVariableTarget]::Process)
}

# Verify variables are loaded without printing secrets
(Get-Item Env:\SUPABASE_DB_URL).Length -gt 0
(Get-Item Env:\SUPABASE_DB_USERNAME).Length -gt 0
(Get-Item Env:\SUPABASE_DB_PASSWORD).Length -gt 0
```

### Load database credentials (Bash / Git Bash)

```bash
cd backend/logistics-api

# Copy the template if you have not already
[ -f .env ] || cp .env.example .env

# Edit .env with your local Supabase PostgreSQL credentials, then load them:
set -a
. .env
set +a

# Verify variables are loaded without printing secrets
[ -n "${SUPABASE_DB_URL}" ] && [ -n "${SUPABASE_DB_USERNAME}" ] && [ -n "${SUPABASE_DB_PASSWORD}" ]
```

### Start with Supabase PostgreSQL (`dev-db` profile)

After explicit approval and manual migration execution, run with the `dev-db` profile:

```powershell
mvn spring-boot:run -Dspring-boot.run.profiles=dev-db
```

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev-db
```

Database connectivity is controlled by the Spring Boot profile:

| Profile | Behavior | Required Variables |
|---|---|---|
| `dev` (default) | Starts without database; DataSource auto-configuration excluded | None |
| `dev-db` | Connects to Supabase PostgreSQL; JPA/Hibernate enabled | `SUPABASE_DB_URL`, `SUPABASE_DB_USERNAME`, `SUPABASE_DB_PASSWORD` |

## Frontend (`frontend/web-app`)

### Environment configuration

Copy the template and edit it:

```powershell
cd frontend/web-app
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

```bash
cd frontend/web-app
[ -f .env ] || cp .env.example .env
```

Then install and run:

```powershell
npm install
npm run dev
```

```bash
npm install
npm run dev
```

Frontend runs at `http://localhost:5173` and probes `http://localhost:8080/api/v1/health`.

### Frontend environment variables

| Variable | Purpose | Visibility |
|---|---|---|
| `VITE_API_BASE_URL` | Base URL for the backend API. Default: `http://localhost:8080/api/v1` | Public (browser-visible) |
| `VITE_SUPABASE_URL` | Supabase project URL used by the Supabase client | Public (browser-visible) |
| `VITE_SUPABASE_ANON_KEY` | Supabase anonymous key for client-side authentication | Public (browser-visible) |
| `VITE_GOOGLE_MAPS_API_KEY` | Google Maps Platform key for browser-side maps | Public (browser-visible) |

**Important:** All `VITE_*` variables are embedded in the frontend bundle and visible in the browser. Never place service-role keys, database passwords, Razorpay secrets, or other private credentials in `VITE_*` variables.

If you use `VITE_GOOGLE_MAPS_API_KEY`, restrict it with HTTP referrer restrictions in the Google Cloud Console so it cannot be abused from other domains.

## Security

- Never commit `.env` files. `.env`, `.env.*`, `.env.local`, and `.env.production` are gitignored. Only `.env.example` templates are tracked.
- Use separate credentials for local, test, and production environments. Do not reuse production secrets locally.
- Rotate any credential that may have been exposed, including database passwords and API keys.
- Keep Razorpay secrets (`RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`) and Supabase service-role keys backend-only. Never expose them to the frontend.
- Verification commands in this guide check that variables are present without printing their values.

## Running Tests

Backend:

```powershell
mvn test
```

```bash
mvn test
```

Frontend build (no tests configured yet):

```powershell
npm run build
```

```bash
npm run build
```