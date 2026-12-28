-- ============================================================================
-- PARCEL MITHRA — Migration 008: Dispatch & Driver Assignments
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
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

DROP TRIGGER IF EXISTS trg_driver_assignments_updated_at ON public.driver_assignments;
CREATE TRIGGER trg_driver_assignments_updated_at
    BEFORE UPDATE ON public.driver_assignments
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

CREATE TABLE IF NOT EXISTS public.dispatch_events (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id          UUID NOT NULL REFERENCES public.bookings(id) ON DELETE CASCADE,
    assignment_id       UUID REFERENCES public.driver_assignments(id) ON DELETE SET NULL,
    event_type          VARCHAR(40) NOT NULL,
    payload             JSONB,
    created_by          UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
