-- ============================================================================
-- PARCEL MITHRA — Migration 013: Admin Audit Logs, System Settings & Idempotency
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.admin_audit_logs (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_user_id       UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    action              VARCHAR(80) NOT NULL,
    resource_type       VARCHAR(60) NOT NULL,
    resource_id         UUID,
    reason              TEXT,
    metadata            JSONB,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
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

DROP TRIGGER IF EXISTS trg_system_settings_updated_at ON public.system_settings;
CREATE TRIGGER trg_system_settings_updated_at
    BEFORE UPDATE ON public.system_settings
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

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
