-- ============================================================================
-- PARCEL MITHRA — Rollback Guidance (DESTRUCTIVE — COMMENTED OUT BY DEFAULT)
-- File: database/manual/rollback_guidance.sql
--
-- WARNING:
--   - Running the statements below will PERMANENTLY DELETE tables and data.
--   - Only run in a disposable development/staging database or AFTER taking a
--     verified backup in Supabase Dashboard -> Database -> Backups.
--   - Every statement is intentionally commented out for safety.
-- ============================================================================

/*
BEGIN;

-- 1. Remove auth.users signup trigger first
DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;

-- 2. Drop tables in reverse foreign-key dependency order
--    (policies and table triggers drop automatically with each table)
DROP TABLE IF EXISTS public.notifications;
DROP TABLE IF EXISTS public.reviews;
DROP TABLE IF EXISTS public.driver_earnings;
DROP TABLE IF EXISTS public.payments;
DROP TABLE IF EXISTS public.driver_locations;
DROP TABLE IF EXISTS public.booking_locations;
DROP TABLE IF EXISTS public.bookings;
DROP TABLE IF EXISTS public.fare_rules;
DROP TABLE IF EXISTS public.vehicles;
DROP TABLE IF EXISTS public.drivers;
DROP TABLE IF EXISTS public.customers;
DROP TABLE IF EXISTS public.profiles;

-- 3. Drop private helper functions and schema
DROP FUNCTION IF EXISTS private.handle_new_auth_user();
DROP FUNCTION IF EXISTS private.sync_notification_read_at();
DROP FUNCTION IF EXISTS private.protect_profile_privileged_fields();
DROP FUNCTION IF EXISTS private.is_super_admin();
DROP FUNCTION IF EXISTS private.current_app_role();
DROP FUNCTION IF EXISTS private.set_updated_at();
DROP SCHEMA IF EXISTS private;

-- 4. Drop domain enum types
DROP TYPE IF EXISTS public.notification_channel;
DROP TYPE IF EXISTS public.earning_entry_type;
DROP TYPE IF EXISTS public.payment_method;
DROP TYPE IF EXISTS public.payment_status;
DROP TYPE IF EXISTS public.booking_status;
DROP TYPE IF EXISTS public.location_stop_type;
DROP TYPE IF EXISTS public.vehicle_category;
DROP TYPE IF EXISTS public.driver_availability;
DROP TYPE IF EXISTS public.kyc_status;
DROP TYPE IF EXISTS public.account_status;
DROP TYPE IF EXISTS public.user_role;

-- 5. Keep pgcrypto extension installed (Supabase may rely on it internally).

COMMIT;
*/
