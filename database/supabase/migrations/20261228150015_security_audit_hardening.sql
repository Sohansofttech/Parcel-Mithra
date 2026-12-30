-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 15 (PROPOSED AUDIT HARDENING)
-- File: 20261228150015_security_audit_hardening.sql
-- Status: LOCAL PROPOSED MIGRATION — DO NOT APPLY WITHOUT TEAM APPROVAL
-- Scope:
--   1. Port driver_assignments concurrency unique indexes from 018 into canonical track.
--   2. Protect public.profiles.phone from direct client PostgREST mutation.
--   3. Add missing FK-covering index on public.price_quotes(service_zone_id).
-- ============================================================================

-- 1. Port driver_assignments concurrency constraints into canonical Supabase track
CREATE UNIQUE INDEX IF NOT EXISTS idx_driver_assignments_active_on_booking
    ON public.driver_assignments (booking_id)
    WHERE assignment_status IN ('OFFERED', 'ACCEPTED');

CREATE UNIQUE INDEX IF NOT EXISTS idx_driver_assignments_active_on_driver
    ON public.driver_assignments (driver_id)
    WHERE assignment_status IN ('OFFERED', 'ACCEPTED');

CREATE INDEX IF NOT EXISTS idx_driver_assignments_expires_at
    ON public.driver_assignments (expires_at)
    WHERE expires_at IS NOT NULL;

-- 2. Protect public.profiles.phone from direct authenticated PostgREST UPDATE
REVOKE UPDATE (phone) ON public.profiles FROM authenticated;

CREATE OR REPLACE FUNCTION private.protect_profile_privileged_fields()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
    IF current_user IN ('anon', 'authenticated') THEN
        IF NEW.id IS DISTINCT FROM OLD.id THEN
            RAISE EXCEPTION 'Cannot modify profile id' USING ERRCODE = '42501';
        END IF;
        IF NEW.account_status IS DISTINCT FROM OLD.account_status THEN
            RAISE EXCEPTION 'Cannot modify account_status' USING ERRCODE = '42501';
        END IF;
        IF NEW.email IS DISTINCT FROM OLD.email THEN
            RAISE EXCEPTION 'Email must be updated via Supabase Auth' USING ERRCODE = '42501';
        END IF;
        IF NEW.phone IS DISTINCT FROM OLD.phone THEN
            RAISE EXCEPTION 'Phone number must be updated via Supabase Auth' USING ERRCODE = '42501';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.protect_profile_privileged_fields() FROM PUBLIC, anon, authenticated;

-- 3. Add missing FK-covering index on price_quotes(service_zone_id)
CREATE INDEX IF NOT EXISTS idx_price_quotes_service_zone
    ON public.price_quotes (service_zone_id)
    WHERE service_zone_id IS NOT NULL;
