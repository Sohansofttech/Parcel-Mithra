-- ============================================================================
-- PARCEL MITHRA — CANONICAL 35-TABLE MIGRATION (MANUAL SQL EDITOR)
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: REVIEWED & HARDENED (S1-S3, W1-W3, TWO-WHEELER ONLY) — NOT EXECUTED ON PROD
--
-- GENERATED EXACTLY FROM:
--   - database/supabase/migrations/20261224150001_schemas_extensions_and_types.sql
--   - database/supabase/migrations/20261224150002_identity_and_roles.sql
--   - database/supabase/migrations/20261224150003_customers_and_addresses.sql
--   - database/supabase/migrations/20261224150004_drivers_and_kyc.sql
--   - database/supabase/migrations/20261224150005_fleet_and_zones.sql
--   - database/supabase/migrations/20261224150006_bookings_and_pricing.sql
--   - database/supabase/migrations/20261224150007_dispatch_and_tracking.sql
--   - database/supabase/migrations/20261224150008_payments_earnings_and_reviews.sql
--   - database/supabase/migrations/20261224150009_support_notifications_platform.sql
--   - database/supabase/migrations/20261224150010_indexes_and_constraints.sql
--   - database/supabase/migrations/20261224150011_functions_triggers_and_auth_hook.sql
--   - database/supabase/migrations/20261224150012_rls_policies_and_grants.sql
--   - database/supabase/migrations/20261226150013_booking_quote_binding_and_fare_snapshot.sql
--
-- SAFETY:
--   - Single atomic transaction (BEGIN; ... COMMIT;).
--   - Two-wheeler-only fleet enforced (MOTORCYCLE, SCOOTER, ELECTRIC_TWO_WHEELER; <= 50.00 kg).
--   - Compatible with PostgresAdminQueryService.java (18/18 queried tables match).
--   - Includes Custom Access Token Hook (enable in Supabase Dashboard -> Auth -> Hooks).
--   - Does NOT create Storage buckets or insert fake/seed records.
-- ============================================================================

BEGIN;

-- >>> BEGIN 20261224150001_schemas_extensions_and_types.sql
-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 01/12
-- File: 20261224150001_schemas_extensions_and_types.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: CANONICAL 35-TABLE DESIGN — NOT YET EXECUTED ON PRODUCTION
--
-- Scope:
--   - Create non-exposed `private` schema for internal security helpers.
--   - Enable `pgcrypto` extension for UUID generation support.
--   - Define 12 canonical PostgreSQL ENUM types in `public`.
--     (notifications.channel stays VARCHAR(20)+CHECK for Java JDBC compatibility.)
-- ============================================================================

CREATE SCHEMA IF NOT EXISTS private;
REVOKE ALL ON SCHEMA private FROM PUBLIC, anon, authenticated;

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'app_role' AND n.nspname = 'public') THEN
        CREATE TYPE public.app_role AS ENUM ('CUSTOMER', 'DRIVER', 'SUPER_ADMIN');
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'account_status' AND n.nspname = 'public') THEN
        CREATE TYPE public.account_status AS ENUM ('ACTIVE', 'PENDING_VERIFICATION', 'SUSPENDED', 'DEACTIVATED');
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'kyc_status' AND n.nspname = 'public') THEN
        CREATE TYPE public.kyc_status AS ENUM ('NOT_SUBMITTED', 'PENDING', 'APPROVED', 'REJECTED');
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'driver_availability' AND n.nspname = 'public') THEN
        CREATE TYPE public.driver_availability AS ENUM ('OFFLINE', 'ONLINE', 'ON_TRIP');
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'driver_document_type' AND n.nspname = 'public') THEN
        CREATE TYPE public.driver_document_type AS ENUM (
            'DRIVING_LICENSE_FRONT',
            'DRIVING_LICENSE_BACK',
            'AADHAAR_MASKED',
            'PAN_CARD',
            'SELFIE_LIVE',
            'POLICE_VERIFICATION',
            'BANK_PROOF'
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'booking_status' AND n.nspname = 'public') THEN
        CREATE TYPE public.booking_status AS ENUM (
            'DRAFT',
            'REQUESTED',
            'SEARCHING_DRIVER',
            'DRIVER_ASSIGNED',
            'DRIVER_ARRIVED_PICKUP',
            'LOADING',
            'IN_TRANSIT',
            'ARRIVED_DROP',
            'COMPLETED',
            'CANCELLED_BY_CUSTOMER',
            'CANCELLED_BY_DRIVER',
            'CANCELLED_BY_ADMIN',
            'EXPIRED'
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'booking_stop_type' AND n.nspname = 'public') THEN
        CREATE TYPE public.booking_stop_type AS ENUM ('PICKUP', 'WAYPOINT', 'DROP');
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'payment_status' AND n.nspname = 'public') THEN
        CREATE TYPE public.payment_status AS ENUM (
            'PENDING',
            'AUTHORIZED',
            'CAPTURED',
            'FAILED',
            'REFUNDED',
            'PARTIALLY_REFUNDED'
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'payment_method' AND n.nspname = 'public') THEN
        CREATE TYPE public.payment_method AS ENUM (
            'RAZORPAY_UPI',
            'RAZORPAY_CARD',
            'RAZORPAY_NETBANKING',
            'CASH_ON_DELIVERY',
            'WALLET'
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'earning_entry_type' AND n.nspname = 'public') THEN
        CREATE TYPE public.earning_entry_type AS ENUM (
            'TRIP_PAYOUT',
            'PLATFORM_COMMISSION',
            'BONUS',
            'ADJUSTMENT',
            'PENALTY',
            'WITHDRAWAL'
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'ticket_status' AND n.nspname = 'public') THEN
        CREATE TYPE public.ticket_status AS ENUM ('OPEN', 'IN_PROGRESS', 'WAITING_USER', 'RESOLVED', 'CLOSED');
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'ticket_priority' AND n.nspname = 'public') THEN
        CREATE TYPE public.ticket_priority AS ENUM ('LOW', 'MEDIUM', 'HIGH', 'URGENT');
    END IF;
END $$;
-- <<< END 20261224150001_schemas_extensions_and_types.sql

