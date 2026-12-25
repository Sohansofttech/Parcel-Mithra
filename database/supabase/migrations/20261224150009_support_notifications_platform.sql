-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 09/12
-- File: 20261224150009_support_notifications_platform.sql
-- Scope: support_tickets, support_messages, disputes, notifications,
--        announcements, system_settings, idempotency_keys (7 tables)
-- ============================================================================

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

-- channel kept as VARCHAR(20)+CHECK for direct compatibility with PostgresAdminQueryService.java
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

CREATE TABLE IF NOT EXISTS public.system_settings (
    setting_key         VARCHAR(100) PRIMARY KEY,
    setting_value       JSONB NOT NULL,
    description         TEXT,
    is_public           BOOLEAN NOT NULL DEFAULT FALSE,
    updated_by          UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Backend-only request idempotency table (never exposed to browser clients)
CREATE TABLE IF NOT EXISTS public.idempotency_keys (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    idempotency_key     VARCHAR(120) NOT NULL UNIQUE,
    user_id             UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    request_path        VARCHAR(200) NOT NULL,
    request_hash        VARCHAR(128) NOT NULL,
    response_status     INTEGER,
    response_body       JSONB,
    expires_at          TIMESTAMPTZ NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
