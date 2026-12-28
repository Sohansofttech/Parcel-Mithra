-- ============================================================================
-- PARCEL MITHRA — Migration 007: Pricing Rules, Price Quotes & Fare Breakdowns
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- ============================================================================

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

DROP TRIGGER IF EXISTS trg_pricing_rules_updated_at ON public.pricing_rules;
CREATE TRIGGER trg_pricing_rules_updated_at
    BEFORE UPDATE ON public.pricing_rules
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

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
    currency                CHAR(3) NOT NULL DEFAULT 'INR',
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DROP TRIGGER IF EXISTS trg_fare_breakdowns_updated_at ON public.fare_breakdowns;
CREATE TRIGGER trg_fare_breakdowns_updated_at
    BEFORE UPDATE ON public.fare_breakdowns
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();
