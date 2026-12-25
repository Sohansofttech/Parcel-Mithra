-- ============================================================================
-- PARCEL MITHRA — MANUAL FIRST SUPER_ADMIN BOOTSTRAP TEMPLATE
-- ============================================================================
-- DO NOT RUN AUTOMATICALLY. Execute manually ONLY in the Supabase Dashboard
-- SQL Editor after the canonical 35-table migrations have been applied.
--
-- Prerequisites:
--   1. Create the operator's user account FIRST in:
--      Supabase Dashboard -> Authentication -> Users -> Add user / Invite user
--      (with email confirmed and a strong unique password — NEVER hardcode
--      passwords in SQL or source control).
--   2. Replace 'REPLACE_WITH_ADMIN_EMAIL' below with that exact email address.
--   3. Enable the Custom Access Token Hook in:
--      Supabase Dashboard -> Authentication -> Hooks -> Custom Access Token
--      pointing to `public.custom_access_token_hook`.
--
-- Safety:
--   - Refuses to proceed if no matching auth.users account exists.
--   - Never modifies raw_user_meta_data (client-editable).
--   - Updates ONLY authoritative public.user_roles and server-controlled
--     auth.users.raw_app_meta_data.
--   - Writes an append-only audit entry to public.admin_audit_logs.
--   - Idempotent (safe to re-run for the same operator email).
-- ============================================================================

BEGIN;

DO $$
DECLARE
    v_admin_email CONSTANT TEXT := 'REPLACE_WITH_ADMIN_EMAIL';
    v_user_id     UUID;
    v_full_name   TEXT;
BEGIN
    IF v_admin_email = 'REPLACE_WITH_ADMIN_EMAIL' OR btrim(v_admin_email) = '' THEN
        RAISE EXCEPTION 'Replace REPLACE_WITH_ADMIN_EMAIL with the real Supabase Auth user email before executing.';
    END IF;

    SELECT id,
           LEFT(
               COALESCE(
                   NULLIF(btrim(raw_user_meta_data ->> 'full_name'), ''),
                   NULLIF(split_part(email, '@', 1), ''),
                   'Parcel Mithra Admin'
               ),
               150
           )
    INTO v_user_id, v_full_name
    FROM auth.users
    WHERE lower(email) = lower(btrim(v_admin_email))
    LIMIT 1;

    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'No auth.users account found for %. Create the user in Supabase Auth Dashboard first.', v_admin_email;
    END IF;

    -- 1. Ensure profile exists and is ACTIVE
    INSERT INTO public.profiles (id, full_name, email, account_status)
    VALUES (v_user_id, v_full_name, lower(btrim(v_admin_email)), 'ACTIVE'::public.account_status)
    ON CONFLICT (id) DO UPDATE
        SET account_status = 'ACTIVE'::public.account_status,
            email = COALESCE(public.profiles.email, EXCLUDED.email);

    -- 2. Assign authoritative SUPER_ADMIN role in public.user_roles
    INSERT INTO public.user_roles (user_id, role, assigned_by)
    VALUES (v_user_id, 'SUPER_ADMIN'::public.app_role, v_user_id)
    ON CONFLICT (user_id, role) DO NOTHING;

    -- 3. Sync server-controlled auth.users.raw_app_meta_data.role
    --    (so React routes to /super-admin/dashboard immediately on next sign-in)
    UPDATE auth.users
    SET raw_app_meta_data = COALESCE(raw_app_meta_data, '{}'::JSONB)
                            || jsonb_build_object('role', 'SUPER_ADMIN')
    WHERE id = v_user_id;

    -- 4. Record immutable audit entry
    INSERT INTO public.admin_audit_logs (
        admin_user_id,
        action,
        resource_type,
        resource_id,
        reason,
        metadata
    )
    VALUES (
        v_user_id,
        'BOOTSTRAP_SUPER_ADMIN',
        'USER_ROLE',
        v_user_id,
        'Initial manual Super Admin bootstrap via Supabase SQL Editor',
        jsonb_build_object('role', 'SUPER_ADMIN', 'source', 'manual_bootstrap')
    );

    RAISE NOTICE 'Successfully provisioned SUPER_ADMIN for user_id=% (%)', v_user_id, v_admin_email;
END $$;

COMMIT;
