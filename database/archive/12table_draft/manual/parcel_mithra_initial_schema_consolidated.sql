-- ============================================================================
-- PARCEL MITHRA — CONSOLIDATED INITIAL DATABASE MIGRATION (MANUAL SQL EDITOR)
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: REVIEWED — NOT YET EXECUTED ON PRODUCTION
--
-- GENERATED EXACTLY FROM:
--   - database/supabase/migrations/20261224140001_schemas_extensions_and_types.sql
--   - database/supabase/migrations/20261224140002_core_tables.sql
--   - database/supabase/migrations/20261224140003_indexes.sql
--   - database/supabase/migrations/20261224140004_functions_and_triggers.sql
--   - database/supabase/migrations/20261224140005_rls_and_grants.sql
--
-- SAFETY:
--   - Wrapped in a single transaction (BEGIN; ... COMMIT;) for atomic apply.
--   - Does NOT create Storage buckets automatically.
--   - Does NOT insert any fake/seed data.
--   - Do NOT execute if the 33-table Member 3 migration set is already applied.
-- ============================================================================

BEGIN;

-- >>> BEGIN 20261224140001_schemas_extensions_and_types.sql
-- ============================================================================
-- PARCEL MITHRA — Supabase CLI Migration 1/5
-- File: 20261224140001_schemas_extensions_and_types.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: REVIEWED — NOT YET EXECUTED ON PRODUCTION
--
-- Scope:
--   - Create non-exposed `private` schema for internal security helpers.
--   - Enable `pgcrypto` extension (if not already enabled).
--   - Define strictly controlled PostgreSQL ENUM types in `public`.
-- ============================================================================

-- Internal schema NOT exposed by Supabase PostgREST Data API
CREATE SCHEMA IF NOT EXISTS private;
REVOKE ALL ON SCHEMA private FROM PUBLIC, anon, authenticated;

-- UUID generation support (PostgreSQL 17 also provides built-in gen_random_uuid())
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- Controlled domain enums (idempotent creation)
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'user_role' AND n.nspname = 'public') THEN
        CREATE TYPE public.user_role AS ENUM ('CUSTOMER', 'DRIVER', 'SUPER_ADMIN');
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

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'vehicle_category' AND n.nspname = 'public') THEN
        CREATE TYPE public.vehicle_category AS ENUM (
            'TWO_WHEELER',
            'THREE_WHEELER',
            'MINI_TRUCK_7FT',
            'MINI_TRUCK_8FT',
            'PICKUP_14FT'
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'location_stop_type' AND n.nspname = 'public') THEN
        CREATE TYPE public.location_stop_type AS ENUM ('PICKUP', 'WAYPOINT', 'DROP');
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

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'notification_channel' AND n.nspname = 'public') THEN
        CREATE TYPE public.notification_channel AS ENUM ('IN_APP', 'SMS', 'EMAIL', 'PUSH');
    END IF;
END $$;
-- <<< END 20261224140001_schemas_extensions_and_types.sql

-- >>> BEGIN 20261224140002_core_tables.sql
-- ============================================================================
-- PARCEL MITHRA — Supabase CLI Migration 2/5
-- File: 20261224140002_core_tables.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: REVIEWED — NOT YET EXECUTED ON PRODUCTION
--
-- Scope:
--   - Create all 12 core application tables in strict foreign-key order.
--   - All primary keys use UUID; all timestamps use TIMESTAMPTZ (UTC).
--   - All monetary values use NUMERIC(12, 2) in INR.
--   - Sensitive documents store private Storage paths only (never public URLs).
--   - No raw payment card numbers, CVVs, or UPI PINs are stored.
-- ============================================================================

