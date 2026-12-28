-- ============================================================================
-- PARCEL MITHRA — Migration 009: Trip Tracking Events & Locations
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- ============================================================================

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

-- Controlled sampling table for active trip GPS telemetry (avoid excessive write frequency)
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
