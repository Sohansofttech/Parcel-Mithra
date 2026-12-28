-- ============================================================================
-- PARCEL MITHRA — Supabase CLI Migration 4/5
-- File: 20261224140004_functions_and_triggers.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: REVIEWED — NOT YET EXECUTED ON PRODUCTION
--
-- Scope:
--   - All helper functions live in non-exposed `private` schema.
--   - Every function explicitly sets `search_path = ''` to prevent hijacking.
--   - `current_app_role()` and `is_super_admin()` use SECURITY INVOKER and
--     inspect ONLY server-managed `auth.jwt() -> 'app_metadata' ->> 'role'`
--     (NEVER user-editable `user_metadata`).
--   - `protect_profile_privileged_fields()` blocks client modification of
--     `id`, `role`, `status`, and `email` (defense in depth alongside grants).
--   - `handle_new_auth_user()` safely provisions `profiles` + `customers`
--     after Supabase Auth registration with hardcoded `role = 'CUSTOMER'`.
-- ============================================================================

-- 1. Shared updated_at trigger function
CREATE OR REPLACE FUNCTION private.set_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.set_updated_at() FROM PUBLIC, anon, authenticated;

-- Attach updated_at triggers to all 12 tables
DROP TRIGGER IF EXISTS trg_profiles_updated_at ON public.profiles;
CREATE TRIGGER trg_profiles_updated_at
    BEFORE UPDATE ON public.profiles
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_customers_updated_at ON public.customers;
CREATE TRIGGER trg_customers_updated_at
    BEFORE UPDATE ON public.customers
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_drivers_updated_at ON public.drivers;
CREATE TRIGGER trg_drivers_updated_at
    BEFORE UPDATE ON public.drivers
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_vehicles_updated_at ON public.vehicles;
CREATE TRIGGER trg_vehicles_updated_at
    BEFORE UPDATE ON public.vehicles
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_fare_rules_updated_at ON public.fare_rules;
CREATE TRIGGER trg_fare_rules_updated_at
    BEFORE UPDATE ON public.fare_rules
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_bookings_updated_at ON public.bookings;
CREATE TRIGGER trg_bookings_updated_at
    BEFORE UPDATE ON public.bookings
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_booking_locations_updated_at ON public.booking_locations;
CREATE TRIGGER trg_booking_locations_updated_at
    BEFORE UPDATE ON public.booking_locations
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_driver_locations_updated_at ON public.driver_locations;
CREATE TRIGGER trg_driver_locations_updated_at
    BEFORE UPDATE ON public.driver_locations
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_payments_updated_at ON public.payments;
CREATE TRIGGER trg_payments_updated_at
    BEFORE UPDATE ON public.payments
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_driver_earnings_updated_at ON public.driver_earnings;
CREATE TRIGGER trg_driver_earnings_updated_at
    BEFORE UPDATE ON public.driver_earnings
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_reviews_updated_at ON public.reviews;
CREATE TRIGGER trg_reviews_updated_at
    BEFORE UPDATE ON public.reviews
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

DROP TRIGGER IF EXISTS trg_notifications_updated_at ON public.notifications;
CREATE TRIGGER trg_notifications_updated_at
    BEFORE UPDATE ON public.notifications
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

-- 2. Trusted server-managed app_metadata role helper (SECURITY INVOKER)
-- Never inspects mutable `user_metadata`. Rejects anonymous Supabase sessions.
CREATE OR REPLACE FUNCTION private.current_app_role()
RETURNS TEXT
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = ''
AS $$
    SELECT CASE
        WHEN COALESCE((auth.jwt() ->> 'is_anonymous')::BOOLEAN, FALSE) THEN ''
        ELSE UPPER(COALESCE(auth.jwt() -> 'app_metadata' ->> 'role', ''))
    END;
$$;

REVOKE ALL ON FUNCTION private.current_app_role() FROM PUBLIC, anon;
GRANT USAGE ON SCHEMA private TO authenticated;
GRANT EXECUTE ON FUNCTION private.current_app_role() TO authenticated;

CREATE OR REPLACE FUNCTION private.is_super_admin()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = ''
AS $$
    SELECT private.current_app_role() = 'SUPER_ADMIN';
$$;

REVOKE ALL ON FUNCTION private.is_super_admin() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION private.is_super_admin() TO authenticated;

-- 3. Defense-in-depth guard: prevent direct client mutation of privileged profile fields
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
        IF NEW.role IS DISTINCT FROM OLD.role THEN
            RAISE EXCEPTION 'Cannot modify profile role' USING ERRCODE = '42501';
        END IF;
        IF NEW.status IS DISTINCT FROM OLD.status THEN
            RAISE EXCEPTION 'Cannot modify profile status' USING ERRCODE = '42501';
        END IF;
        IF NEW.email IS DISTINCT FROM OLD.email THEN
            RAISE EXCEPTION 'Email must be updated via Supabase Auth' USING ERRCODE = '42501';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.protect_profile_privileged_fields() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_profiles_protect_privileged ON public.profiles;
CREATE TRIGGER trg_profiles_protect_privileged
    BEFORE UPDATE ON public.profiles
    FOR EACH ROW EXECUTE FUNCTION private.protect_profile_privileged_fields();

-- 4. Keep notifications.read_at consistent with is_read transitions
CREATE OR REPLACE FUNCTION private.sync_notification_read_at()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
    IF NEW.is_read = TRUE AND OLD.is_read = FALSE THEN
        NEW.read_at := COALESCE(NEW.read_at, NOW());
    ELSIF NEW.is_read = FALSE THEN
        NEW.read_at := NULL;
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.sync_notification_read_at() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_notifications_sync_read_at ON public.notifications;
CREATE TRIGGER trg_notifications_sync_read_at
    BEFORE UPDATE ON public.notifications
    FOR EACH ROW EXECUTE FUNCTION private.sync_notification_read_at();

-- 5. Safe automatic provisioning after Supabase Auth user registration
-- Uses SECURITY DEFINER strictly because auth.users trigger runs under supabase_auth_admin
-- and must insert into RLS-protected public.profiles / public.customers.
-- ALWAYS hardcodes role = 'CUSTOMER'; ignores any role supplied in raw_user_meta_data.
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
    v_phone := LEFT(NULLIF(BTRIM(COALESCE(NEW.phone, '')), ''), 20);

    INSERT INTO public.profiles (id, role, full_name, email, phone_e164, status)
    VALUES (
        NEW.id,
        'CUSTOMER'::public.user_role,
        v_full_name,
        NEW.email,
        v_phone,
        'ACTIVE'::public.account_status
    )
    ON CONFLICT (id) DO NOTHING;

    INSERT INTO public.customers (profile_id, default_city)
    VALUES (NEW.id, 'Bengaluru')
    ON CONFLICT (profile_id) DO NOTHING;

    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.handle_new_auth_user() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION private.handle_new_auth_user();
