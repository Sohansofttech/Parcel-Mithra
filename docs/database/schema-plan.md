# Database Schema Plan (Legacy v0 12-Table Draft — Superseded)

> **Superseded:** This document describes the initial v0 12-table draft (`database/migrations/001_initial_schema.sql`). For the canonical **35-table**, **two-wheeler-only** (`MOTORCYCLE`, `SCOOTER`, `ELECTRIC_TWO_WHEELER`, max payload `<= 50.00 kg`) Supabase schema, see [canonical-schema-reconciliation.md](canonical-schema-reconciliation.md), [er-diagram.md](er-diagram.md), and `database/supabase/migrations/`.

## Design Review Summary

Draft SQL migration: [001_initial_schema.sql](../../database/migrations/001_initial_schema.sql)  
Draft RLS policies: [001_rls_policies.sql](../../database/policies/001_rls_policies.sql)

### Tables (12 Core Entities)

1. **`profiles`** — Anchor table keyed 1:1 to `auth.users(id)`. Stores `role` (`CUSTOMER`, `DRIVER`, `SUPER_ADMIN`), contact info, and `account_status`.
2. **`customers`** — Business/personal customer details (company name, optional 15-char GSTIN, default city `Bengaluru`).
3. **`drivers`** — License details, KYC workflow status/audit fields, availability state, rating average, and trip counter.
4. **`vehicles`** — Driver-owned vehicles with category enum, unique registration number, dimensions, payload capacity, and Storage paths for RC/insurance documents.
5. **`fare_rules`** — Versioned city + vehicle pricing slabs with `effective_from`/`effective_to`, base fare, per-km rate, waiting charge, commission %, and surge cap.
6. **`bookings`** — Core shipment lifecycle record with unique `booking_number`, `idempotency_key`, fare snapshot, and lifecycle timestamps.
7. **`booking_locations`** — Ordered stops (`PICKUP`, `WAYPOINT`, `DROP`) with coordinates, contact info, and optional `google_place_id`.
8. **`driver_locations`** — Telemetry points for active drivers/bookings with lat/lng checks and composite time-series indexes.
9. **`payments`** — Razorpay order/payment IDs, amount in INR (`NUMERIC(12,2)`), `signature_verified` flag, and status enum.
10. **`driver_earnings`** — Append-oriented payout ledger (trip payout, commission, bonus, adjustment, withdrawal).
11. **`reviews`** — One customer-to-driver rating (`1..5`) per booking.
12. **`notifications`** — User notifications with channel enum, JSONB metadata, and read state.

### Key Architectural Decisions

- **Monetary Precision**: `NUMERIC(12, 2)` everywhere (never `FLOAT`/`DOUBLE`).
- **Timestamps**: `TIMESTAMPTZ` in UTC maintained via `set_updated_at()` trigger.
- **Role Security**: `profiles.role` cannot be escalated by self-update in RLS; JWT checks read `app_metadata.role`.
- **Safe Migrations**: Spring Boot uses `ddl-auto=validate` so it never mutates Supabase tables automatically.
- **Future PostGIS Enhancement**: Once Bengaluru geospatial radius matching is implemented, `driver_locations` can be extended with a `GEOGRAPHY(Point, 4326)` column and GIST index.
