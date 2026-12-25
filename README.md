# PARCEL MITHRA — Smart Logistics & Delivery Platform

> *Move Smarter. Deliver Better.*

**Parcel Mithra** is a smart **two-wheeler-only** logistics and delivery platform (`MOTORCYCLE`, `SCOOTER`, and `ELECTRIC_TWO_WHEELER`, max payload `50 kg`) connecting customers, verified riders, and fleet operators across **Bengaluru, Karnataka, India**. It provides three independent role-based portals — **Customer**, **Driver**, and **Super Admin** — backed by a modular **Java 21 + Spring Boot** REST API and **Supabase** (PostgreSQL, Auth, Storage, Realtime).

Repository: <https://github.com/Sohansofttech/Parcel-Mithra>

> **Current Phase:** Project Foundation (monorepo scaffolding, build pipelines, health check, routing placeholders, database schema plan, and API contracts). Feature workflows such as booking creation, live tracking, Razorpay checkout, and SMS/OTP are intentionally **not implemented yet**.

## Monorepo Structure

```text
logistics-platform/
├── frontend/web-app/       # React 18 + Vite + JS + Tailwind CSS (Customer, Driver, Admin portals)
├── backend/logistics-api/  # Java 21 + Spring Boot 3 + Maven REST API (ONLY backend)
├── database/               # SQL schema migrations, RLS policy drafts, seed notes (NOT auto-executed)
├── docs/                   # Architecture, API, database, development, and deployment docs
├── scripts/                # Developer helper scripts
├── .gitignore
├── .editorconfig
├── CONTRIBUTING.md
└── README.md
```

## Technology Stack

| Layer | Technologies |
| --- | --- |
| **Frontend** | React 18, Vite, JavaScript (no TS), Tailwind CSS, React Router DOM, Axios, Lucide React |
| **Backend** | Java 21, Spring Boot 3.4, Maven, Spring Security (OAuth2 Resource Server JWT), Spring Data JPA, Hibernate, Bean Validation, PostgreSQL Driver, Springdoc OpenAPI |
| **Data & Cloud** | Supabase PostgreSQL, Supabase Auth, Supabase Storage, Supabase Realtime |
| **Planned Integrations** | Google Maps Platform, Razorpay Payment Gateway, SMS/OTP provider |

## Prerequisites

- **Java 21** (OpenJDK / Temurin)
- **Apache Maven 3.9+**
- **Node.js 20+** and **npm 10+**
- *(Optional for DB connection later)* A Supabase project URL, database credentials, and anon key

## Quick Start

### 1. Backend (`logistics-api`)

```bash
cd backend/logistics-api
cp .env.example .env
# Populate environment variables if connecting to Supabase PostgreSQL.
# Spring Boot does not load .env automatically; export variables first.
mvn spring-boot:run
```

By default the `dev` profile starts cleanly without Supabase credentials so you can verify API wiring immediately. Database connectivity is controlled by the Spring Boot profile, not by a `DB_ENABLED` flag:

| Profile | Behavior | Required Variables |
|---|---|---|
| `dev` (default) | Starts without database; DataSource auto-configuration excluded | None |
| `dev-db` | Connects to Supabase PostgreSQL; JPA/Hibernate enabled | `SUPABASE_DB_URL`, `SUPABASE_DB_USERNAME`, `SUPABASE_DB_PASSWORD` |

To start with Supabase PostgreSQL:

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev-db
```

Verify the health check endpoint:

```bash
curl http://localhost:8080/api/v1/health
```

Run tests:

```bash
mvn test
```

### 2. Frontend (`web-app`)

```bash
cd frontend/web-app
cp .env.example .env
# Edit .env with VITE_API_BASE_URL (default: http://localhost:8080/api/v1)
npm install
npm run dev
```

Build for production:

```bash
npm run build
```

## Portal Routes (Foundation Placeholders)

- `/` — Platform overview & portal selector
- `/auth/login`, `/auth/register` — Authentication entry points
- `/customer` — Customer Portal shell (`CUSTOMER`)
- `/driver` — Driver Portal shell (`DRIVER`)
- `/admin` — Super Admin Portal shell (`SUPER_ADMIN`)

## Environment Variables

See:
- [frontend/web-app/.env.example](frontend/web-app/.env.example)
- [backend/logistics-api/.env.example](backend/logistics-api/.env.example)

Never commit `.env` files, database passwords, Razorpay secrets, or Supabase service-role keys.

## Documentation

- [Architecture Overview](docs/architecture/overview.md)
- [API Contracts](docs/api/endpoints.md)
- [Database Schema Plan](docs/database/schema-plan.md)
- [Development Guide](docs/development/setup.md)
- [Deployment Notes](docs/deployment/overview.md)
- [Database Folder Guide](database/README.md)
