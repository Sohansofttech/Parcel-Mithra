-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 14
-- File: 20261228150014_mobile_otp_authentication.sql
-- Scope:
--   - Phone E.164 normalization helper.
--   - Update private.handle_new_auth_user() to normalize phone from auth.users.
--   - Backend-only public.otp_challenges table (RLS enabled, zero client grants).
-- ============================================================================

CREATE OR REPLACE FUNCTION private.normalize_phone_e164(p_phone TEXT)
RETURNS TEXT
LANGUAGE plpgsql
IMMUTABLE
SET search_path = ''
AS $$
DECLARE
    v_cleaned TEXT;
    v_digits  TEXT;
BEGIN
    IF p_phone IS NULL OR BTRIM(p_phone) = '' THEN
        RETURN NULL;
    END IF;

    v_cleaned := regexp_replace(BTRIM(p_phone), '[\s\-\(\)]', '', 'g');
    v_digits := regexp_replace(v_cleaned, '\D', '', 'g');

    IF v_digits ~ '^[6-9][0-9]{9}$' AND v_cleaned NOT LIKE '+%' THEN
        RETURN '+91' || v_digits;
    END IF;

    IF v_digits ~ '^91[6-9][0-9]{9}$' THEN
        RETURN '+' || v_digits;
    END IF;

    IF v_digits ~ '^[1-9][0-9]{7,14}$' THEN
        RETURN '+' || v_digits;
    END IF;

    RETURN LEFT(v_cleaned, 20);
END;
$$;

REVOKE ALL ON FUNCTION private.normalize_phone_e164(TEXT) FROM PUBLIC, anon, authenticated;

DO $$
DECLARE
    r RECORD;
    v_norm TEXT;
BEGIN
    FOR r IN
        SELECT id, phone
        FROM public.profiles
        WHERE phone IS NOT NULL
    LOOP
        v_norm := private.normalize_phone_e164(r.phone);
        IF v_norm IS NOT NULL AND v_norm <> r.phone THEN
            IF NOT EXISTS (
                SELECT 1 FROM public.profiles p2 WHERE p2.phone = v_norm AND p2.id <> r.id
            ) THEN
                UPDATE public.profiles SET phone = v_norm WHERE id = r.id;
            END IF;
        END IF;
    END LOOP;
END $$;

CREATE OR REPLACE FUNCTION private.handle_new_auth_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_full_name TEXT;
    v_phone     TEXT;
BEGIN
    IF NEW.id IS NULL THEN
        RAISE EXCEPTION 'auth.users id cannot be null';
    END IF;

    v_full_name := LEFT(
        COALESCE(
            NULLIF(BTRIM(NEW.raw_user_meta_data ->> 'full_name'), ''),
            NULLIF(SPLIT_PART(COALESCE(NEW.email, ''), '@', 1), ''),
            'Parcel Mithra User'
        ),
        150
    );
    v_phone := LEFT(private.normalize_phone_e164(NEW.phone), 20);

    INSERT INTO public.profiles (id, full_name, email, phone, account_status)
    VALUES (NEW.id, v_full_name, NEW.email, v_phone, 'ACTIVE'::public.account_status)
    ON CONFLICT (id) DO NOTHING;

    INSERT INTO public.user_roles (user_id, role)
    VALUES (NEW.id, 'CUSTOMER'::public.app_role)
    ON CONFLICT (user_id, role) DO NOTHING;

    INSERT INTO public.customer_profiles (user_id, default_city)
    VALUES (NEW.id, 'Bengaluru')
    ON CONFLICT (user_id) DO NOTHING;

    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.handle_new_auth_user() FROM PUBLIC, anon, authenticated;

CREATE TABLE IF NOT EXISTS public.otp_challenges (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone           VARCHAR(20) NOT NULL,
    purpose         VARCHAR(20) NOT NULL CHECK (purpose IN ('LOGIN', 'REGISTER')),
    otp_hash        VARCHAR(128),
    attempt_count   INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    max_attempts    INTEGER NOT NULL DEFAULT 5 CHECK (max_attempts > 0),
    resend_count    INTEGER NOT NULL DEFAULT 0 CHECK (resend_count >= 0),
    last_sent_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at      TIMESTAMPTZ NOT NULL,
    verified_at     TIMESTAMPTZ,
    request_ip      VARCHAR(64),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_otp_challenges_phone_purpose_created
    ON public.otp_challenges (phone, purpose, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_otp_challenges_expires_at
    ON public.otp_challenges (expires_at);

DROP TRIGGER IF EXISTS trg_otp_challenges_updated_at ON public.otp_challenges;
CREATE TRIGGER trg_otp_challenges_updated_at
    BEFORE UPDATE ON public.otp_challenges
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

ALTER TABLE public.otp_challenges ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE public.otp_challenges FROM PUBLIC, anon, authenticated;
