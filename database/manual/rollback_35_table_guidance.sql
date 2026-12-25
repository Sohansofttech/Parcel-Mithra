-- ============================================================================
-- PARCEL MITHRA — Canonical 35-Table Rollback Guidance (DESTRUCTIVE — COMMENTED)
-- File: database/manual/rollback_35_table_guidance.sql
--
-- WARNING: Permanently deletes all 35 tables and data if uncommented.
--          Always back up or run only on disposable dev/staging databases.
-- ============================================================================

/*
BEGIN;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
DROP FUNCTION IF EXISTS public.custom_access_token_hook(JSONB);

DROP TABLE IF EXISTS public.idempotency_keys;
DROP TABLE IF EXISTS public.system_settings;
DROP TABLE IF EXISTS public.announcements;
DROP TABLE IF EXISTS public.notifications;
DROP TABLE IF EXISTS public.disputes;
DROP TABLE IF EXISTS public.support_messages;
DROP TABLE IF EXISTS public.support_tickets;
DROP TABLE IF EXISTS public.reviews;
DROP TABLE IF EXISTS public.driver_earnings;
DROP TABLE IF EXISTS public.payment_webhook_events;
DROP TABLE IF EXISTS public.payment_refunds;
DROP TABLE IF EXISTS public.payments;
DROP TABLE IF EXISTS public.trip_locations;
DROP TABLE IF EXISTS public.trip_tracking_events;
DROP TABLE IF EXISTS public.dispatch_events;
DROP TABLE IF EXISTS public.driver_assignments;
DROP TABLE IF EXISTS public.fare_breakdowns;
DROP TABLE IF EXISTS public.price_quotes;
DROP TABLE IF EXISTS public.pricing_rules;
DROP TABLE IF EXISTS public.booking_status_history;
DROP TABLE IF EXISTS public.booking_stops;
DROP TABLE IF EXISTS public.bookings;
DROP TABLE IF EXISTS public.service_zone_coverage;
DROP TABLE IF EXISTS public.service_zones;
DROP TABLE IF EXISTS public.vehicle_documents;
DROP TABLE IF EXISTS public.vehicles;
DROP TABLE IF EXISTS public.vehicle_categories;
DROP TABLE IF EXISTS public.driver_verifications;
DROP TABLE IF EXISTS public.driver_documents;
DROP TABLE IF EXISTS public.driver_profiles;
DROP TABLE IF EXISTS public.customer_addresses;
DROP TABLE IF EXISTS public.customer_profiles;
DROP TABLE IF EXISTS public.admin_audit_logs;
DROP TABLE IF EXISTS public.user_roles;
DROP TABLE IF EXISTS public.profiles;

DROP FUNCTION IF EXISTS private.handle_new_auth_user();
DROP FUNCTION IF EXISTS private.sync_notification_read_at();
DROP FUNCTION IF EXISTS private.protect_driver_privileged_fields();
DROP FUNCTION IF EXISTS private.protect_profile_privileged_fields();
DROP FUNCTION IF EXISTS private.is_super_admin();
DROP FUNCTION IF EXISTS private.has_role(public.app_role);
DROP FUNCTION IF EXISTS private.set_updated_at();
DROP SCHEMA IF EXISTS private;

DROP TYPE IF EXISTS public.ticket_priority;
DROP TYPE IF EXISTS public.ticket_status;
DROP TYPE IF EXISTS public.earning_entry_type;
DROP TYPE IF EXISTS public.payment_method;
DROP TYPE IF EXISTS public.payment_status;
DROP TYPE IF EXISTS public.booking_stop_type;
DROP TYPE IF EXISTS public.booking_status;
DROP TYPE IF EXISTS public.driver_document_type;
DROP TYPE IF EXISTS public.driver_availability;
DROP TYPE IF EXISTS public.kyc_status;
DROP TYPE IF EXISTS public.account_status;
DROP TYPE IF EXISTS public.app_role;

COMMIT;
*/
