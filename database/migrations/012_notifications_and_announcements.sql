-- ============================================================================
-- PARCEL MITHRA — Migration 012: Notifications & Announcements
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- ============================================================================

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

DROP TRIGGER IF EXISTS trg_notifications_updated_at ON public.notifications;
CREATE TRIGGER trg_notifications_updated_at
    BEFORE UPDATE ON public.notifications
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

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

DROP TRIGGER IF EXISTS trg_announcements_updated_at ON public.announcements;
CREATE TRIGGER trg_announcements_updated_at
    BEFORE UPDATE ON public.announcements
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();
