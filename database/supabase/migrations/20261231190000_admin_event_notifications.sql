-- ============================================================================
-- PARCEL MITHRA — Additive Migration: Operational Events & Admin Notification Centre
-- File: 20261231190000_admin_event_notifications.sql
-- Status: REVIEWED DRAFT — DO NOT APPLY AUTOMATICALLY WITHOUT TEAM APPROVAL
--
-- Prerequisites:
--   1. Core schema: 20261224150001 through 20261224150012
--      (requires public.notifications, public.profiles, public.bookings,
--       public.user_roles, private.set_updated_at(), private.is_super_admin()).
--   2. Existing draft migrations (20261228130001, 20261228150014,
--      20261229150015, 20261231170000) are independent of this file, though
--      applying chronologically in supabase/migrations/ order is recommended.
--
-- Scope (purely additive, idempotent, zero Super Admin auth/role changes):
--   1. Extend public.notifications with event_key, resource_type, resource_id,
--      severity, and action_url for idempotency, filtering, and deep-linking.
--   2. Add partial unique index (recipient_id, event_key) to prevent duplicate
--      notifications for the same business event.
--   3. Add covering indexes for category filtering and unread badge counts.
--   4. Create public.operational_events durable outbox table for event history,
--      delivery tracking, and retry of failed notification fan-out.
--   5. Enable RLS and strict least-privilege grants (Super Admin read-only).
--
-- Rollback instructions (manual, isolated/staging only — drops new data):
--   DROP TABLE IF EXISTS public.operational_events;
--   DROP INDEX IF EXISTS public.uq_notifications_recipient_event_key;
--   DROP INDEX IF EXISTS public.idx_notifications_recipient_category_created;
--   DROP INDEX IF EXISTS public.idx_notifications_recipient_unread_partial;
--   ALTER TABLE public.notifications
--       DROP CONSTRAINT IF EXISTS chk_notifications_severity,
--       DROP COLUMN IF EXISTS event_key,
--       DROP COLUMN IF EXISTS resource_type,
--       DROP COLUMN IF EXISTS resource_id,
--       DROP COLUMN IF EXISTS severity,
--       DROP COLUMN IF EXISTS action_url;
-- ============================================================================

-- 1. Extend public.notifications with structured event metadata
ALTER TABLE public.notifications
    ADD COLUMN IF NOT EXISTS event_key     VARCHAR(160),
    ADD COLUMN IF NOT EXISTS resource_type VARCHAR(40),
    ADD COLUMN IF NOT EXISTS resource_id   UUID,
    ADD COLUMN IF NOT EXISTS severity      VARCHAR(16) NOT NULL DEFAULT 'INFO',
    ADD COLUMN IF NOT EXISTS action_url    VARCHAR(255);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conrelid = 'public.notifications'::regclass
          AND conname = 'chk_notifications_severity'
    ) THEN
        ALTER TABLE public.notifications
            ADD CONSTRAINT chk_notifications_severity
            CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL'));
    END IF;
END $$;

-- Idempotency guarantee: never insert duplicate notifications for the same event & recipient
CREATE UNIQUE INDEX IF NOT EXISTS uq_notifications_recipient_event_key
    ON public.notifications (recipient_id, event_key)
    WHERE event_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_notifications_recipient_category_created
    ON public.notifications (recipient_id, category, created_at DESC);

-- Distinct name to avoid colliding with idx_notifications_recipient_unread from migration 10
CREATE INDEX IF NOT EXISTS idx_notifications_recipient_unread_partial
    ON public.notifications (recipient_id, created_at DESC)
    WHERE is_read = FALSE;

-- 2. Durable operational event outbox for audit, idempotency, and retryable fan-out
CREATE TABLE IF NOT EXISTS public.operational_events (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_key          VARCHAR(160) NOT NULL UNIQUE,
    event_type         VARCHAR(80) NOT NULL,
    category           VARCHAR(40) NOT NULL
                       CHECK (category IN (
                           'BOOKINGS', 'CUSTOMERS', 'DRIVERS', 'KYC', 'VEHICLES',
                           'PAYMENTS', 'COD', 'PAYOUTS', 'SUPPORT', 'SYSTEM_ALERTS'
                       )),
    severity           VARCHAR(16) NOT NULL DEFAULT 'INFO'
                       CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL')),
    actor_user_id      UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    actor_role         VARCHAR(32),
    booking_id         UUID REFERENCES public.bookings(id) ON DELETE SET NULL,
    resource_type      VARCHAR(40),
    resource_id        UUID,
    title              VARCHAR(160) NOT NULL,
    description        TEXT NOT NULL,
    action_url         VARCHAR(255),
    metadata           JSONB NOT NULL DEFAULT '{}'::JSONB,
    delivery_status    VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                       CHECK (delivery_status IN ('PENDING', 'DELIVERED', 'FAILED')),
    delivery_attempts  INTEGER NOT NULL DEFAULT 0 CHECK (delivery_attempts >= 0),
    last_error         TEXT,
    delivered_at       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_operational_events_delivery_status
    ON public.operational_events (delivery_status, created_at ASC)
    WHERE delivery_status IN ('PENDING', 'FAILED');

CREATE INDEX IF NOT EXISTS idx_operational_events_category_created
    ON public.operational_events (category, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_operational_events_resource
    ON public.operational_events (resource_type, resource_id)
    WHERE resource_type IS NOT NULL AND resource_id IS NOT NULL;

DROP TRIGGER IF EXISTS trg_operational_events_updated_at ON public.operational_events;
CREATE TRIGGER trg_operational_events_updated_at
    BEFORE UPDATE ON public.operational_events
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

-- 3. Strict least-privilege grants & RLS (backend writes via JDBC; Super Admin read-only)
REVOKE ALL ON TABLE public.operational_events FROM PUBLIC, anon, authenticated;
GRANT SELECT ON TABLE public.operational_events TO authenticated;

ALTER TABLE public.operational_events ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS operational_events_select_admin ON public.operational_events;
CREATE POLICY operational_events_select_admin ON public.operational_events
    FOR SELECT TO authenticated
    USING ((SELECT private.is_super_admin()));
