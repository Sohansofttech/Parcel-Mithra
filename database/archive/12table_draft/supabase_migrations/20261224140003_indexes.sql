-- ============================================================================
-- PARCEL MITHRA — Supabase CLI Migration 3/5
-- File: 20261224140003_indexes.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: REVIEWED — NOT YET EXECUTED ON PRODUCTION
--
-- Scope:
--   - Covering indexes for all non-unique foreign keys (prevents lock/scan issues).
--   - Operational lookup indexes aligned with RLS predicates and Bengaluru dispatch.
-- ============================================================================

-- profiles
CREATE INDEX IF NOT EXISTS idx_profiles_role ON public.profiles(role);
CREATE INDEX IF NOT EXISTS idx_profiles_status ON public.profiles(status);

-- drivers (profile_id already indexed by UNIQUE constraint)
CREATE INDEX IF NOT EXISTS idx_drivers_availability_city
    ON public.drivers(operating_city, availability_status)
    WHERE kyc_status = 'APPROVED';
CREATE INDEX IF NOT EXISTS idx_drivers_kyc_status ON public.drivers(kyc_status);
CREATE INDEX IF NOT EXISTS idx_drivers_kyc_verified_by
    ON public.drivers(kyc_verified_by)
    WHERE kyc_verified_by IS NOT NULL;

-- vehicles
CREATE INDEX IF NOT EXISTS idx_vehicles_driver_id ON public.vehicles(driver_id);
CREATE INDEX IF NOT EXISTS idx_vehicles_category_active ON public.vehicles(category, is_active);

-- fare_rules
CREATE INDEX IF NOT EXISTS idx_fare_rules_lookup
    ON public.fare_rules(city, vehicle_category, is_active);

-- bookings
CREATE INDEX IF NOT EXISTS idx_bookings_customer_created
    ON public.bookings(customer_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_bookings_driver_status
    ON public.bookings(driver_id, status);
CREATE INDEX IF NOT EXISTS idx_bookings_status_city
    ON public.bookings(city, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_bookings_vehicle_id
    ON public.bookings(vehicle_id)
    WHERE vehicle_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_bookings_fare_rule_id
    ON public.bookings(fare_rule_id)
    WHERE fare_rule_id IS NOT NULL;

-- booking_locations
CREATE INDEX IF NOT EXISTS idx_booking_locations_booking_id
    ON public.booking_locations(booking_id);

-- driver_locations
CREATE INDEX IF NOT EXISTS idx_driver_locations_driver_recorded
    ON public.driver_locations(driver_id, recorded_at DESC);
CREATE INDEX IF NOT EXISTS idx_driver_locations_booking_recorded
    ON public.driver_locations(booking_id, recorded_at DESC)
    WHERE booking_id IS NOT NULL;

-- payments
CREATE INDEX IF NOT EXISTS idx_payments_booking_id ON public.payments(booking_id);
CREATE INDEX IF NOT EXISTS idx_payments_customer_status ON public.payments(customer_id, status);

-- driver_earnings
CREATE INDEX IF NOT EXISTS idx_driver_earnings_driver_created
    ON public.driver_earnings(driver_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_driver_earnings_booking_id
    ON public.driver_earnings(booking_id)
    WHERE booking_id IS NOT NULL;

-- reviews (booking_id already indexed by UNIQUE constraint)
CREATE INDEX IF NOT EXISTS idx_reviews_customer_id ON public.reviews(customer_id);
CREATE INDEX IF NOT EXISTS idx_reviews_driver_id ON public.reviews(driver_id, created_at DESC);

-- notifications
CREATE INDEX IF NOT EXISTS idx_notifications_recipient_unread
    ON public.notifications(recipient_id, is_read, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_booking_id
    ON public.notifications(booking_id)
    WHERE booking_id IS NOT NULL;
