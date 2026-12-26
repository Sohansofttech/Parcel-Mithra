-- ============================================================================
-- PARCEL MITHRA — Migration 011: Support Tickets, Messages & Disputes
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- ============================================================================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'ticket_status') THEN
        CREATE TYPE public.ticket_status AS ENUM ('OPEN', 'IN_PROGRESS', 'WAITING_USER', 'RESOLVED', 'CLOSED');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'ticket_priority') THEN
        CREATE TYPE public.ticket_priority AS ENUM ('LOW', 'MEDIUM', 'HIGH', 'URGENT');
    END IF;
END $$;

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

DROP TRIGGER IF EXISTS trg_support_tickets_updated_at ON public.support_tickets;
CREATE TRIGGER trg_support_tickets_updated_at
    BEFORE UPDATE ON public.support_tickets
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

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

DROP TRIGGER IF EXISTS trg_disputes_updated_at ON public.disputes;
CREATE TRIGGER trg_disputes_updated_at
    BEFORE UPDATE ON public.disputes
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();
