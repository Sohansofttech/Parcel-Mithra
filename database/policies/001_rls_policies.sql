-- ============================================================================
-- Loadline Logistics Platform — Draft Supabase Row Level Security (RLS)
--
-- IMPORTANT:
--   - Review and apply AFTER 001_initial_schema.sql.
--   - Never expose Supabase service-role keys to frontend clients.
--   - Spring Boot enforces business rules and ownership in Java in addition
--     to these database-level guardrails.
-- ============================================================================

-- Helper to inspect trusted server-managed app_metadata role in JWT
CREATE OR REPLACE FUNCTION public.current_app_role()
RETURNS TEXT AS $$
    SELECT UPPER(COALESCE(auth.jwt() -> 'app_metadata' ->> 'role', ''));
$$ LANGUAGE sql STABLE;

-- Enable RLS on all application tables
ALTER TABLE profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE customers ENABLE ROW LEVEL SECURITY;
ALTER TABLE drivers ENABLE ROW LEVEL SECURITY;
ALTER TABLE vehicles ENABLE ROW LEVEL SECURITY;
ALTER TABLE fare_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE bookings ENABLE ROW LEVEL SECURITY;
ALTER TABLE booking_locations ENABLE ROW LEVEL SECURITY;
ALTER TABLE driver_locations ENABLE ROW LEVEL SECURITY;
ALTER TABLE payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE driver_earnings ENABLE ROW LEVEL SECURITY;
ALTER TABLE reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE notifications ENABLE ROW LEVEL SECURITY;

-- profiles: users read/update only their own profile; SUPER_ADMIN reads all
CREATE POLICY profiles_select_own ON profiles
    FOR SELECT USING (auth.uid() = id OR public.current_app_role() = 'SUPER_ADMIN');
CREATE POLICY profiles_update_own ON profiles
    FOR UPDATE USING (auth.uid() = id)
    WITH CHECK (auth.uid() = id AND role = (SELECT role FROM profiles WHERE id = auth.uid()));

-- customers
CREATE POLICY customers_select_own ON customers
    FOR SELECT USING (profile_id = auth.uid() OR public.current_app_role() = 'SUPER_ADMIN');

-- drivers
CREATE POLICY drivers_select_own ON drivers
    FOR SELECT USING (profile_id = auth.uid() OR public.current_app_role() = 'SUPER_ADMIN');

-- vehicles
CREATE POLICY vehicles_select_owner_or_admin ON vehicles
    FOR SELECT USING (
        driver_id IN (SELECT id FROM drivers WHERE profile_id = auth.uid())
        OR public.current_app_role() = 'SUPER_ADMIN'
    );

-- fare_rules: readable by authenticated users for transparency; admin-only writes
CREATE POLICY fare_rules_select_authenticated ON fare_rules
    FOR SELECT USING (auth.role() = 'authenticated' AND is_active = TRUE);

-- bookings: customer owns OR assigned driver OR SUPER_ADMIN
CREATE POLICY bookings_select_participants ON bookings
    FOR SELECT USING (
        customer_id IN (SELECT id FROM customers WHERE profile_id = auth.uid())
        OR driver_id IN (SELECT id FROM drivers WHERE profile_id = auth.uid())
        OR public.current_app_role() = 'SUPER_ADMIN'
    );

-- booking_locations: scoped to booking participants
CREATE POLICY booking_locations_select_participants ON booking_locations
    FOR SELECT USING (
        booking_id IN (
            SELECT id FROM bookings
            WHERE customer_id IN (SELECT id FROM customers WHERE profile_id = auth.uid())
               OR driver_id IN (SELECT id FROM drivers WHERE profile_id = auth.uid())
        )
        OR public.current_app_role() = 'SUPER_ADMIN'
    );

-- driver_locations: driver owns OR customer with active assigned booking OR SUPER_ADMIN
CREATE POLICY driver_locations_select_authorized ON driver_locations
    FOR SELECT USING (
        driver_id IN (SELECT id FROM drivers WHERE profile_id = auth.uid())
        OR booking_id IN (
            SELECT id FROM bookings
            WHERE customer_id IN (SELECT id FROM customers WHERE profile_id = auth.uid())
              AND status IN ('DRIVER_ASSIGNED', 'DRIVER_ARRIVED_PICKUP', 'LOADING', 'IN_TRANSIT', 'ARRIVED_DROP')
        )
        OR public.current_app_role() = 'SUPER_ADMIN'
    );

-- payments: customer owns OR SUPER_ADMIN (all writes come from backend service)
CREATE POLICY payments_select_owner_or_admin ON payments
    FOR SELECT USING (
        customer_id IN (SELECT id FROM customers WHERE profile_id = auth.uid())
        OR public.current_app_role() = 'SUPER_ADMIN'
    );

-- driver_earnings: driver owns OR SUPER_ADMIN
CREATE POLICY driver_earnings_select_owner_or_admin ON driver_earnings
    FOR SELECT USING (
        driver_id IN (SELECT id FROM drivers WHERE profile_id = auth.uid())
        OR public.current_app_role() = 'SUPER_ADMIN'
    );

-- reviews: readable by booking participants or admin
CREATE POLICY reviews_select_participants ON reviews
    FOR SELECT USING (
        customer_id IN (SELECT id FROM customers WHERE profile_id = auth.uid())
        OR driver_id IN (SELECT id FROM drivers WHERE profile_id = auth.uid())
        OR public.current_app_role() = 'SUPER_ADMIN'
    );

-- notifications: recipient only
CREATE POLICY notifications_select_recipient ON notifications
    FOR SELECT USING (recipient_id = auth.uid());
CREATE POLICY notifications_update_read_recipient ON notifications
    FOR UPDATE USING (recipient_id = auth.uid())
    WITH CHECK (recipient_id = auth.uid());
