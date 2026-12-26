-- ============================================================================
-- PARCEL MITHRA — Migration 006: Bookings, Stops & Status History
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- ============================================================================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'booking_status') THEN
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
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'booking_stop_type') THEN
        CREATE TYPE public.booking_stop_type AS ENUM ('PICKUP', 'WAYPOINT', 'DROP');
    END IF;
END $$;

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
    estimated_weight_kg     NUMERIC(10, 2) CHECK (estimated_weight_kg IS NULL OR estimated_weight_kg > 0),
    estimated_distance_km   NUMERIC(10, 2) CHECK (estimated_distance_km IS NULL OR estimated_distance_km >= 0),
    estimated_duration_min  INTEGER CHECK (estimated_duration_min IS NULL OR estimated_duration_min >= 0),
    quoted_amount_inr       NUMERIC(12, 2) CHECK (quoted_amount_inr IS NULL OR quoted_amount_inr >= 0),
    final_amount_inr        NUMERIC(12, 2) CHECK (final_amount_inr IS NULL OR final_amount_inr >= 0),
    currency                CHAR(3) NOT NULL DEFAULT 'INR',
    scheduled_at            TIMESTAMPTZ,
    started_at              TIMESTAMPTZ,
    completed_at            TIMESTAMPTZ,
    cancelled_at            TIMESTAMPTZ,
    cancellation_reason     TEXT,
    idempotency_key         VARCHAR(100) UNIQUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DROP TRIGGER IF EXISTS trg_bookings_updated_at ON public.bookings;
CREATE TRIGGER trg_bookings_updated_at
    BEFORE UPDATE ON public.bookings
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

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

DROP TRIGGER IF EXISTS trg_booking_stops_updated_at ON public.booking_stops;
CREATE TRIGGER trg_booking_stops_updated_at
    BEFORE UPDATE ON public.booking_stops
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

CREATE TABLE IF NOT EXISTS public.booking_status_history (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id          UUID NOT NULL REFERENCES public.bookings(id) ON DELETE CASCADE,
    from_status         public.booking_status,
    to_status           public.booking_status NOT NULL,
    changed_by          UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    reason              TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
