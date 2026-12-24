# Architecture Overview — PARCEL MITHRA

## System Context

**Parcel Mithra** (*Move Smarter. Deliver Better.*) is a smart logistics and transportation platform connecting customers, verified drivers, and fleet operators across Bengaluru, Karnataka, India, with a strict backend boundary:

- **Frontend (`frontend/web-app`)**: Single React 18 + Vite + JavaScript + Tailwind CSS application hosting three role-based portal shells (`Customer`, `Driver`, `Super Admin`).
- **Backend (`backend/logistics-api`)**: Java 21 + Spring Boot 3.4 modular monolith. This is the **only** backend; no Node.js/Express backend exists.
- **Data & Platform Services (Supabase)**:
  - **PostgreSQL**: Primary relational datastore accessed via Spring Data JPA / Hibernate (`ddl-auto=validate`).
  - **Auth**: Issues signed JWT access tokens validated by Spring Security OAuth2 Resource Server using Supabase JWKS.
  - **Storage**: Private buckets for driver KYC, RC, and insurance documents (accessed via signed URLs).
  - **Realtime**: Broadcasts authorized live location updates and booking status changes.

## External Integrations (Planned)

- **Google Maps Platform**: Client autocomplete/map rendering + backend route distance validation.
- **Razorpay**: Server-side order creation, HMAC-SHA256 payment signature verification, and webhook signature verification.
- **SMS/OTP Provider**: Adapter boundary behind the `notification` module.

## Backend Modular Structure

Each domain module under `com.logistics.platform` follows:

```text
<module>/
  controller/   # HTTP validation & ApiResponse wrapping (no business logic)
  service/      # @Transactional business logic & ownership checks
  repository/   # Spring Data JPA repositories
  entity/       # JPA entities mapped to Supabase PostgreSQL tables
  dto/          # Request/response Java records
  mapper/       # Entity <-> DTO mappers
  exception/    # Domain-specific ApiException subclasses
```

Planned domain modules: `auth`, `customer`, `driver`, `vehicle`, `booking`, `pricing`, `tracking`, `payment`, `notification`, `admin`.

## Security Principles

- Role claims are read from server-controlled `app_metadata.role` (or `user_role`), never from client-editable `user_metadata`.
- Protected endpoints fail closed (`HTTP 401`) when `SUPABASE_JWT_JWKS_URI` is not configured.
- Correlation IDs (`X-Correlation-Id`) are attached to every HTTP request, log MDC, and JSON response envelope.
- Database credentials, Razorpay secrets, and Supabase service-role keys never appear in frontend `VITE_*` variables.
