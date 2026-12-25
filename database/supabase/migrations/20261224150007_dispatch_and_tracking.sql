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
