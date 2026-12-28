-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 11/12
-- File: 20261224150011_functions_triggers_and_auth_hook.sql
-- Scope:
--   - All internal helpers live in non-exposed `private` schema with
--     explicit `SET search_path = ''`.
--   - `private.has_role(public.app_role)` rejects anonymous Supabase sessions
--     and checks authoritative `public.user_roles` (never `user_metadata`).
--   - `private.protect_profile_privileged_fields()` &
--     `private.protect_driver_privileged_fields()` defend against direct
--     privilege escalation or KYC tampering.
--   - `private.handle_new_auth_user()` provisions `profiles`, `user_roles`
--     (`CUSTOMER`), and `customer_profiles` after Auth signup.
--   - `public.custom_access_token_hook(event JSONB)` injects trusted
--     `app_metadata.role` and `user_role` claims into issued JWTs from
--     `public.user_roles`. Restricted exclusively to `supabase_auth_admin`.
--     Enable in Supabase Dashboard -> Authentication -> Hooks.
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

-- Attach updated_at triggers to every table with an updated_at column
DO $$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'profiles', 'customer_profiles', 'customer_addresses',
        'driver_profiles', 'driver_documents', 'vehicle_categories',
        'vehicles', 'vehicle_documents', 'service_zones',
        'service_zone_coverage', 'bookings', 'booking_stops',
        'pricing_rules', 'fare_breakdowns', 'driver_assignments',
        'payments', 'payment_refunds', 'driver_earnings',
        'reviews', 'support_tickets', 'disputes',
        'notifications', 'announcements', 'system_settings'
    ]
    LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS trg_%I_updated_at ON public.%I', tbl, tbl);
        EXECUTE format(
            'CREATE TRIGGER trg_%I_updated_at BEFORE UPDATE ON public.%I FOR EACH ROW EXECUTE FUNCTION private.set_updated_at()',
            tbl, tbl
        );
    END LOOP;
END $$;

-- 2. Authoritative role lookup against public.user_roles (rejects anonymous sessions)
-- SECURITY DEFINER is justified strictly to read RLS-protected public.user_roles
-- without recursion; locked in non-exposed `private` schema with empty search_path.
CREATE OR REPLACE FUNCTION private.has_role(p_role public.app_role)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
    SELECT CASE
        WHEN auth.uid() IS NULL THEN FALSE
        WHEN COALESCE((auth.jwt() ->> 'is_anonymous')::BOOLEAN, FALSE) THEN FALSE
        ELSE EXISTS (
            SELECT 1
            FROM public.user_roles AS ur
            WHERE ur.user_id = auth.uid()
              AND ur.role = p_role
        )
    END;
$$;

REVOKE ALL ON FUNCTION private.has_role(public.app_role) FROM PUBLIC, anon;
GRANT USAGE ON SCHEMA private TO authenticated;
GRANT EXECUTE ON FUNCTION private.has_role(public.app_role) TO authenticated;

CREATE OR REPLACE FUNCTION private.is_super_admin()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = ''
AS $$
    SELECT private.has_role('SUPER_ADMIN'::public.app_role);
$$;

REVOKE ALL ON FUNCTION private.is_super_admin() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION private.is_super_admin() TO authenticated;

-- 3. Defense-in-depth trigger: protect privileged fields on public.profiles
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
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.protect_profile_privileged_fields() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_profiles_protect_privileged ON public.profiles;
CREATE TRIGGER trg_profiles_protect_privileged
    BEFORE UPDATE ON public.profiles
    FOR EACH ROW EXECUTE FUNCTION private.protect_profile_privileged_fields();