-- 1. profiles (1:1 anchor to Supabase auth.users.id)
CREATE TABLE IF NOT EXISTS public.profiles (
    id              UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    role            public.user_role NOT NULL DEFAULT 'CUSTOMER',
    full_name       VARCHAR(150) NOT NULL CHECK (char_length(trim(full_name)) >= 1),
    email           VARCHAR(255) UNIQUE,
    phone_e164      VARCHAR(20) UNIQUE,
    avatar_url      TEXT,
    status          public.account_status NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.profiles IS 'Core user profile anchored 1:1 to auth.users. Role/status are server-managed only.';
COMMENT ON COLUMN public.profiles.avatar_url IS 'Private storage object path in profile-avatars bucket (not a public URL).';

-- 2. customers
CREATE TABLE IF NOT EXISTS public.customers (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    profile_id          UUID NOT NULL UNIQUE REFERENCES public.profiles(id) ON DELETE CASCADE,
    company_name        VARCHAR(200),
    gst_number          VARCHAR(15),
    billing_address     TEXT,
    default_city        VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_customers_gst_length CHECK (gst_number IS NULL OR char_length(gst_number) = 15)
);

COMMENT ON TABLE public.customers IS 'Customer profile extension for individual and business shippers.';

-- 3. drivers
CREATE TABLE IF NOT EXISTS public.drivers (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    profile_id              UUID NOT NULL UNIQUE REFERENCES public.profiles(id) ON DELETE CASCADE,
    license_number          VARCHAR(40) UNIQUE,
    license_expiry_date     DATE,
    license_doc_path        TEXT,
    kyc_status              public.kyc_status NOT NULL DEFAULT 'NOT_SUBMITTED',
    kyc_verified_by         UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    kyc_verified_at         TIMESTAMPTZ,
    availability_status     public.driver_availability NOT NULL DEFAULT 'OFFLINE',
    rating_avg              NUMERIC(3, 2) NOT NULL DEFAULT 0.00,
    completed_trips_count   INTEGER NOT NULL DEFAULT 0,
    operating_city          VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_drivers_rating_range CHECK (rating_avg >= 0 AND rating_avg <= 5),
    CONSTRAINT chk_drivers_trips_non_negative CHECK (completed_trips_count >= 0),
    CONSTRAINT chk_drivers_kyc_audit_consistency CHECK (
        kyc_status <> 'APPROVED' OR kyc_verified_at IS NOT NULL
    )
);

COMMENT ON TABLE public.drivers IS 'Driver partner profile, KYC verification state, and availability status.';
COMMENT ON COLUMN public.drivers.license_doc_path IS 'Private storage object path in driver-documents bucket.';

-- 4. vehicles
CREATE TABLE IF NOT EXISTS public.vehicles (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES public.drivers(id) ON DELETE RESTRICT,
    category                public.vehicle_category NOT NULL,
    registration_number     VARCHAR(25) NOT NULL UNIQUE,
    make                    VARCHAR(80),
    model                   VARCHAR(80),
    payload_capacity_kg     NUMERIC(10, 2) NOT NULL,
    length_ft               NUMERIC(6, 2),
    width_ft                NUMERIC(6, 2),
    height_ft               NUMERIC(6, 2),
    rc_doc_path             TEXT,
    insurance_doc_path      TEXT,
    insurance_expiry_date   DATE,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_vehicles_capacity_positive CHECK (payload_capacity_kg > 0),
    CONSTRAINT chk_vehicles_dimensions_positive CHECK (
        (length_ft IS NULL OR length_ft > 0)
        AND (width_ft IS NULL OR width_ft > 0)
        AND (height_ft IS NULL OR height_ft > 0)
    )
);

COMMENT ON TABLE public.vehicles IS 'Driver-owned vehicles with payload specs and private compliance document paths.';

-- 5. fare_rules
CREATE TABLE IF NOT EXISTS public.fare_rules (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    city                    VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    vehicle_category        public.vehicle_category NOT NULL,
    base_fare_inr           NUMERIC(12, 2) NOT NULL,
    base_distance_km        NUMERIC(8, 2) NOT NULL,
    per_km_rate_inr         NUMERIC(12, 2) NOT NULL,
    per_min_waiting_inr     NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    minimum_fare_inr        NUMERIC(12, 2) NOT NULL,
    surge_multiplier_cap    NUMERIC(4, 2) NOT NULL DEFAULT 1.50,
    platform_commission_pct NUMERIC(5, 2) NOT NULL DEFAULT 15.00,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    effective_from          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    effective_to            TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_fare_non_negative CHECK (
        base_fare_inr >= 0 AND base_distance_km >= 0 AND per_km_rate_inr >= 0
        AND per_min_waiting_inr >= 0 AND minimum_fare_inr >= 0
    ),
    CONSTRAINT chk_fare_commission_pct CHECK (platform_commission_pct >= 0 AND platform_commission_pct <= 100),
    CONSTRAINT chk_fare_surge_cap CHECK (surge_multiplier_cap >= 1.00 AND surge_multiplier_cap <= 5.00),
    CONSTRAINT chk_fare_effective_window CHECK (effective_to IS NULL OR effective_to > effective_from)
);

COMMENT ON TABLE public.fare_rules IS 'Versioned city and vehicle category pricing slabs managed by backend/admin.';

-- 6. bookings
CREATE TABLE IF NOT EXISTS public.bookings (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_number          VARCHAR(32) NOT NULL UNIQUE,
    customer_id             UUID NOT NULL REFERENCES public.customers(id) ON DELETE RESTRICT,
    driver_id               UUID REFERENCES public.drivers(id) ON DELETE SET NULL,
    vehicle_id              UUID REFERENCES public.vehicles(id) ON DELETE SET NULL,
    vehicle_category        public.vehicle_category NOT NULL,
    fare_rule_id            UUID REFERENCES public.fare_rules(id) ON DELETE SET NULL,
    status                  public.booking_status NOT NULL DEFAULT 'DRAFT',
    city                    VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    goods_description       VARCHAR(300),
    estimated_weight_kg     NUMERIC(10, 2),
    estimated_distance_km   NUMERIC(10, 2),
    estimated_duration_min  INTEGER,
    estimated_fare_inr      NUMERIC(12, 2),
    final_fare_inr          NUMERIC(12, 2),
    currency                CHAR(3) NOT NULL DEFAULT 'INR',
    scheduled_at            TIMESTAMPTZ,
    started_at              TIMESTAMPTZ,
    completed_at            TIMESTAMPTZ,
    cancelled_at            TIMESTAMPTZ,
    cancellation_reason     TEXT,
    idempotency_key         VARCHAR(100) UNIQUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_bookings_weight_positive CHECK (estimated_weight_kg IS NULL OR estimated_weight_kg > 0),
    CONSTRAINT chk_bookings_distance_non_neg CHECK (estimated_distance_km IS NULL OR estimated_distance_km >= 0),
    CONSTRAINT chk_bookings_duration_non_neg CHECK (estimated_duration_min IS NULL OR estimated_duration_min >= 0),
    CONSTRAINT chk_bookings_fare_non_neg CHECK (
        (estimated_fare_inr IS NULL OR estimated_fare_inr >= 0)
        AND (final_fare_inr IS NULL OR final_fare_inr >= 0)
    ),
    CONSTRAINT chk_bookings_currency_iso CHECK (currency = upper(currency))
);

COMMENT ON TABLE public.bookings IS 'Core shipment lifecycle record. All writes go through Java Spring Boot.';

-- 7. booking_locations (ordered pickup, waypoint, and drop stops)
CREATE TABLE IF NOT EXISTS public.booking_locations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id      UUID NOT NULL REFERENCES public.bookings(id) ON DELETE CASCADE,
    stop_type       public.location_stop_type NOT NULL,
    sequence_order  SMALLINT NOT NULL,
    address_line    TEXT NOT NULL,
    landmark        VARCHAR(200),
    contact_name    VARCHAR(150),
    contact_phone   VARCHAR(20),
    latitude        DOUBLE PRECISION NOT NULL,
    longitude       DOUBLE PRECISION NOT NULL,
    google_place_id VARCHAR(255),
    arrived_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_booking_stop_sequence UNIQUE (booking_id, sequence_order),
    CONSTRAINT chk_booking_loc_seq_non_neg CHECK (sequence_order >= 0),
    CONSTRAINT chk_booking_loc_lat CHECK (latitude >= -90 AND latitude <= 90),
    CONSTRAINT chk_booking_loc_lng CHECK (longitude >= -180 AND longitude <= 180)
);

