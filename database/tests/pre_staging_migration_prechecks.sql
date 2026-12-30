-- ============================================================================
-- PARCEL MITHRA — Read-Only Pre-Staging Migration Checks
-- Target: Supabase PostgreSQL 17 (Project ref: nhhfccgxdngwkgklyfhh)
-- Safety: STRICTLY READ-ONLY (SELECT queries only; zero DDL or DML mutations)
-- ============================================================================

-- 1. Check for duplicate active driver assignments per booking (blocks idx_driver_assignments_active_on_booking)
SELECT booking_id, COUNT(*) AS active_count
FROM public.driver_assignments
WHERE assignment_status IN ('OFFERED', 'ACCEPTED')
GROUP BY booking_id
HAVING COUNT(*) > 1;

-- 2. Check for duplicate active driver assignments per driver (blocks idx_driver_assignments_active_on_driver)
SELECT driver_id, COUNT(*) AS active_count
FROM public.driver_assignments
WHERE assignment_status IN ('OFFERED', 'ACCEPTED')
GROUP BY driver_id
HAVING COUNT(*) > 1;

-- 3. Check existing triggers on auth.users and public.profiles for conflicts
SELECT event_object_schema, event_object_table, trigger_name, action_statement
FROM information_schema.triggers
WHERE (event_object_schema = 'auth' AND event_object_table = 'users')
   OR (event_object_schema = 'public' AND event_object_table = 'profiles')
ORDER BY event_object_schema, event_object_table, trigger_name;

-- 4. Check for legacy/conflicting functions in public vs private schemas
SELECT n.nspname AS schema_name,
       p.proname AS function_name,
       p.prosecdef AS is_security_definer,
       p.proconfig AS function_config
FROM pg_proc p
JOIN pg_namespace n ON n.oid = p.pronamespace
WHERE n.nspname IN ('public', 'private')
  AND p.proname IN (
      'handle_new_auth_user',
      'has_role',
      'is_super_admin',
      'protect_profile_privileged_fields',
      'custom_access_token_hook',
      'normalize_phone_e164'
  )
ORDER BY n.nspname, p.proname;

-- 5. Check required core tables and RLS status
SELECT schemaname, tablename, rowsecurity AS rls_enabled
FROM pg_tables
WHERE schemaname = 'public'
  AND tablename IN (
      'profiles', 'user_roles', 'customer_profiles', 'driver_profiles',
      'bookings', 'price_quotes', 'fare_breakdowns', 'driver_assignments',
      'payments', 'payment_refunds', 'payment_webhook_events', 'driver_earnings',
      'otp_challenges'
  )
ORDER BY tablename;

-- 6. Check existing indexes and constraints on driver_assignments, bookings, price_quotes
SELECT tablename, indexname, indexdef
FROM pg_indexes
WHERE schemaname = 'public'
  AND tablename IN ('driver_assignments', 'bookings', 'price_quotes', 'otp_challenges')
ORDER BY tablename, indexname;

SELECT conname, contype, conrelid::regclass AS table_name
FROM pg_constraint
WHERE conrelid IN (to_regclass('public.bookings'), to_regclass('public.profiles'))
  AND conrelid IS NOT NULL
  AND contype IN ('u', 'f', 'p')
ORDER BY table_name, conname;

-- 7. Check existing column-level UPDATE grants on public.profiles (verify phone privilege)
SELECT grantee, table_schema, table_name, column_name, privilege_type
FROM information_schema.column_privileges
WHERE table_schema = 'public'
  AND table_name = 'profiles'
  AND grantee IN ('anon', 'authenticated', 'PUBLIC')
ORDER BY grantee, privilege_type, column_name;

-- 8. Check for E.164 phone normalization collisions in public.profiles before migration 14 runs
WITH normalized_phones AS (
    SELECT id,
           phone AS raw_phone,
           CASE
               WHEN regexp_replace(regexp_replace(BTRIM(phone), '[\s\-\(\)]', '', 'g'), '\D', '', 'g') ~ '^[6-9][0-9]{9}$'
                    AND regexp_replace(BTRIM(phone), '[\s\-\(\)]', '', 'g') NOT LIKE '+%'
                   THEN '+91' || regexp_replace(regexp_replace(BTRIM(phone), '[\s\-\(\)]', '', 'g'), '\D', '', 'g')
               WHEN regexp_replace(regexp_replace(BTRIM(phone), '[\s\-\(\)]', '', 'g'), '\D', '', 'g') ~ '^91[6-9][0-9]{9}$'
                   THEN '+' || regexp_replace(regexp_replace(BTRIM(phone), '[\s\-\(\)]', '', 'g'), '\D', '', 'g')
               WHEN regexp_replace(regexp_replace(BTRIM(phone), '[\s\-\(\)]', '', 'g'), '\D', '', 'g') ~ '^[1-9][0-9]{7,14}$'
                   THEN '+' || regexp_replace(regexp_replace(BTRIM(phone), '[\s\-\(\)]', '', 'g'), '\D', '', 'g')
               ELSE LEFT(regexp_replace(BTRIM(phone), '[\s\-\(\)]', '', 'g'), 20)
           END AS normalized_phone
    FROM public.profiles
    WHERE phone IS NOT NULL AND BTRIM(phone) <> ''
)
SELECT normalized_phone,
       COUNT(*) AS profile_count,
       ARRAY_AGG(id ORDER BY id) AS profile_ids,
       ARRAY_AGG(raw_phone ORDER BY id) AS raw_phones
FROM normalized_phones
GROUP BY normalized_phone
HAVING COUNT(*) > 1;

-- 9. Check Supabase migration history table presence (for detecting partial/legacy migration runs)
SELECT schemaname, tablename
FROM pg_tables
WHERE schemaname = 'supabase_migrations'
  AND tablename = 'schema_migrations';