-- 4. Defense-in-depth trigger: protect privileged fields on public.driver_profiles
CREATE OR REPLACE FUNCTION private.protect_driver_privileged_fields()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
    IF current_user IN ('anon', 'authenticated') THEN
        IF NEW.id IS DISTINCT FROM OLD.id OR NEW.user_id IS DISTINCT FROM OLD.user_id THEN
            RAISE EXCEPTION 'Cannot modify driver identity fields' USING ERRCODE = '42501';
        END IF;
        IF NEW.kyc_status IS DISTINCT FROM OLD.kyc_status THEN
            RAISE EXCEPTION 'Cannot modify kyc_status' USING ERRCODE = '42501';
        END IF;
        IF NEW.rating_avg IS DISTINCT FROM OLD.rating_avg
           OR NEW.completed_trips_count IS DISTINCT FROM OLD.completed_trips_count
           OR NEW.is_active IS DISTINCT FROM OLD.is_active THEN
            RAISE EXCEPTION 'Cannot modify server-managed driver fields' USING ERRCODE = '42501';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.protect_driver_privileged_fields() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_driver_profiles_protect_privileged ON public.driver_profiles;
CREATE TRIGGER trg_driver_profiles_protect_privileged
    BEFORE UPDATE ON public.driver_profiles
    FOR EACH ROW EXECUTE FUNCTION private.protect_driver_privileged_fields();

-- 5. Keep notifications.read_at consistent with is_read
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

-- 6. Safe automatic provisioning on Supabase Auth registration
-- ALWAYS assigns CUSTOMER role; ignores any role supplied in raw_user_meta_data.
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

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION private.handle_new_auth_user();

-- 7. Supabase Custom Access Token Hook (single source of truth from public.user_roles)
-- Injects the highest-privilege assigned role into BOTH `claims.app_metadata.role`
-- and `claims.user_role` so React (app_metadata.role) and Spring Boot JWT validation
-- always agree. If the user has NO role in `public.user_roles`, stale role claims
-- are explicitly removed while all unrelated claims are preserved.
-- Strictly callable by `supabase_auth_admin` only.
-- SECURITY DEFINER runs as function owner (bypassing RLS on public.user_roles), so
-- no direct SELECT grant on public.user_roles is needed for supabase_auth_admin.
CREATE OR REPLACE FUNCTION public.custom_access_token_hook(event JSONB)
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_user_id  UUID;
    v_role     TEXT;
    v_claims   JSONB;
    v_app_meta JSONB;
BEGIN
    v_user_id := NULLIF(event ->> 'user_id', '')::UUID;
    v_claims := COALESCE(event -> 'claims', '{}'::JSONB);

    SELECT ur.role::TEXT
    INTO v_role
    FROM public.user_roles AS ur
    WHERE ur.user_id = v_user_id
    ORDER BY CASE ur.role
        WHEN 'SUPER_ADMIN'::public.app_role THEN 1
        WHEN 'DRIVER'::public.app_role THEN 2
        WHEN 'CUSTOMER'::public.app_role THEN 3
        ELSE 99
    END
    LIMIT 1;

    IF v_role IS NOT NULL THEN
        v_app_meta := COALESCE(v_claims -> 'app_metadata', '{}'::JSONB);
        v_app_meta := jsonb_set(v_app_meta, '{role}', to_jsonb(v_role), TRUE);
        v_claims := jsonb_set(v_claims, '{app_metadata}', v_app_meta, TRUE);
        v_claims := jsonb_set(v_claims, '{user_role}', to_jsonb(v_role), TRUE);
    ELSE
        v_claims := v_claims - 'user_role';
        IF jsonb_typeof(v_claims -> 'app_metadata') = 'object' THEN
            v_app_meta := (v_claims -> 'app_metadata') - 'role';
            v_claims := jsonb_set(v_claims, '{app_metadata}', v_app_meta, TRUE);
        END IF;
    END IF;

    RETURN jsonb_set(event, '{claims}', v_claims, TRUE);
END;
$$;

REVOKE ALL ON FUNCTION public.custom_access_token_hook(JSONB) FROM PUBLIC, anon, authenticated;
GRANT USAGE ON SCHEMA public TO supabase_auth_admin;
GRANT EXECUTE ON FUNCTION public.custom_access_token_hook(JSONB) TO supabase_auth_admin;