COMMENT ON TABLE public.booking_locations IS 'Ordered pickup, waypoint, and drop-off stops for a booking.';

-- 8. driver_locations (GPS telemetry scoped to driver and optional active booking)
CREATE TABLE IF NOT EXISTS public.driver_locations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id       UUID NOT NULL REFERENCES public.drivers(id) ON DELETE CASCADE,
    booking_id      UUID REFERENCES public.bookings(id) ON DELETE SET NULL,
    latitude        DOUBLE PRECISION NOT NULL,
    longitude       DOUBLE PRECISION NOT NULL,
    heading_deg     NUMERIC(5, 2),
    speed_kmph      NUMERIC(6, 2),
    accuracy_m      NUMERIC(8, 2),
    recorded_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_driver_loc_lat CHECK (latitude >= -90 AND latitude <= 90),
    CONSTRAINT chk_driver_loc_lng CHECK (longitude >= -180 AND longitude <= 180),
    CONSTRAINT chk_driver_loc_heading CHECK (heading_deg IS NULL OR (heading_deg >= 0 AND heading_deg <= 360)),
    CONSTRAINT chk_driver_loc_speed_non_neg CHECK (speed_kmph IS NULL OR speed_kmph >= 0),
    CONSTRAINT chk_driver_loc_accuracy_non_neg CHECK (accuracy_m IS NULL OR accuracy_m >= 0)
);

COMMENT ON TABLE public.driver_locations IS 'Driver GPS telemetry. Avoid excessive write frequency; prune historical rows via retention job.';

-- 9. payments (Razorpay orders, captures, refunds — backend writes only)
CREATE TABLE IF NOT EXISTS public.payments (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id              UUID NOT NULL REFERENCES public.bookings(id) ON DELETE RESTRICT,
    customer_id             UUID NOT NULL REFERENCES public.customers(id) ON DELETE RESTRICT,
    amount_inr              NUMERIC(12, 2) NOT NULL,
    currency                CHAR(3) NOT NULL DEFAULT 'INR',
    method                  public.payment_method,
    status                  public.payment_status NOT NULL DEFAULT 'PENDING',
    razorpay_order_id       VARCHAR(100) UNIQUE,
    razorpay_payment_id     VARCHAR(100) UNIQUE,
    signature_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    failure_reason          TEXT,
    paid_at                 TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payments_amount_positive CHECK (amount_inr > 0),
    CONSTRAINT chk_payments_currency_iso CHECK (currency = upper(currency))
);

