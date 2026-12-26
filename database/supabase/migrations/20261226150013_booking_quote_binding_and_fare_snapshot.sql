-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 13/13
-- File: 20261226150013_booking_quote_binding_and_fare_snapshot.sql
-- Scope: Bind bookings 1:1 to a single price_quote, persist quoted pickup/drop
--        coordinates and service_zone_id, and snapshot an exact reconciling
--        fare breakdown (including waiting, discount, and minimum fare adj).
-- ============================================================================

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
