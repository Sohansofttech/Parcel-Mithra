-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 02/12
-- File: 20261224150002_identity_and_roles.sql
-- Scope: profiles, user_roles, admin_audit_logs (3 tables)
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.profiles (
    id              UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    full_name       VARCHAR(150) NOT NULL CHECK (char_length(btrim(full_name)) >= 1),
    email           VARCHAR(255) UNIQUE,
    phone           VARCHAR(20) UNIQUE,
    avatar_path     TEXT,
    account_status  public.account_status NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.profiles IS 'Core user profile anchored 1:1 to auth.users. account_status and email are server-managed.';
COMMENT ON COLUMN public.profiles.avatar_path IS 'Private storage object path inside profile-avatars bucket.';

CREATE TABLE IF NOT EXISTS public.user_roles (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    role            public.app_role NOT NULL,
    assigned_by     UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_roles_user_role UNIQUE (user_id, role)
);

COMMENT ON TABLE public.user_roles IS 'Authoritative RBAC role mapping. Read by Custom Access Token Hook and private.has_role(). Never client-writable.';

CREATE TABLE IF NOT EXISTS public.admin_audit_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_user_id   UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    action          VARCHAR(80) NOT NULL,
    resource_type   VARCHAR(60) NOT NULL,
    resource_id     UUID,
    reason          TEXT,
    metadata        JSONB,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.admin_audit_logs IS 'Append-only audit trail for privileged SUPER_ADMIN operations.';