COMMENT ON TABLE public.payments IS 'Payment ledger containing Razorpay references only. Never writable by browser clients.';

-- 10. driver_earnings (append-oriented payout ledger — backend writes only)
CREATE TABLE IF NOT EXISTS public.driver_earnings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id       UUID NOT NULL REFERENCES public.drivers(id) ON DELETE RESTRICT,
    booking_id      UUID REFERENCES public.bookings(id) ON DELETE SET NULL,
    entry_type      public.earning_entry_type NOT NULL,
    amount_inr      NUMERIC(12, 2) NOT NULL,
    currency        CHAR(3) NOT NULL DEFAULT 'INR',
    description     VARCHAR(300),
    settled_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_driver_earnings_nonzero CHECK (amount_inr <> 0),
    CONSTRAINT chk_driver_earnings_currency_iso CHECK (currency = upper(currency))
);

COMMENT ON TABLE public.driver_earnings IS 'Append-oriented driver payout ledger. Never writable by browser clients.';

-- 11. reviews (one customer rating per completed booking)
CREATE TABLE IF NOT EXISTS public.reviews (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id      UUID NOT NULL UNIQUE REFERENCES public.bookings(id) ON DELETE CASCADE,
    customer_id     UUID NOT NULL REFERENCES public.customers(id) ON DELETE RESTRICT,
    driver_id       UUID NOT NULL REFERENCES public.drivers(id) ON DELETE RESTRICT,
    rating          SMALLINT NOT NULL,
    comment         TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_reviews_rating_range CHECK (rating >= 1 AND rating <= 5)
);

COMMENT ON TABLE public.reviews IS 'One customer-to-driver review per completed booking.';