-- >>> BEGIN 20261224150002_identity_and_roles.sql
-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 02/12
-- File: 20261224150002_identity_and_roles.sql
-- Scope: profiles, user_roles, admin_audit_logs (3 tables)
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.profiles (
    id              UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    full_name       VARCHAR(150) NOT NULL CHECK (char_length(btrim(full_name)) >= 1),
    email           VARCHAR(255) UNIQUE,
    phone           VARCHAR(20) UNIQUE,
    avatar_path     TEXT,
    account_status  public.account_status NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.profiles IS 'Core user profile anchored 1:1 to auth.users. account_status and email are server-managed.';
COMMENT ON COLUMN public.profiles.avatar_path IS 'Private storage object path inside profile-avatars bucket.';

CREATE TABLE IF NOT EXISTS public.user_roles (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    role            public.app_role NOT NULL,
    assigned_by     UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_roles_user_role UNIQUE (user_id, role)
);

COMMENT ON TABLE public.user_roles IS 'Authoritative RBAC role mapping. Read by Custom Access Token Hook and private.has_role(). Never client-writable.';

CREATE TABLE IF NOT EXISTS public.admin_audit_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_user_id   UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    action          VARCHAR(80) NOT NULL,
    resource_type   VARCHAR(60) NOT NULL,
    resource_id     UUID,
    reason          TEXT,
    metadata        JSONB,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.admin_audit_logs IS 'Append-only audit trail for privileged SUPER_ADMIN operations.';
-- <<< END 20261224150002_identity_and_roles.sql

-- >>> BEGIN 20261224150003_customers_and_addresses.sql
-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 03/12
-- File: 20261224150003_customers_and_addresses.sql
-- Scope: customer_profiles, customer_addresses (2 tables)
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.customer_profiles (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             UUID NOT NULL UNIQUE REFERENCES public.profiles(id) ON DELETE CASCADE,
    customer_type       VARCHAR(20) NOT NULL DEFAULT 'INDIVIDUAL'
                        CHECK (customer_type IN ('INDIVIDUAL', 'BUSINESS')),
    company_name        VARCHAR(200),
    gst_number          VARCHAR(15)
                        CHECK (gst_number IS NULL OR char_length(gst_number) = 15),
    billing_address     TEXT,
    default_city        VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.customer_addresses (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id         UUID NOT NULL REFERENCES public.customer_profiles(id) ON DELETE CASCADE,
    label               VARCHAR(60) NOT NULL,
    address_line        TEXT NOT NULL,
    landmark            VARCHAR(200),
    city                VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    state               VARCHAR(80) NOT NULL DEFAULT 'Karnataka',
    postal_code         VARCHAR(10),
    contact_name        VARCHAR(150),
    contact_phone       VARCHAR(20),
    latitude            DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude           DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    google_place_id     VARCHAR(255),
    is_default          BOOLEAN NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
-- <<< END 20261224150003_customers_and_addresses.sql

-- >>> BEGIN 20261224150004_drivers_and_kyc.sql
-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 04/12
-- File: 20261224150004_drivers_and_kyc.sql
-- Scope: driver_profiles, driver_documents, driver_verifications (3 tables)
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.driver_profiles (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                 UUID NOT NULL UNIQUE REFERENCES public.profiles(id) ON DELETE CASCADE,
    license_number          VARCHAR(40) UNIQUE,
    license_expiry_date     DATE,
    kyc_status              public.kyc_status NOT NULL DEFAULT 'NOT_SUBMITTED',
    availability_status     public.driver_availability NOT NULL DEFAULT 'OFFLINE',
    operating_city          VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    rating_avg              NUMERIC(3, 2) NOT NULL DEFAULT 0.00 CHECK (rating_avg BETWEEN 0 AND 5),
    completed_trips_count   INTEGER NOT NULL DEFAULT 0 CHECK (completed_trips_count >= 0),
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.driver_documents (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE CASCADE,
    document_type           public.driver_document_type NOT NULL,
    storage_bucket          VARCHAR(80) NOT NULL DEFAULT 'driver-documents',
    storage_path            TEXT NOT NULL UNIQUE,
    mime_type               VARCHAR(100) NOT NULL,
    file_size_bytes         BIGINT NOT NULL CHECK (file_size_bytes > 0 AND file_size_bytes <= 10485760),
    expiry_date             DATE,
    verification_status     public.kyc_status NOT NULL DEFAULT 'PENDING',
    rejection_reason        TEXT,
    reviewed_by             UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    reviewed_at             TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_driver_doc_rejection_reason CHECK (
        verification_status <> 'REJECTED' OR (rejection_reason IS NOT NULL AND char_length(btrim(rejection_reason)) >= 5)
    ),
    CONSTRAINT chk_driver_doc_review_consistency CHECK (
        verification_status <> 'APPROVED' OR reviewed_at IS NOT NULL
    )
);

CREATE TABLE IF NOT EXISTS public.driver_verifications (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE CASCADE,
    document_id             UUID REFERENCES public.driver_documents(id) ON DELETE SET NULL,
    previous_status         public.kyc_status NOT NULL,
    new_status              public.kyc_status NOT NULL,
    reason                  TEXT,
    reviewed_by             UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    reviewed_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_driver_verif_reject_reason CHECK (
        new_status <> 'REJECTED' OR (reason IS NOT NULL AND char_length(btrim(reason)) >= 5)
    )
);
-- <<< END 20261224150004_drivers_and_kyc.sql

-- >>> BEGIN 20261224150005_fleet_and_zones.sql
-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 05/12
-- File: 20261224150005_fleet_and_zones.sql
-- Scope: vehicle_categories, vehicles, vehicle_documents, service_zones,
--        service_zone_coverage (5 tables)
-- ============================================================================

-- PARCEL MITHRA supports TWO-WHEELER delivery vehicles ONLY:
--   MOTORCYCLE, SCOOTER, ELECTRIC_TWO_WHEELER (max payload <= 50 kg).
CREATE TABLE IF NOT EXISTS public.vehicle_categories (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(40) NOT NULL UNIQUE
                            CHECK (code IN ('MOTORCYCLE', 'SCOOTER', 'ELECTRIC_TWO_WHEELER')),
    display_name            VARCHAR(100) NOT NULL,
    description             TEXT,
    max_payload_kg          NUMERIC(10, 2) NOT NULL
                            CHECK (max_payload_kg > 0 AND max_payload_kg <= 50.00),
    cargo_length_ft         NUMERIC(6, 2) CHECK (cargo_length_ft IS NULL OR cargo_length_ft > 0),
    cargo_width_ft          NUMERIC(6, 2) CHECK (cargo_width_ft IS NULL OR cargo_width_ft > 0),
    cargo_height_ft         NUMERIC(6, 2) CHECK (cargo_height_ft IS NULL OR cargo_height_ft > 0),
    sort_order              SMALLINT NOT NULL DEFAULT 0,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.vehicle_categories IS 'Approved two-wheeler delivery categories only: MOTORCYCLE, SCOOTER, ELECTRIC_TWO_WHEELER.';

CREATE TABLE IF NOT EXISTS public.vehicles (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE RESTRICT,
    category_id             UUID NOT NULL REFERENCES public.vehicle_categories(id) ON DELETE RESTRICT,
    registration_number     VARCHAR(25) NOT NULL UNIQUE,
    make                    VARCHAR(80),
    model                   VARCHAR(80),
    manufacture_year        SMALLINT CHECK (manufacture_year IS NULL OR manufacture_year BETWEEN 1995 AND 2035),
    payload_capacity_kg     NUMERIC(10, 2) NOT NULL
                            CHECK (payload_capacity_kg > 0 AND payload_capacity_kg <= 50.00),
    compliance_status       public.kyc_status NOT NULL DEFAULT 'PENDING',
    is_available            BOOLEAN NOT NULL DEFAULT FALSE,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.vehicles IS 'Registered two-wheeler delivery vehicles only (max payload 50 kg).';

CREATE TABLE IF NOT EXISTS public.vehicle_documents (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id              UUID NOT NULL REFERENCES public.vehicles(id) ON DELETE CASCADE,
    document_type           VARCHAR(40) NOT NULL CHECK (document_type IN ('RC', 'INSURANCE', 'PERMIT', 'FITNESS', 'PUC')),
    storage_bucket          VARCHAR(80) NOT NULL DEFAULT 'vehicle-documents',
    storage_path            TEXT NOT NULL UNIQUE,
    mime_type               VARCHAR(100) NOT NULL,
    file_size_bytes         BIGINT NOT NULL CHECK (file_size_bytes > 0 AND file_size_bytes <= 10485760),
    expiry_date             DATE,
    verification_status     public.kyc_status NOT NULL DEFAULT 'PENDING',
    rejection_reason        TEXT,
    reviewed_by             UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    reviewed_at             TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_vehicle_doc_rejection_reason CHECK (
        verification_status <> 'REJECTED' OR (rejection_reason IS NOT NULL AND char_length(btrim(rejection_reason)) >= 5)
    ),
    CONSTRAINT chk_vehicle_doc_review_consistency CHECK (
        verification_status <> 'APPROVED' OR reviewed_at IS NOT NULL
    )
);

CREATE TABLE IF NOT EXISTS public.service_zones (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                VARCHAR(40) NOT NULL UNIQUE,
    name                VARCHAR(120) NOT NULL,
    city                VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    state               VARCHAR(80) NOT NULL DEFAULT 'Karnataka',
    center_latitude     DOUBLE PRECISION NOT NULL CHECK (center_latitude BETWEEN -90 AND 90),
    center_longitude    DOUBLE PRECISION NOT NULL CHECK (center_longitude BETWEEN -180 AND 180),
    radius_km           NUMERIC(6, 2) CHECK (radius_km IS NULL OR radius_km > 0),
    boundary_geojson    JSONB,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.service_zone_coverage (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    service_zone_id         UUID NOT NULL REFERENCES public.service_zones(id) ON DELETE CASCADE,
    vehicle_category_id     UUID NOT NULL REFERENCES public.vehicle_categories(id) ON DELETE CASCADE,
    is_enabled              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_zone_category UNIQUE (service_zone_id, vehicle_category_id)
);
-- <<< END 20261224150005_fleet_and_zones.sql

-- >>> BEGIN 20261224150006_bookings_and_pricing.sql
-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 06/12
-- File: 20261224150006_bookings_and_pricing.sql
-- Scope: bookings, booking_stops, booking_status_history,
--        pricing_rules, price_quotes, fare_breakdowns (6 tables)
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.bookings (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_number          VARCHAR(32) NOT NULL UNIQUE,
    customer_id             UUID NOT NULL REFERENCES public.customer_profiles(id) ON DELETE RESTRICT,
    driver_id               UUID REFERENCES public.driver_profiles(id) ON DELETE SET NULL,
    vehicle_id              UUID REFERENCES public.vehicles(id) ON DELETE SET NULL,
    vehicle_category_id     UUID NOT NULL REFERENCES public.vehicle_categories(id) ON DELETE RESTRICT,
    service_zone_id         UUID REFERENCES public.service_zones(id) ON DELETE SET NULL,
    status                  public.booking_status NOT NULL DEFAULT 'DRAFT',
    goods_description       VARCHAR(300),
    estimated_weight_kg     NUMERIC(10, 2) CHECK (estimated_weight_kg IS NULL OR (estimated_weight_kg > 0 AND estimated_weight_kg <= 50.00)),
    estimated_distance_km   NUMERIC(10, 2) CHECK (estimated_distance_km IS NULL OR estimated_distance_km >= 0),
    estimated_duration_min  INTEGER CHECK (estimated_duration_min IS NULL OR estimated_duration_min >= 0),
    quoted_amount_inr       NUMERIC(12, 2) CHECK (quoted_amount_inr IS NULL OR quoted_amount_inr >= 0),
    final_amount_inr        NUMERIC(12, 2) CHECK (final_amount_inr IS NULL OR final_amount_inr >= 0),
    currency                CHAR(3) NOT NULL DEFAULT 'INR' CHECK (currency = upper(currency)),
    scheduled_at            TIMESTAMPTZ,
    started_at              TIMESTAMPTZ,
    completed_at            TIMESTAMPTZ,
    cancelled_at            TIMESTAMPTZ,
    cancellation_reason     TEXT,
    idempotency_key         VARCHAR(100) UNIQUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.booking_stops (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id          UUID NOT NULL REFERENCES public.bookings(id) ON DELETE CASCADE,
    stop_type           public.booking_stop_type NOT NULL,
    sequence_order      SMALLINT NOT NULL CHECK (sequence_order >= 0),
    address_line        TEXT NOT NULL,
    landmark            VARCHAR(200),
    contact_name        VARCHAR(150),
    contact_phone       VARCHAR(20),
    latitude            DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude           DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    google_place_id     VARCHAR(255),
    arrived_at          TIMESTAMPTZ,
    completed_at        TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_booking_stops_sequence UNIQUE (booking_id, sequence_order)
);

CREATE TABLE IF NOT EXISTS public.booking_status_history (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id          UUID NOT NULL REFERENCES public.bookings(id) ON DELETE CASCADE,
    from_status         public.booking_status,
    to_status           public.booking_status NOT NULL,
    changed_by          UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    reason              TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.pricing_rules (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    service_zone_id         UUID REFERENCES public.service_zones(id) ON DELETE RESTRICT,
    vehicle_category_id     UUID NOT NULL REFERENCES public.vehicle_categories(id) ON DELETE RESTRICT,
    base_fare_inr           NUMERIC(12, 2) NOT NULL CHECK (base_fare_inr >= 0),
    base_distance_km        NUMERIC(8, 2) NOT NULL CHECK (base_distance_km >= 0),
    per_km_rate_inr         NUMERIC(12, 2) NOT NULL CHECK (per_km_rate_inr >= 0),
    per_min_waiting_inr     NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (per_min_waiting_inr >= 0),
    minimum_fare_inr        NUMERIC(12, 2) NOT NULL CHECK (minimum_fare_inr >= 0),
    surge_multiplier_cap    NUMERIC(4, 2) NOT NULL DEFAULT 1.50 CHECK (surge_multiplier_cap BETWEEN 1.00 AND 5.00),
    platform_commission_pct NUMERIC(5, 2) NOT NULL DEFAULT 15.00 CHECK (platform_commission_pct BETWEEN 0 AND 100),
    tax_pct                 NUMERIC(5, 2) NOT NULL DEFAULT 18.00 CHECK (tax_pct BETWEEN 0 AND 50),
    effective_from          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    effective_to            TIMESTAMPTZ,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_pricing_effective_window CHECK (effective_to IS NULL OR effective_to > effective_from)
);

CREATE TABLE IF NOT EXISTS public.price_quotes (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id             UUID NOT NULL REFERENCES public.customer_profiles(id) ON DELETE CASCADE,
    pricing_rule_id         UUID NOT NULL REFERENCES public.pricing_rules(id) ON DELETE RESTRICT,
    vehicle_category_id     UUID NOT NULL REFERENCES public.vehicle_categories(id) ON DELETE RESTRICT,
    distance_km             NUMERIC(10, 2) NOT NULL CHECK (distance_km >= 0),
    duration_min            INTEGER NOT NULL CHECK (duration_min >= 0),
    estimated_total_inr     NUMERIC(12, 2) NOT NULL CHECK (estimated_total_inr >= 0),
    surge_multiplier        NUMERIC(4, 2) NOT NULL DEFAULT 1.00 CHECK (surge_multiplier >= 1.00),
    expires_at              TIMESTAMPTZ NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.fare_breakdowns (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id              UUID NOT NULL UNIQUE REFERENCES public.bookings(id) ON DELETE CASCADE,
    pricing_rule_id         UUID REFERENCES public.pricing_rules(id) ON DELETE SET NULL,
    base_fare_inr           NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (base_fare_inr >= 0),
    distance_fare_inr       NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (distance_fare_inr >= 0),
    waiting_charge_inr      NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (waiting_charge_inr >= 0),
    surge_charge_inr        NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (surge_charge_inr >= 0),
    discount_inr            NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (discount_inr >= 0),
    tax_inr                 NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (tax_inr >= 0),
    total_inr               NUMERIC(12, 2) NOT NULL CHECK (total_inr >= 0),
    currency                CHAR(3) NOT NULL DEFAULT 'INR' CHECK (currency = upper(currency)),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
-- <<< END 20261224150006_bookings_and_pricing.sql

-- >>> BEGIN 20261224150007_dispatch_and_tracking.sql
-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 07/12
-- File: 20261224150007_dispatch_and_tracking.sql
-- Scope: driver_assignments, dispatch_events, trip_tracking_events,
--        trip_locations (4 tables)
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.driver_assignments (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id          UUID NOT NULL REFERENCES public.bookings(id) ON DELETE CASCADE,
    driver_id           UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE RESTRICT,
    vehicle_id          UUID REFERENCES public.vehicles(id) ON DELETE SET NULL,
    assignment_status   VARCHAR(24) NOT NULL DEFAULT 'OFFERED'
                        CHECK (assignment_status IN ('OFFERED', 'ACCEPTED', 'REJECTED', 'EXPIRED', 'UNASSIGNED', 'COMPLETED')),
    offered_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    responded_at        TIMESTAMPTZ,
    expires_at          TIMESTAMPTZ,
    notes               TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.dispatch_events (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id          UUID NOT NULL REFERENCES public.bookings(id) ON DELETE CASCADE,
    assignment_id       UUID REFERENCES public.driver_assignments(id) ON DELETE SET NULL,
    event_type          VARCHAR(40) NOT NULL,
    payload             JSONB,
    created_by          UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.trip_tracking_events (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id          UUID NOT NULL REFERENCES public.bookings(id) ON DELETE CASCADE,
    driver_id           UUID REFERENCES public.driver_profiles(id) ON DELETE SET NULL,
    event_type          VARCHAR(40) NOT NULL,
    description         VARCHAR(300),
    latitude            DOUBLE PRECISION CHECK (latitude IS NULL OR latitude BETWEEN -90 AND 90),
    longitude           DOUBLE PRECISION CHECK (longitude IS NULL OR longitude BETWEEN -180 AND 180),
    recorded_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Controlled sampling table for active trip GPS telemetry (avoid excessive DB writes)
CREATE TABLE IF NOT EXISTS public.trip_locations (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id          UUID NOT NULL REFERENCES public.bookings(id) ON DELETE CASCADE,
    driver_id           UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE CASCADE,
    latitude            DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude           DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    heading_deg         NUMERIC(5, 2) CHECK (heading_deg IS NULL OR heading_deg BETWEEN 0 AND 360),
    speed_kmph          NUMERIC(6, 2) CHECK (speed_kmph IS NULL OR speed_kmph >= 0),
    accuracy_m          NUMERIC(8, 2) CHECK (accuracy_m IS NULL OR accuracy_m >= 0),
    recorded_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
-- <<< END 20261224150007_dispatch_and_tracking.sql

-- >>> BEGIN 20261224150008_payments_earnings_and_reviews.sql
-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 08/12
-- File: 20261224150008_payments_earnings_and_reviews.sql
-- Scope: payments, payment_refunds, payment_webhook_events,
--        driver_earnings (reconciled from 12-table), reviews (reconciled) (5 tables)
-- Note: Never store raw card numbers, CVVs, or UPI PINs.
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.payments (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id              UUID NOT NULL REFERENCES public.bookings(id) ON DELETE RESTRICT,
    customer_id             UUID NOT NULL REFERENCES public.customer_profiles(id) ON DELETE RESTRICT,
    amount_inr              NUMERIC(12, 2) NOT NULL CHECK (amount_inr > 0),
    currency                CHAR(3) NOT NULL DEFAULT 'INR' CHECK (currency = upper(currency)),
    payment_method          public.payment_method,
    status                  public.payment_status NOT NULL DEFAULT 'PENDING',
    razorpay_order_id       VARCHAR(100) UNIQUE,
    razorpay_payment_id     VARCHAR(100) UNIQUE,
    signature_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    failure_reason          TEXT,
    paid_at                 TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.payment_refunds (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id              UUID NOT NULL REFERENCES public.payments(id) ON DELETE RESTRICT,
    razorpay_refund_id      VARCHAR(100) UNIQUE,
    amount_inr              NUMERIC(12, 2) NOT NULL CHECK (amount_inr > 0),
    status                  VARCHAR(24) NOT NULL DEFAULT 'INITIATED'
                            CHECK (status IN ('INITIATED', 'PROCESSED', 'FAILED')),
    reason                  TEXT NOT NULL,
    initiated_by            UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    processed_at            TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Backend-only deduplicated webhook log (written after Razorpay HMAC verification)
CREATE TABLE IF NOT EXISTS public.payment_webhook_events (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    provider                VARCHAR(40) NOT NULL DEFAULT 'RAZORPAY',
    external_event_id       VARCHAR(120) NOT NULL UNIQUE,
    event_type              VARCHAR(80) NOT NULL,
    signature_valid         BOOLEAN NOT NULL,
    payload                 JSONB NOT NULL,
    processed               BOOLEAN NOT NULL DEFAULT FALSE,
    processed_at            TIMESTAMPTZ,
    error_message           TEXT,
    received_at             TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Reconciled from 12-table baseline: append-oriented driver payout ledger
CREATE TABLE IF NOT EXISTS public.driver_earnings (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE RESTRICT,
    booking_id              UUID REFERENCES public.bookings(id) ON DELETE SET NULL,
    entry_type              public.earning_entry_type NOT NULL,
    amount_inr              NUMERIC(12, 2) NOT NULL CHECK (amount_inr <> 0),
    currency                CHAR(3) NOT NULL DEFAULT 'INR' CHECK (currency = upper(currency)),
    description             VARCHAR(300),
    settled_at              TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Reconciled from 12-table baseline: one customer-to-driver rating per completed booking
CREATE TABLE IF NOT EXISTS public.reviews (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id              UUID NOT NULL UNIQUE REFERENCES public.bookings(id) ON DELETE CASCADE,
    customer_id             UUID NOT NULL REFERENCES public.customer_profiles(id) ON DELETE RESTRICT,
    driver_id               UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE RESTRICT,
    rating                  SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment                 TEXT,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
-- <<< END 20261224150008_payments_earnings_and_reviews.sql

-- >>> BEGIN 20261224150009_support_notifications_platform.sql
-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 09/12
-- File: 20261224150009_support_notifications_platform.sql
-- Scope: support_tickets, support_messages, disputes, notifications,
--        announcements, system_settings, idempotency_keys (7 tables)
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.support_tickets (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_number       VARCHAR(32) NOT NULL UNIQUE,
    requester_id        UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    booking_id          UUID REFERENCES public.bookings(id) ON DELETE SET NULL,
    assigned_to         UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    category            VARCHAR(40) NOT NULL,
    subject             VARCHAR(200) NOT NULL,
    description         TEXT NOT NULL,
    priority            public.ticket_priority NOT NULL DEFAULT 'MEDIUM',
    status              public.ticket_status NOT NULL DEFAULT 'OPEN',
    resolution_notes    TEXT,
    resolved_at         TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.support_messages (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id           UUID NOT NULL REFERENCES public.support_tickets(id) ON DELETE CASCADE,
    sender_id           UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    message_body        TEXT NOT NULL,
    attachment_path     TEXT,
    is_internal         BOOLEAN NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.disputes (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id          UUID NOT NULL REFERENCES public.bookings(id) ON DELETE RESTRICT,
    payment_id          UUID REFERENCES public.payments(id) ON DELETE SET NULL,
    raised_by           UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    assigned_to         UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    reason_code         VARCHAR(50) NOT NULL,
    description         TEXT NOT NULL,
    status              VARCHAR(24) NOT NULL DEFAULT 'OPEN'
                        CHECK (status IN ('OPEN', 'UNDER_REVIEW', 'RESOLVED_REFUND', 'RESOLVED_NO_ACTION', 'REJECTED')),
    resolution_notes    TEXT,
    resolved_at         TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- channel kept as VARCHAR(20)+CHECK for direct compatibility with PostgresAdminQueryService.java
CREATE TABLE IF NOT EXISTS public.notifications (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_id        UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    booking_id          UUID REFERENCES public.bookings(id) ON DELETE SET NULL,
    channel             VARCHAR(20) NOT NULL DEFAULT 'IN_APP'
                        CHECK (channel IN ('IN_APP', 'SMS', 'EMAIL', 'PUSH')),
    category            VARCHAR(40) NOT NULL DEFAULT 'SYSTEM',
    title               VARCHAR(160) NOT NULL,
    body                TEXT NOT NULL,
    metadata            JSONB,
    is_read             BOOLEAN NOT NULL DEFAULT FALSE,
    read_at             TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.announcements (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title               VARCHAR(180) NOT NULL,
    message             TEXT NOT NULL,
    target_role         public.app_role,
    service_zone_id     UUID REFERENCES public.service_zones(id) ON DELETE SET NULL,
    severity            VARCHAR(20) NOT NULL DEFAULT 'INFO'
                        CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL')),
    published_at        TIMESTAMPTZ,
    expires_at          TIMESTAMPTZ,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    created_by          UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.system_settings (
    setting_key         VARCHAR(100) PRIMARY KEY,
    setting_value       JSONB NOT NULL,
    description         TEXT,
    is_public           BOOLEAN NOT NULL DEFAULT FALSE,
    updated_by          UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Backend-only request idempotency table (never exposed to browser clients)
CREATE TABLE IF NOT EXISTS public.idempotency_keys (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    idempotency_key     VARCHAR(120) NOT NULL UNIQUE,
    user_id             UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    request_path        VARCHAR(200) NOT NULL,
    request_hash        VARCHAR(128) NOT NULL,
    response_status     INTEGER,
    response_body       JSONB,
    expires_at          TIMESTAMPTZ NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
-- <<< END 20261224150009_support_notifications_platform.sql

-- >>> BEGIN 20261224150010_indexes_and_constraints.sql
-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 10/12
-- File: 20261224150010_indexes_and_constraints.sql
-- Scope: Operational, partial, and FK-covering indexes across all 35 tables.
-- ============================================================================

-- Identity & roles
CREATE INDEX IF NOT EXISTS idx_profiles_account_status ON public.profiles(account_status);
CREATE INDEX IF NOT EXISTS idx_user_roles_user_id ON public.user_roles(user_id);
CREATE INDEX IF NOT EXISTS idx_user_roles_role ON public.user_roles(role);
CREATE INDEX IF NOT EXISTS idx_user_roles_assigned_by ON public.user_roles(assigned_by) WHERE assigned_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_admin_audit_admin_created ON public.admin_audit_logs(admin_user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_admin_audit_resource ON public.admin_audit_logs(resource_type, resource_id);

-- Customers
CREATE INDEX IF NOT EXISTS idx_customer_addresses_customer ON public.customer_addresses(customer_id);

-- Drivers & KYC
CREATE INDEX IF NOT EXISTS idx_driver_profiles_kyc_status ON public.driver_profiles(kyc_status);
CREATE INDEX IF NOT EXISTS idx_driver_profiles_city_avail
    ON public.driver_profiles(operating_city, availability_status)
    WHERE kyc_status = 'APPROVED' AND is_active = TRUE;
CREATE INDEX IF NOT EXISTS idx_driver_documents_driver ON public.driver_documents(driver_id);
CREATE INDEX IF NOT EXISTS idx_driver_documents_status ON public.driver_documents(verification_status);
CREATE INDEX IF NOT EXISTS idx_driver_documents_reviewed_by ON public.driver_documents(reviewed_by) WHERE reviewed_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_driver_verifications_driver ON public.driver_verifications(driver_id, reviewed_at DESC);
CREATE INDEX IF NOT EXISTS idx_driver_verifications_document ON public.driver_verifications(document_id) WHERE document_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_driver_verifications_reviewed_by ON public.driver_verifications(reviewed_by);

-- Fleet & zones
CREATE INDEX IF NOT EXISTS idx_vehicles_driver ON public.vehicles(driver_id);
CREATE INDEX IF NOT EXISTS idx_vehicles_category_active ON public.vehicles(category_id, is_active);
CREATE INDEX IF NOT EXISTS idx_vehicle_documents_vehicle ON public.vehicle_documents(vehicle_id);
CREATE INDEX IF NOT EXISTS idx_vehicle_documents_reviewed_by ON public.vehicle_documents(reviewed_by) WHERE reviewed_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_service_zones_city_active ON public.service_zones(city, is_active);
CREATE INDEX IF NOT EXISTS idx_zone_coverage_zone ON public.service_zone_coverage(service_zone_id);
CREATE INDEX IF NOT EXISTS idx_zone_coverage_category ON public.service_zone_coverage(vehicle_category_id);

-- Bookings & pricing
CREATE INDEX IF NOT EXISTS idx_bookings_customer_created ON public.bookings(customer_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_bookings_driver_status ON public.bookings(driver_id, status);
CREATE INDEX IF NOT EXISTS idx_bookings_status_created ON public.bookings(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_bookings_vehicle ON public.bookings(vehicle_id) WHERE vehicle_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_bookings_category ON public.bookings(vehicle_category_id);
CREATE INDEX IF NOT EXISTS idx_bookings_zone ON public.bookings(service_zone_id) WHERE service_zone_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_booking_stops_booking ON public.booking_stops(booking_id);
CREATE INDEX IF NOT EXISTS idx_booking_history_booking ON public.booking_status_history(booking_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_booking_history_changed_by ON public.booking_status_history(changed_by) WHERE changed_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_pricing_rules_lookup ON public.pricing_rules(service_zone_id, vehicle_category_id, is_active);
CREATE INDEX IF NOT EXISTS idx_pricing_rules_category ON public.pricing_rules(vehicle_category_id);
CREATE INDEX IF NOT EXISTS idx_price_quotes_customer ON public.price_quotes(customer_id, expires_at DESC);
CREATE INDEX IF NOT EXISTS idx_price_quotes_rule ON public.price_quotes(pricing_rule_id);
CREATE INDEX IF NOT EXISTS idx_price_quotes_category ON public.price_quotes(vehicle_category_id);
CREATE INDEX IF NOT EXISTS idx_fare_breakdowns_rule ON public.fare_breakdowns(pricing_rule_id) WHERE pricing_rule_id IS NOT NULL;

-- Dispatch & tracking
CREATE INDEX IF NOT EXISTS idx_driver_assignments_booking ON public.driver_assignments(booking_id, assignment_status);
CREATE INDEX IF NOT EXISTS idx_driver_assignments_driver ON public.driver_assignments(driver_id, assignment_status);
CREATE INDEX IF NOT EXISTS idx_driver_assignments_vehicle ON public.driver_assignments(vehicle_id) WHERE vehicle_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_dispatch_events_booking ON public.dispatch_events(booking_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_dispatch_events_assignment ON public.dispatch_events(assignment_id) WHERE assignment_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_dispatch_events_created_by ON public.dispatch_events(created_by) WHERE created_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_trip_events_booking ON public.trip_tracking_events(booking_id, recorded_at DESC);
CREATE INDEX IF NOT EXISTS idx_trip_events_driver ON public.trip_tracking_events(driver_id) WHERE driver_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_trip_locations_booking ON public.trip_locations(booking_id, recorded_at DESC);
CREATE INDEX IF NOT EXISTS idx_trip_locations_driver ON public.trip_locations(driver_id, recorded_at DESC);

-- Payments, earnings & reviews
CREATE INDEX IF NOT EXISTS idx_payments_booking ON public.payments(booking_id);
CREATE INDEX IF NOT EXISTS idx_payments_customer_status ON public.payments(customer_id, status);
CREATE INDEX IF NOT EXISTS idx_payment_refunds_payment ON public.payment_refunds(payment_id);
CREATE INDEX IF NOT EXISTS idx_payment_refunds_initiated_by ON public.payment_refunds(initiated_by) WHERE initiated_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_webhook_events_processed ON public.payment_webhook_events(processed, received_at);
CREATE INDEX IF NOT EXISTS idx_driver_earnings_driver_created ON public.driver_earnings(driver_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_driver_earnings_booking ON public.driver_earnings(booking_id) WHERE booking_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_reviews_customer ON public.reviews(customer_id);
CREATE INDEX IF NOT EXISTS idx_reviews_driver ON public.reviews(driver_id, created_at DESC);

-- Support, notifications & platform
CREATE INDEX IF NOT EXISTS idx_support_tickets_status ON public.support_tickets(status, priority, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_support_tickets_requester ON public.support_tickets(requester_id);
CREATE INDEX IF NOT EXISTS idx_support_tickets_booking ON public.support_tickets(booking_id) WHERE booking_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_support_tickets_assigned_to ON public.support_tickets(assigned_to) WHERE assigned_to IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_support_messages_ticket ON public.support_messages(ticket_id, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_support_messages_sender ON public.support_messages(sender_id);
CREATE INDEX IF NOT EXISTS idx_disputes_status ON public.disputes(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_disputes_booking ON public.disputes(booking_id);
CREATE INDEX IF NOT EXISTS idx_disputes_payment ON public.disputes(payment_id) WHERE payment_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_disputes_raised_by ON public.disputes(raised_by);
CREATE INDEX IF NOT EXISTS idx_disputes_assigned_to ON public.disputes(assigned_to) WHERE assigned_to IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_notifications_recipient_unread ON public.notifications(recipient_id, is_read, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_booking ON public.notifications(booking_id) WHERE booking_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_announcements_active ON public.announcements(is_active, target_role);
CREATE INDEX IF NOT EXISTS idx_announcements_zone ON public.announcements(service_zone_id) WHERE service_zone_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_announcements_created_by ON public.announcements(created_by);
CREATE INDEX IF NOT EXISTS idx_system_settings_updated_by ON public.system_settings(updated_by) WHERE updated_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_idempotency_expires ON public.idempotency_keys(expires_at);
CREATE INDEX IF NOT EXISTS idx_idempotency_user ON public.idempotency_keys(user_id) WHERE user_id IS NOT NULL;
-- <<< END 20261224150010_indexes_and_constraints.sql

-- >>> BEGIN 20261224150011_functions_triggers_and_auth_hook.sql
-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 11/12
-- File: 20261224150011_functions_triggers_and_auth_hook.sql
-- Scope:
--   - All internal helpers live in non-exposed `private` schema with
--     explicit `SET search_path = ''`.
--   - `private.has_role(public.app_role)` rejects anonymous Supabase sessions
--     and checks authoritative `public.user_roles` (never `user_metadata`).
--   - `private.protect_profile_privileged_fields()` &
--     `private.protect_driver_privileged_fields()` defend against direct
--     privilege escalation or KYC tampering.
--   - `private.handle_new_auth_user()` provisions `profiles`, `user_roles`
--     (`CUSTOMER`), and `customer_profiles` after Auth signup.
--   - `public.custom_access_token_hook(event JSONB)` injects trusted
--     `app_metadata.role` and `user_role` claims into issued JWTs from
--     `public.user_roles`. Restricted exclusively to `supabase_auth_admin`.
--     Enable in Supabase Dashboard -> Authentication -> Hooks.
-- ============================================================================

-- 1. Shared updated_at trigger function
CREATE OR REPLACE FUNCTION private.set_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.set_updated_at() FROM PUBLIC, anon, authenticated;

-- Attach updated_at triggers to every table with an updated_at column
DO $$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'profiles', 'customer_profiles', 'customer_addresses',
        'driver_profiles', 'driver_documents', 'vehicle_categories',
        'vehicles', 'vehicle_documents', 'service_zones',
        'service_zone_coverage', 'bookings', 'booking_stops',
        'pricing_rules', 'fare_breakdowns', 'driver_assignments',
        'payments', 'payment_refunds', 'driver_earnings',
        'reviews', 'support_tickets', 'disputes',
        'notifications', 'announcements', 'system_settings'
    ]
    LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS trg_%I_updated_at ON public.%I', tbl, tbl);
        EXECUTE format(
            'CREATE TRIGGER trg_%I_updated_at BEFORE UPDATE ON public.%I FOR EACH ROW EXECUTE FUNCTION private.set_updated_at()',
            tbl, tbl
        );
    END LOOP;
END $$;

-- 2. Authoritative role lookup against public.user_roles (rejects anonymous sessions)
-- SECURITY DEFINER is justified strictly to read RLS-protected public.user_roles
-- without recursion; locked in non-exposed `private` schema with empty search_path.
CREATE OR REPLACE FUNCTION private.has_role(p_role public.app_role)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT CASE
        WHEN auth.uid() IS NULL THEN FALSE
        WHEN COALESCE((auth.jwt() ->> 'is_anonymous')::BOOLEAN, FALSE) THEN FALSE
        ELSE EXISTS (
            SELECT 1
            FROM public.user_roles AS ur
            WHERE ur.user_id = auth.uid()
              AND ur.role = p_role
        )
    END;
$$;

REVOKE ALL ON FUNCTION private.has_role(public.app_role) FROM PUBLIC, anon;
GRANT USAGE ON SCHEMA private TO authenticated;
GRANT EXECUTE ON FUNCTION private.has_role(public.app_role) TO authenticated;

CREATE OR REPLACE FUNCTION private.is_super_admin()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = ''
AS $$
    SELECT private.has_role('SUPER_ADMIN'::public.app_role);
$$;

REVOKE ALL ON FUNCTION private.is_super_admin() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION private.is_super_admin() TO authenticated;

-- 3. Defense-in-depth trigger: protect privileged fields on public.profiles
CREATE OR REPLACE FUNCTION private.protect_profile_privileged_fields()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
    IF current_user IN ('anon', 'authenticated') THEN
        IF NEW.id IS DISTINCT FROM OLD.id THEN
            RAISE EXCEPTION 'Cannot modify profile id' USING ERRCODE = '42501';
        END IF;
        IF NEW.account_status IS DISTINCT FROM OLD.account_status THEN
            RAISE EXCEPTION 'Cannot modify account_status' USING ERRCODE = '42501';
        END IF;
        IF NEW.email IS DISTINCT FROM OLD.email THEN
            RAISE EXCEPTION 'Email must be updated via Supabase Auth' USING ERRCODE = '42501';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.protect_profile_privileged_fields() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_profiles_protect_privileged ON public.profiles;
CREATE TRIGGER trg_profiles_protect_privileged
    BEFORE UPDATE ON public.profiles
    FOR EACH ROW EXECUTE FUNCTION private.protect_profile_privileged_fields();

-- 4. Defense-in-depth trigger: protect privileged fields on public.driver_profiles
CREATE OR REPLACE FUNCTION private.protect_driver_privileged_fields()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
    IF current_user IN ('anon', 'authenticated') THEN
        IF NEW.id IS DISTINCT FROM OLD.id OR NEW.user_id IS DISTINCT FROM OLD.user_id THEN
            RAISE EXCEPTION 'Cannot modify driver identity fields' USING ERRCODE = '42501';
        END IF;
        IF NEW.kyc_status IS DISTINCT FROM OLD.kyc_status THEN
            RAISE EXCEPTION 'Cannot modify kyc_status' USING ERRCODE = '42501';
        END IF;
        IF NEW.rating_avg IS DISTINCT FROM OLD.rating_avg
           OR NEW.completed_trips_count IS DISTINCT FROM OLD.completed_trips_count
           OR NEW.is_active IS DISTINCT FROM OLD.is_active THEN
            RAISE EXCEPTION 'Cannot modify server-managed driver fields' USING ERRCODE = '42501';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.protect_driver_privileged_fields() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_driver_profiles_protect_privileged ON public.driver_profiles;
CREATE TRIGGER trg_driver_profiles_protect_privileged
    BEFORE UPDATE ON public.driver_profiles
    FOR EACH ROW EXECUTE FUNCTION private.protect_driver_privileged_fields();

-- 5. Keep notifications.read_at consistent with is_read
CREATE OR REPLACE FUNCTION private.sync_notification_read_at()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
    IF NEW.is_read = TRUE AND OLD.is_read = FALSE THEN
        NEW.read_at := COALESCE(NEW.read_at, NOW());
    ELSIF NEW.is_read = FALSE THEN
        NEW.read_at := NULL;
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.sync_notification_read_at() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_notifications_sync_read_at ON public.notifications;
CREATE TRIGGER trg_notifications_sync_read_at
    BEFORE UPDATE ON public.notifications
    FOR EACH ROW EXECUTE FUNCTION private.sync_notification_read_at();

-- 6. Safe automatic provisioning on Supabase Auth registration
-- ALWAYS assigns CUSTOMER role; ignores any role supplied in raw_user_meta_data.
CREATE OR REPLACE FUNCTION private.handle_new_auth_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_full_name TEXT;
    v_phone     TEXT;
BEGIN
    IF NEW.id IS NULL THEN
        RAISE EXCEPTION 'auth.users id cannot be null';
    END IF;

    v_full_name := LEFT(
        COALESCE(
            NULLIF(BTRIM(NEW.raw_user_meta_data ->> 'full_name'), ''),
            NULLIF(SPLIT_PART(COALESCE(NEW.email, ''), '@', 1), ''),
            'Parcel Mithra User'
        ),
        150
    );
    v_phone := LEFT(NULLIF(BTRIM(COALESCE(NEW.phone, '')), ''), 20);

    INSERT INTO public.profiles (id, full_name, email, phone, account_status)
    VALUES (NEW.id, v_full_name, NEW.email, v_phone, 'ACTIVE'::public.account_status)
    ON CONFLICT (id) DO NOTHING;

    INSERT INTO public.user_roles (user_id, role)
    VALUES (NEW.id, 'CUSTOMER'::public.app_role)
    ON CONFLICT (user_id, role) DO NOTHING;

    INSERT INTO public.customer_profiles (user_id, default_city)
    VALUES (NEW.id, 'Bengaluru')
    ON CONFLICT (user_id) DO NOTHING;

    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.handle_new_auth_user() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION private.handle_new_auth_user();

-- 7. Supabase Custom Access Token Hook (single source of truth from public.user_roles)
-- Injects the highest-privilege assigned role into BOTH `claims.app_metadata.role`
-- and `claims.user_role` so React (app_metadata.role) and Spring Boot JWT validation
-- always agree. If the user has NO role in `public.user_roles`, stale role claims
-- are explicitly removed while all unrelated claims are preserved.
-- Strictly callable by `supabase_auth_admin` only.
-- SECURITY DEFINER runs as function owner (bypassing RLS on public.user_roles), so
-- no direct SELECT grant on public.user_roles is needed for supabase_auth_admin.
CREATE OR REPLACE FUNCTION public.custom_access_token_hook(event JSONB)
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_user_id  UUID;
    v_role     TEXT;
    v_claims   JSONB;
    v_app_meta JSONB;
BEGIN
    v_user_id := NULLIF(event ->> 'user_id', '')::UUID;
    v_claims := COALESCE(event -> 'claims', '{}'::JSONB);

    SELECT ur.role::TEXT
    INTO v_role
    FROM public.user_roles AS ur
    WHERE ur.user_id = v_user_id
    ORDER BY CASE ur.role
        WHEN 'SUPER_ADMIN'::public.app_role THEN 1
        WHEN 'DRIVER'::public.app_role THEN 2
        WHEN 'CUSTOMER'::public.app_role THEN 3
        ELSE 99
    END
    LIMIT 1;

    IF v_role IS NOT NULL THEN
        v_app_meta := COALESCE(v_claims -> 'app_metadata', '{}'::JSONB);
        v_app_meta := jsonb_set(v_app_meta, '{role}', to_jsonb(v_role), TRUE);
        v_claims := jsonb_set(v_claims, '{app_metadata}', v_app_meta, TRUE);
        v_claims := jsonb_set(v_claims, '{user_role}', to_jsonb(v_role), TRUE);
    ELSE
        v_claims := v_claims - 'user_role';
        IF jsonb_typeof(v_claims -> 'app_metadata') = 'object' THEN
            v_app_meta := (v_claims -> 'app_metadata') - 'role';
            v_claims := jsonb_set(v_claims, '{app_metadata}', v_app_meta, TRUE);
        END IF;
    END IF;

    RETURN jsonb_set(event, '{claims}', v_claims, TRUE);
END;
$$;

REVOKE ALL ON FUNCTION public.custom_access_token_hook(JSONB) FROM PUBLIC, anon, authenticated;
GRANT USAGE ON SCHEMA public TO supabase_auth_admin;
GRANT EXECUTE ON FUNCTION public.custom_access_token_hook(JSONB) TO supabase_auth_admin;
-- <<< END 20261224150011_functions_triggers_and_auth_hook.sql

-- >>> BEGIN 20261224150012_rls_policies_and_grants.sql
-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 12/12
-- File: 20261224150012_rls_policies_and_grants.sql
-- Scope:
--   - Explicit REVOKE ALL baseline on all 35 tables (zero anon access).
--   - Least-privilege SELECT + column-level UPDATE/INSERT grants.
--   - RLS enabled on ALL 35 tables.
--   - Zero deprecated auth.role(), zero USING (true), zero user_metadata checks.
--   - Explicit `TO authenticated` and `(SELECT auth.uid())` on every policy.
--   - Every UPDATE policy specifies both USING and WITH CHECK.
--   - `payment_webhook_events` and `idempotency_keys` have zero client grants.
-- ============================================================================

-- 1. Revoke all defaults from PUBLIC, anon, and authenticated
REVOKE ALL ON TABLE
    public.profiles, public.user_roles, public.admin_audit_logs,
    public.customer_profiles, public.customer_addresses,
    public.driver_profiles, public.driver_documents, public.driver_verifications,
    public.vehicle_categories, public.vehicles, public.vehicle_documents,
    public.service_zones, public.service_zone_coverage,
    public.bookings, public.booking_stops, public.booking_status_history,
    public.pricing_rules, public.price_quotes, public.fare_breakdowns,
    public.driver_assignments, public.dispatch_events,
    public.trip_tracking_events, public.trip_locations,
    public.payments, public.payment_refunds, public.payment_webhook_events,
    public.driver_earnings, public.reviews,
    public.support_tickets, public.support_messages, public.disputes,
    public.notifications, public.announcements,
    public.system_settings, public.idempotency_keys
FROM PUBLIC, anon, authenticated;

-- 2. Authenticated SELECT baseline (excluding backend-only webhook & idempotency tables)
GRANT SELECT ON TABLE
    public.profiles, public.user_roles, public.admin_audit_logs,
    public.customer_profiles, public.customer_addresses,
    public.driver_profiles, public.driver_documents, public.driver_verifications,
    public.vehicle_categories, public.vehicles, public.vehicle_documents,
    public.service_zones, public.service_zone_coverage,
    public.bookings, public.booking_stops, public.booking_status_history,
    public.pricing_rules, public.price_quotes, public.fare_breakdowns,
    public.driver_assignments, public.dispatch_events,
    public.trip_tracking_events, public.trip_locations,
    public.payments, public.payment_refunds,
    public.driver_earnings, public.reviews,
    public.support_tickets, public.support_messages, public.disputes,
    public.notifications, public.announcements,
    public.system_settings
TO authenticated;

-- 3. Strict column-level write grants
GRANT UPDATE (full_name, phone, avatar_path) ON public.profiles TO authenticated;
GRANT UPDATE (customer_type, company_name, gst_number, billing_address, default_city) ON public.customer_profiles TO authenticated;
GRANT INSERT, UPDATE, DELETE ON public.customer_addresses TO authenticated;
GRANT UPDATE (availability_status, operating_city) ON public.driver_profiles TO authenticated;
GRANT INSERT (booking_id, customer_id, driver_id, rating, comment) ON public.reviews TO authenticated;
GRANT UPDATE (is_read, read_at) ON public.notifications TO authenticated;

-- 4. Enable RLS on ALL 35 tables
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_audit_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.customer_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.customer_addresses ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_documents ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_verifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vehicle_categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vehicles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vehicle_documents ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.service_zones ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.service_zone_coverage ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bookings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.booking_stops ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.booking_status_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pricing_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.price_quotes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.fare_breakdowns ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_assignments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.dispatch_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.trip_tracking_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.trip_locations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payment_refunds ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payment_webhook_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_earnings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.disputes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.announcements ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.system_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.idempotency_keys ENABLE ROW LEVEL SECURITY;

-- 5. Identity & access policies
CREATE POLICY profiles_select_own ON public.profiles
    FOR SELECT TO authenticated
    USING (id = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY profiles_update_own ON public.profiles
    FOR UPDATE TO authenticated
    USING (id = (SELECT auth.uid()))
    WITH CHECK (id = (SELECT auth.uid()));

CREATE POLICY user_roles_select_own ON public.user_roles
    FOR SELECT TO authenticated
    USING (user_id = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY audit_logs_select_admin ON public.admin_audit_logs
    FOR SELECT TO authenticated
    USING ((SELECT private.is_super_admin()));

-- 6. Customer policies
CREATE POLICY customer_profiles_select_own ON public.customer_profiles
    FOR SELECT TO authenticated
    USING (user_id = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY customer_profiles_update_own ON public.customer_profiles
    FOR UPDATE TO authenticated
    USING (user_id = (SELECT auth.uid()))
    WITH CHECK (user_id = (SELECT auth.uid()));

CREATE POLICY customer_addresses_select_own ON public.customer_addresses
    FOR SELECT TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY customer_addresses_insert_own ON public.customer_addresses
    FOR INSERT TO authenticated
    WITH CHECK (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
    );

CREATE POLICY customer_addresses_update_own ON public.customer_addresses
    FOR UPDATE TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
    )
    WITH CHECK (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
    );

CREATE POLICY customer_addresses_delete_own ON public.customer_addresses
    FOR DELETE TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
    );

-- 7. Driver & KYC policies
CREATE POLICY driver_profiles_select_own ON public.driver_profiles
    FOR SELECT TO authenticated
    USING (user_id = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY driver_profiles_update_own ON public.driver_profiles
    FOR UPDATE TO authenticated
    USING (user_id = (SELECT auth.uid()))
    WITH CHECK (
        user_id = (SELECT auth.uid())
        AND EXISTS (
            SELECT 1
            FROM public.profiles AS p
            WHERE p.id = (SELECT auth.uid())
              AND p.account_status = 'ACTIVE'::public.account_status
        )
        AND availability_status IN (
            'OFFLINE'::public.driver_availability,
            'ONLINE'::public.driver_availability
        )
        AND (
            kyc_status = 'APPROVED'::public.kyc_status
            OR availability_status = 'OFFLINE'::public.driver_availability
        )
    );

CREATE POLICY driver_documents_select_own ON public.driver_documents
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY driver_verifications_select_own ON public.driver_verifications
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

-- 8. Fleet & zone catalog policies
CREATE POLICY vehicle_categories_select_active ON public.vehicle_categories
    FOR SELECT TO authenticated
    USING (
        (is_active = TRUE AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY service_zones_select_active ON public.service_zones
    FOR SELECT TO authenticated
    USING (
        (is_active = TRUE AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY zone_coverage_select_active ON public.service_zone_coverage
    FOR SELECT TO authenticated
    USING (
        (is_enabled = TRUE AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY vehicles_select_own_or_admin ON public.vehicles
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY vehicle_documents_select_own_or_admin ON public.vehicle_documents
    FOR SELECT TO authenticated
    USING (
        vehicle_id IN (
            SELECT v.id
            FROM public.vehicles AS v
            INNER JOIN public.driver_profiles AS dp ON dp.id = v.driver_id
            WHERE dp.user_id = (SELECT auth.uid())
        )
        OR (SELECT private.is_super_admin())
    );

-- 9. Bookings & pricing policies
CREATE POLICY bookings_select_participants ON public.bookings
    FOR SELECT TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
        OR driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY booking_stops_select_participants ON public.booking_stops
    FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.bookings AS b
            WHERE b.id = booking_stops.booking_id
              AND (
                  b.customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
                  OR b.driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
              )
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY booking_history_select_participants ON public.booking_status_history
    FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.bookings AS b
            WHERE b.id = booking_status_history.booking_id
              AND (
                  b.customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
                  OR b.driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
              )
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY pricing_rules_select_active ON public.pricing_rules
    FOR SELECT TO authenticated
    USING (
        (
            is_active = TRUE
            AND effective_from <= NOW()
            AND (effective_to IS NULL OR effective_to > NOW())
            AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE)
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY price_quotes_select_own ON public.price_quotes
    FOR SELECT TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY fare_breakdowns_select_participants ON public.fare_breakdowns
    FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.bookings AS b
            WHERE b.id = fare_breakdowns.booking_id
              AND (
                  b.customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
                  OR b.driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
              )
        )
        OR (SELECT private.is_super_admin())
    );

-- 10. Dispatch & tracking policies (anti-spoofing driver_id match on trip_locations)
CREATE POLICY assignments_select_driver_or_admin ON public.driver_assignments
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY dispatch_events_select_admin ON public.dispatch_events
    FOR SELECT TO authenticated
    USING ((SELECT private.is_super_admin()));

CREATE POLICY trip_events_select_participants ON public.trip_tracking_events
    FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.bookings AS b
            WHERE b.id = trip_tracking_events.booking_id
              AND (
                  b.customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
                  OR b.driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
              )
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY trip_locations_select_authorized ON public.trip_locations
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR EXISTS (
            SELECT 1
            FROM public.bookings AS b
            INNER JOIN public.customer_profiles AS cp ON cp.id = b.customer_id
            WHERE b.id = trip_locations.booking_id
              AND b.driver_id = trip_locations.driver_id
              AND cp.user_id = (SELECT auth.uid())
              AND b.status IN (
                  'DRIVER_ASSIGNED'::public.booking_status,
                  'DRIVER_ARRIVED_PICKUP'::public.booking_status,
                  'LOADING'::public.booking_status,
                  'IN_TRANSIT'::public.booking_status,
                  'ARRIVED_DROP'::public.booking_status
              )
        )
        OR (SELECT private.is_super_admin())
    );

-- 11. Payments, driver_earnings & reviews policies
CREATE POLICY payments_select_owner_or_admin ON public.payments
    FOR SELECT TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY payment_refunds_select_owner_or_admin ON public.payment_refunds
    FOR SELECT TO authenticated
    USING (
        payment_id IN (
            SELECT pay.id
            FROM public.payments AS pay
            INNER JOIN public.customer_profiles AS cp ON cp.id = pay.customer_id
            WHERE cp.user_id = (SELECT auth.uid())
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY driver_earnings_select_owner_or_admin ON public.driver_earnings
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY reviews_select_participants ON public.reviews
    FOR SELECT TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
        OR driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY reviews_insert_customer_completed ON public.reviews
    FOR INSERT TO authenticated
    WITH CHECK (
        EXISTS (
            SELECT 1
            FROM public.bookings AS b
            INNER JOIN public.customer_profiles AS cp ON cp.id = b.customer_id
            WHERE b.id = reviews.booking_id
              AND b.customer_id = reviews.customer_id
              AND b.driver_id = reviews.driver_id
              AND cp.user_id = (SELECT auth.uid())
              AND b.status = 'COMPLETED'::public.booking_status
        )
    );

-- 12. Support, disputes, notifications, announcements & settings
CREATE POLICY support_tickets_select_own_or_admin ON public.support_tickets
    FOR SELECT TO authenticated
    USING (requester_id = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY support_messages_select_visible ON public.support_messages
    FOR SELECT TO authenticated
    USING (
        (
            ticket_id IN (SELECT st.id FROM public.support_tickets AS st WHERE st.requester_id = (SELECT auth.uid()))
            AND is_internal = FALSE
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY disputes_select_own_or_admin ON public.disputes
    FOR SELECT TO authenticated
    USING (raised_by = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY notifications_select_recipient ON public.notifications
    FOR SELECT TO authenticated
    USING (recipient_id = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY notifications_update_recipient ON public.notifications
    FOR UPDATE TO authenticated
    USING (recipient_id = (SELECT auth.uid()))
    WITH CHECK (recipient_id = (SELECT auth.uid()));

CREATE POLICY announcements_select_targeted ON public.announcements
    FOR SELECT TO authenticated
    USING (
        (
            is_active = TRUE
            AND published_at IS NOT NULL
            AND published_at <= NOW()
            AND (expires_at IS NULL OR expires_at > NOW())
            AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE)
            AND (target_role IS NULL OR private.has_role(target_role))
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY system_settings_select_public ON public.system_settings
    FOR SELECT TO authenticated
    USING (
        (is_public = TRUE AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE))
        OR (SELECT private.is_super_admin())
    );
-- <<< END 20261224150012_rls_policies_and_grants.sql

-- >>> BEGIN 20261226150013_booking_quote_binding_and_fare_snapshot.sql
ALTER TABLE public.price_quotes
    ADD COLUMN IF NOT EXISTS service_zone_id             UUID REFERENCES public.service_zones(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS pickup_latitude             DOUBLE PRECISION CHECK (pickup_latitude IS NULL OR pickup_latitude BETWEEN -90 AND 90),
    ADD COLUMN IF NOT EXISTS pickup_longitude            DOUBLE PRECISION CHECK (pickup_longitude IS NULL OR pickup_longitude BETWEEN -180 AND 180),
    ADD COLUMN IF NOT EXISTS drop_latitude               DOUBLE PRECISION CHECK (drop_latitude IS NULL OR drop_latitude BETWEEN -90 AND 90),
    ADD COLUMN IF NOT EXISTS drop_longitude              DOUBLE PRECISION CHECK (drop_longitude IS NULL OR drop_longitude BETWEEN -180 AND 180),
    ADD COLUMN IF NOT EXISTS base_fare_inr               NUMERIC(12, 2) CHECK (base_fare_inr IS NULL OR base_fare_inr >= 0),
    ADD COLUMN IF NOT EXISTS distance_fare_inr           NUMERIC(12, 2) CHECK (distance_fare_inr IS NULL OR distance_fare_inr >= 0),
    ADD COLUMN IF NOT EXISTS waiting_charge_inr          NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (waiting_charge_inr >= 0),
    ADD COLUMN IF NOT EXISTS surge_charge_inr            NUMERIC(12, 2) CHECK (surge_charge_inr IS NULL OR surge_charge_inr >= 0),
    ADD COLUMN IF NOT EXISTS minimum_fare_adjustment_inr NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (minimum_fare_adjustment_inr >= 0),
    ADD COLUMN IF NOT EXISTS discount_inr                NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (discount_inr >= 0),
    ADD COLUMN IF NOT EXISTS tax_inr                     NUMERIC(12, 2) CHECK (tax_inr IS NULL OR tax_inr >= 0),
    ADD COLUMN IF NOT EXISTS currency                    CHAR(3) NOT NULL DEFAULT 'INR' CHECK (currency = upper(currency));

ALTER TABLE public.fare_breakdowns
    ADD COLUMN IF NOT EXISTS minimum_fare_adjustment_inr NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (minimum_fare_adjustment_inr >= 0);

ALTER TABLE public.bookings
    ADD COLUMN IF NOT EXISTS price_quote_id              UUID REFERENCES public.price_quotes(id) ON DELETE RESTRICT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'uq_bookings_price_quote_id'
          AND conrelid = 'public.bookings'::regclass
    ) THEN
        ALTER TABLE public.bookings
            ADD CONSTRAINT uq_bookings_price_quote_id UNIQUE (price_quote_id);
    END IF;
END $$;
-- <<< END 20261226150013_booking_quote_binding_and_fare_snapshot.sql

COMMIT;
