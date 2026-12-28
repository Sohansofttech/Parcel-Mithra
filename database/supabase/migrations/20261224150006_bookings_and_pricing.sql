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