-- 12. notifications
CREATE TABLE IF NOT EXISTS public.notifications (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_id    UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    booking_id      UUID REFERENCES public.bookings(id) ON DELETE SET NULL,
    channel         public.notification_channel NOT NULL DEFAULT 'IN_APP',
    title           VARCHAR(160) NOT NULL,
    body            TEXT NOT NULL,
    metadata_json   JSONB,
    is_read         BOOLEAN NOT NULL DEFAULT FALSE,
    read_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.notifications IS 'In-app and outbound notifications scoped to recipient_id.';
-- <<< END 20261224140002_core_tables.sql

-- >>> BEGIN 20261224140003_indexes.sql
-- ============================================================================
-- PARCEL MITHRA — Supabase CLI Migration 3/5
-- File: 20261224140003_indexes.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: REVIEWED — NOT YET EXECUTED ON PRODUCTION
--
-- Scope:
--   - Covering indexes for all non-unique foreign keys (prevents lock/scan issues).
--   - Operational lookup indexes aligned with RLS predicates and Bengaluru dispatch.
-- ============================================================================

-- profiles
CREATE INDEX IF NOT EXISTS idx_profiles_role ON public.profiles(role);
CREATE INDEX IF NOT EXISTS idx_profiles_status ON public.profiles(status);

-- drivers (profile_id already indexed by UNIQUE constraint)
CREATE INDEX IF NOT EXISTS idx_drivers_availability_city
    ON public.drivers(operating_city, availability_status)
    WHERE kyc_status = 'APPROVED';
CREATE INDEX IF NOT EXISTS idx_drivers_kyc_status ON public.drivers(kyc_status);
CREATE INDEX IF NOT EXISTS idx_drivers_kyc_verified_by
    ON public.drivers(kyc_verified_by)
    WHERE kyc_verified_by IS NOT NULL;

-- vehicles
CREATE INDEX IF NOT EXISTS idx_vehicles_driver_id ON public.vehicles(driver_id);
CREATE INDEX IF NOT EXISTS idx_vehicles_category_active ON public.vehicles(category, is_active);

-- fare_rules
CREATE INDEX IF NOT EXISTS idx_fare_rules_lookup
    ON public.fare_rules(city, vehicle_category, is_active);

-- bookings
CREATE INDEX IF NOT EXISTS idx_bookings_customer_created
    ON public.bookings(customer_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_bookings_driver_status
    ON public.bookings(driver_id, status);
CREATE INDEX IF NOT EXISTS idx_bookings_status_city
    ON public.bookings(city, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_bookings_vehicle_id
    ON public.bookings(vehicle_id)
    WHERE vehicle_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_bookings_fare_rule_id
    ON public.bookings(fare_rule_id)
    WHERE fare_rule_id IS NOT NULL;

-- booking_locations
CREATE INDEX IF NOT EXISTS idx_booking_locations_booking_id
    ON public.booking_locations(booking_id);

-- driver_locations
CREATE INDEX IF NOT EXISTS idx_driver_locations_driver_recorded
    ON public.driver_locations(driver_id, recorded_at DESC);
CREATE INDEX IF NOT EXISTS idx_driver_locations_booking_recorded
    ON public.driver_locations(booking_id, recorded_at DESC)
    WHERE booking_id IS NOT NULL;

-- payments
CREATE INDEX IF NOT EXISTS idx_payments_booking_id ON public.payments(booking_id);
CREATE INDEX IF NOT EXISTS idx_payments_customer_status ON public.payments(customer_id, status);

-- driver_earnings
CREATE INDEX IF NOT EXISTS idx_driver_earnings_driver_created
    ON public.driver_earnings(driver_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_driver_earnings_booking_id
    ON public.driver_earnings(booking_id)
    WHERE booking_id IS NOT NULL;

-- reviews (booking_id already indexed by UNIQUE constraint)
CREATE INDEX IF NOT EXISTS idx_reviews_customer_id ON public.reviews(customer_id);
CREATE INDEX IF NOT EXISTS idx_reviews_driver_id ON public.reviews(driver_id, created_at DESC);

-- notifications
CREATE INDEX IF NOT EXISTS idx_notifications_recipient_unread
    ON public.notifications(recipient_id, is_read, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_booking_id
    ON public.notifications(booking_id)
    WHERE booking_id IS NOT NULL;
-- <<< END 20261224140003_indexes.sql

-- >>> BEGIN 20261224140004_functions_and_triggers.sql
-- ============================================================================
-- PARCEL MITHRA — Supabase CLI Migration 4/5
-- File: 20261224140004_functions_and_triggers.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: REVIEWED — NOT YET EXECUTED ON PRODUCTION
--
-- Scope:
--   - All helper functions live in non-exposed `private` schema.
--   - Every function explicitly sets `search_path = ''` to prevent hijacking.
--   - `current_app_role()` and `is_super_admin()` use SECURITY INVOKER and
--     inspect ONLY server-managed `auth.jwt() -> 'app_metadata' ->> 'role'`
--     (NEVER user-editable `user_metadata`).
--   - `protect_profile_privileged_fields()` blocks client modification of
--     `id`, `role`, `status`, and `email` (defense in depth alongside grants).
--   - `handle_new_auth_user()` safely provisions `profiles` + `customers`
--     after Supabase Auth registration with hardcoded `role = 'CUSTOMER'`.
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

-- Attach updated_at triggers to all 12 tables
DROP TRIGGER IF EXISTS trg_profiles_updated_at ON public.profiles;
CREATE TRIGGER trg_profiles_updated_at
    BEFORE UPDATE ON public.profiles
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_customers_updated_at ON public.customers;
CREATE TRIGGER trg_customers_updated_at
    BEFORE UPDATE ON public.customers
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_drivers_updated_at ON public.drivers;
CREATE TRIGGER trg_drivers_updated_at
    BEFORE UPDATE ON public.drivers
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_vehicles_updated_at ON public.vehicles;
CREATE TRIGGER trg_vehicles_updated_at
    BEFORE UPDATE ON public.vehicles
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_fare_rules_updated_at ON public.fare_rules;
CREATE TRIGGER trg_fare_rules_updated_at
    BEFORE UPDATE ON public.fare_rules
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_bookings_updated_at ON public.bookings;
CREATE TRIGGER trg_bookings_updated_at
    BEFORE UPDATE ON public.bookings
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_booking_locations_updated_at ON public.booking_locations;
CREATE TRIGGER trg_booking_locations_updated_at
    BEFORE UPDATE ON public.booking_locations
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_driver_locations_updated_at ON public.driver_locations;
CREATE TRIGGER trg_driver_locations_updated_at
    BEFORE UPDATE ON public.driver_locations
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_payments_updated_at ON public.payments;
CREATE TRIGGER trg_payments_updated_at
    BEFORE UPDATE ON public.payments
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_driver_earnings_updated_at ON public.driver_earnings;
CREATE TRIGGER trg_driver_earnings_updated_at
    BEFORE UPDATE ON public.driver_earnings
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_reviews_updated_at ON public.reviews;
CREATE TRIGGER trg_reviews_updated_at
    BEFORE UPDATE ON public.reviews
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_notifications_updated_at ON public.notifications;
CREATE TRIGGER trg_notifications_updated_at
    BEFORE UPDATE ON public.notifications
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

-- 2. Trusted server-managed app_metadata role helper (SECURITY INVOKER)
-- Never inspects mutable `user_metadata`. Rejects anonymous Supabase sessions.
CREATE OR REPLACE FUNCTION private.current_app_role()
RETURNS TEXT
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = ''
AS $$
    SELECT CASE
        WHEN COALESCE((auth.jwt() ->> 'is_anonymous')::BOOLEAN, FALSE) THEN ''
        ELSE UPPER(COALESCE(auth.jwt() -> 'app_metadata' ->> 'role', ''))
    END;
$$;

REVOKE ALL ON FUNCTION private.current_app_role() FROM PUBLIC, anon;
GRANT USAGE ON SCHEMA private TO authenticated;
GRANT EXECUTE ON FUNCTION private.current_app_role() TO authenticated;

CREATE OR REPLACE FUNCTION private.is_super_admin()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = ''
AS $$
    SELECT private.current_app_role() = 'SUPER_ADMIN';
$$;

REVOKE ALL ON FUNCTION private.is_super_admin() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION private.is_super_admin() TO authenticated;

-- 3. Defense-in-depth guard: prevent direct client mutation of privileged profile fields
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
        IF NEW.role IS DISTINCT FROM OLD.role THEN
            RAISE EXCEPTION 'Cannot modify profile role' USING ERRCODE = '42501';
        END IF;
        IF NEW.status IS DISTINCT FROM OLD.status THEN
            RAISE EXCEPTION 'Cannot modify profile status' USING ERRCODE = '42501';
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

-- 4. Keep notifications.read_at consistent with is_read transitions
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

-- 5. Safe automatic provisioning after Supabase Auth user registration
-- Uses SECURITY DEFINER strictly because auth.users trigger runs under supabase_auth_admin
-- and must insert into RLS-protected public.profiles / public.customers.
-- ALWAYS hardcodes role = 'CUSTOMER'; ignores any role supplied in raw_user_meta_data.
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

    INSERT INTO public.profiles (id, role, full_name, email, phone_e164, status)
    VALUES (
        NEW.id,
        'CUSTOMER'::public.user_role,
        v_full_name,
        NEW.email,
        v_phone,
        'ACTIVE'::public.account_status
    )
    ON CONFLICT (id) DO NOTHING;

    INSERT INTO public.customers (profile_id, default_city)
    VALUES (NEW.id, 'Bengaluru')
    ON CONFLICT (profile_id) DO NOTHING;

    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.handle_new_auth_user() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION private.handle_new_auth_user();
-- <<< END 20261224140004_functions_and_triggers.sql

-- >>> BEGIN 20261224140005_rls_and_grants.sql
-- ============================================================================
-- PARCEL MITHRA — Supabase CLI Migration 5/5
-- File: 20261224140005_rls_and_grants.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: REVIEWED — NOT YET EXECUTED ON PRODUCTION
--
-- Security Design:
--   - Explicit least-privilege REVOKE/GRANT baseline (no anon access to tables).
--   - RLS enabled on ALL 12 application tables.
--   - Zero deprecated `auth.role()` calls (uses `TO authenticated`).
--   - Zero `USING (true)` policies on application data.
--   - Zero recursive subqueries on `public.profiles` (FIXED).
--   - All `auth.uid()` calls wrapped in `(SELECT auth.uid())` for InitPlan perf.
--   - Every UPDATE policy specifies both USING and WITH CHECK.
--   - `private.is_super_admin()` reads trusted `app_metadata.role` ONLY.
--   - `payments`, `driver_earnings`, `fare_rules`, `bookings`, `booking_locations`,
--     `driver_locations`, and `vehicles` are backend-write-only (Spring Boot JDBC
--     or server-side service_role).
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Least-privilege table and column grants
-- ----------------------------------------------------------------------------
REVOKE ALL ON TABLE
    public.profiles,
    public.customers,
    public.drivers,
    public.vehicles,
    public.fare_rules,
    public.bookings,
    public.booking_locations,
    public.driver_locations,
    public.payments,
    public.driver_earnings,
    public.reviews,
    public.notifications
FROM PUBLIC, anon, authenticated;

-- Authenticated read access (row visibility strictly enforced by RLS below)
GRANT SELECT ON TABLE
    public.profiles,
    public.customers,
    public.drivers,
    public.vehicles,
    public.fare_rules,
    public.bookings,
    public.booking_locations,
    public.driver_locations,
    public.payments,
    public.driver_earnings,
    public.reviews,
    public.notifications
TO authenticated;

-- Column-level UPDATE grants (prevents modifying role, status, kyc_status, ratings, etc.)
GRANT UPDATE (full_name, phone_e164, avatar_url) ON public.profiles TO authenticated;
GRANT UPDATE (company_name, gst_number, billing_address, default_city) ON public.customers TO authenticated;
GRANT UPDATE (availability_status) ON public.drivers TO authenticated;
GRANT UPDATE (is_read, read_at) ON public.notifications TO authenticated;

-- Customer may insert a single review for their own COMPLETED booking
GRANT INSERT (booking_id, customer_id, driver_id, rating, comment) ON public.reviews TO authenticated;

-- ----------------------------------------------------------------------------
-- 2. Enable RLS on every application table
-- ----------------------------------------------------------------------------
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.customers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.drivers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vehicles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.fare_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bookings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.booking_locations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_locations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_earnings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;

-- ----------------------------------------------------------------------------
-- 3. Drop legacy policy names if re-run over an earlier draft
-- ----------------------------------------------------------------------------
DROP POLICY IF EXISTS profiles_select_own ON public.profiles;
DROP POLICY IF EXISTS profiles_update_own ON public.profiles;
DROP POLICY IF EXISTS customers_select_own ON public.customers;
DROP POLICY IF EXISTS customers_update_own ON public.customers;
DROP POLICY IF EXISTS drivers_select_own ON public.drivers;
DROP POLICY IF EXISTS drivers_update_own ON public.drivers;
DROP POLICY IF EXISTS vehicles_select_owner_or_admin ON public.vehicles;
DROP POLICY IF EXISTS fare_rules_select_authenticated ON public.fare_rules;
DROP POLICY IF EXISTS bookings_select_participants ON public.bookings;
DROP POLICY IF EXISTS booking_locations_select_participants ON public.booking_locations;
DROP POLICY IF EXISTS driver_locations_select_authorized ON public.driver_locations;
DROP POLICY IF EXISTS payments_select_owner_or_admin ON public.payments;
DROP POLICY IF EXISTS driver_earnings_select_owner_or_admin ON public.driver_earnings;
DROP POLICY IF EXISTS reviews_select_participants ON public.reviews;
DROP POLICY IF EXISTS reviews_insert_customer_completed ON public.reviews;
DROP POLICY IF EXISTS notifications_select_recipient ON public.notifications;
DROP POLICY IF EXISTS notifications_update_read_recipient ON public.notifications;

-- ----------------------------------------------------------------------------
-- 4. RLS Policies (17 policies across 12 tables)
-- ----------------------------------------------------------------------------

-- 4.1 profiles (FIXED: zero recursion — column grants + BEFORE UPDATE trigger protect role/status/email)
CREATE POLICY profiles_select_own
    ON public.profiles
    FOR SELECT
    TO authenticated
    USING (
        id = (SELECT auth.uid())
        OR private.is_super_admin()
    );

CREATE POLICY profiles_update_own
    ON public.profiles
    FOR UPDATE
    TO authenticated
    USING (id = (SELECT auth.uid()))
    WITH CHECK (id = (SELECT auth.uid()));

-- 4.2 customers
CREATE POLICY customers_select_own
    ON public.customers
    FOR SELECT
    TO authenticated
    USING (
        profile_id = (SELECT auth.uid())
        OR private.is_super_admin()
    );

CREATE POLICY customers_update_own
    ON public.customers
    FOR UPDATE
    TO authenticated
    USING (profile_id = (SELECT auth.uid()))
    WITH CHECK (profile_id = (SELECT auth.uid()));

-- 4.3 drivers (drivers may only toggle availability; going ONLINE/ON_TRIP requires APPROVED KYC)
CREATE POLICY drivers_select_own
    ON public.drivers
    FOR SELECT
    TO authenticated
    USING (
        profile_id = (SELECT auth.uid())
        OR private.is_super_admin()
    );

CREATE POLICY drivers_update_own
    ON public.drivers
    FOR UPDATE
    TO authenticated
    USING (profile_id = (SELECT auth.uid()))
    WITH CHECK (
        profile_id = (SELECT auth.uid())
        AND (
            kyc_status = 'APPROVED'::public.kyc_status
            OR availability_status = 'OFFLINE'::public.driver_availability
        )
    );

-- 4.4 vehicles (read-only for owning driver or SUPER_ADMIN; writes backend-only)
CREATE POLICY vehicles_select_owner_or_admin
    ON public.vehicles
    FOR SELECT
    TO authenticated
    USING (
        driver_id IN (
            SELECT d.id
            FROM public.drivers AS d
            WHERE d.profile_id = (SELECT auth.uid())
        )
        OR private.is_super_admin()
    );

-- 4.5 fare_rules (active rules visible to non-anonymous authenticated users; all rules to SUPER_ADMIN)
CREATE POLICY fare_rules_select_authenticated
    ON public.fare_rules
    FOR SELECT
    TO authenticated
    USING (
        (
            is_active = TRUE
            AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE)
        )
        OR private.is_super_admin()
    );

-- 4.6 bookings (customer owns OR assigned driver OR SUPER_ADMIN; writes backend-only)
CREATE POLICY bookings_select_participants
    ON public.bookings
    FOR SELECT
    TO authenticated
    USING (
        customer_id IN (
            SELECT c.id
            FROM public.customers AS c
            WHERE c.profile_id = (SELECT auth.uid())
        )
        OR driver_id IN (
            SELECT d.id
            FROM public.drivers AS d
            WHERE d.profile_id = (SELECT auth.uid())
        )
        OR private.is_super_admin()
    );

-- 4.7 booking_locations (scoped strictly to booking participants or SUPER_ADMIN)
CREATE POLICY booking_locations_select_participants
    ON public.booking_locations
    FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1
            FROM public.bookings AS b
            WHERE b.id = booking_locations.booking_id
              AND (
                  b.customer_id IN (
                      SELECT c.id FROM public.customers AS c WHERE c.profile_id = (SELECT auth.uid())
                  )
                  OR b.driver_id IN (
                      SELECT d.id FROM public.drivers AS d WHERE d.profile_id = (SELECT auth.uid())
                  )
              )
        )
        OR private.is_super_admin()
    );

-- 4.8 driver_locations (owning driver OR customer of active matching booking OR SUPER_ADMIN)
CREATE POLICY driver_locations_select_authorized
    ON public.driver_locations
    FOR SELECT
    TO authenticated
    USING (
        driver_id IN (
            SELECT d.id
            FROM public.drivers AS d
            WHERE d.profile_id = (SELECT auth.uid())
        )
        OR EXISTS (
            SELECT 1
            FROM public.bookings AS b
            INNER JOIN public.customers AS c ON c.id = b.customer_id
            WHERE b.id = driver_locations.booking_id
              AND b.driver_id = driver_locations.driver_id
              AND c.profile_id = (SELECT auth.uid())
              AND b.status IN (
                  'DRIVER_ASSIGNED'::public.booking_status,
                  'DRIVER_ARRIVED_PICKUP'::public.booking_status,
                  'LOADING'::public.booking_status,
                  'IN_TRANSIT'::public.booking_status,
                  'ARRIVED_DROP'::public.booking_status
              )
        )
        OR private.is_super_admin()
    );

-- 4.9 payments (read-only for owning customer or SUPER_ADMIN; zero client writes)
CREATE POLICY payments_select_owner_or_admin
    ON public.payments
    FOR SELECT
    TO authenticated
    USING (
        customer_id IN (
            SELECT c.id
            FROM public.customers AS c
            WHERE c.profile_id = (SELECT auth.uid())
        )
        OR private.is_super_admin()
    );

-- 4.10 driver_earnings (read-only for owning driver or SUPER_ADMIN; zero client writes)
CREATE POLICY driver_earnings_select_owner_or_admin
    ON public.driver_earnings
    FOR SELECT
    TO authenticated
    USING (
        driver_id IN (
            SELECT d.id
            FROM public.drivers AS d
            WHERE d.profile_id = (SELECT auth.uid())
        )
        OR private.is_super_admin()
    );

-- 4.11 reviews (readable by booking participants or SUPER_ADMIN; insert only by customer on COMPLETED booking)
CREATE POLICY reviews_select_participants
    ON public.reviews
    FOR SELECT
    TO authenticated
    USING (
        customer_id IN (
            SELECT c.id
            FROM public.customers AS c
            WHERE c.profile_id = (SELECT auth.uid())
        )
        OR driver_id IN (
            SELECT d.id
            FROM public.drivers AS d
            WHERE d.profile_id = (SELECT auth.uid())
        )
        OR private.is_super_admin()
    );

CREATE POLICY reviews_insert_customer_completed
    ON public.reviews
    FOR INSERT
    TO authenticated
    WITH CHECK (
        EXISTS (
            SELECT 1
            FROM public.bookings AS b
            INNER JOIN public.customers AS c ON c.id = b.customer_id
            WHERE b.id = reviews.booking_id
              AND b.customer_id = reviews.customer_id
              AND b.driver_id = reviews.driver_id
              AND c.profile_id = (SELECT auth.uid())
              AND b.status = 'COMPLETED'::public.booking_status
        )
    );

-- 4.12 notifications (recipient can read and mark read only; SUPER_ADMIN can read for support audit)
CREATE POLICY notifications_select_recipient
    ON public.notifications
    FOR SELECT
    TO authenticated
    USING (
        recipient_id = (SELECT auth.uid())
        OR private.is_super_admin()
    );

CREATE POLICY notifications_update_read_recipient
    ON public.notifications
    FOR UPDATE
    TO authenticated
    USING (recipient_id = (SELECT auth.uid()))
    WITH CHECK (recipient_id = (SELECT auth.uid()));
-- <<< END 20261224140005_rls_and_grants.sql

COMMIT;
