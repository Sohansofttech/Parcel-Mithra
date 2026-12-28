-- ============================================================================
-- PARCEL MITHRA — Supabase CLI Migration 5/5
-- File: 20261224140005_rls_and_grants.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: REVIEWED — NOT YET EXECUTED ON PRODUCTION
--
-- Security Design:
--   - Explicit least-privilege REVOKE/GRANT baseline (no anon access to tables).
--   - RLS enabled on ALL 12 application tables.
--   - Zero deprecated `auth.role()` calls (uses `TO authenticated`).
--   - Zero `USING (true)` policies on application data.
--   - Zero recursive subqueries on `public.profiles` (FIXED).
--   - All `auth.uid()` calls wrapped in `(SELECT auth.uid())` for InitPlan perf.
--   - Every UPDATE policy specifies both USING and WITH CHECK.
--   - `private.is_super_admin()` reads trusted `app_metadata.role` ONLY.
--   - `payments`, `driver_earnings`, `fare_rules`, `bookings`, `booking_locations`,
--     `driver_locations`, and `vehicles` are backend-write-only (Spring Boot JDBC
--     or server-side service_role).
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Least-privilege table and column grants
-- ----------------------------------------------------------------------------
REVOKE ALL ON TABLE
    public.profiles,
    public.customers,
    public.drivers,
    public.vehicles,
    public.fare_rules,
    public.bookings,
    public.booking_locations,
    public.driver_locations,
    public.payments,
    public.driver_earnings,
    public.reviews,
    public.notifications
FROM PUBLIC, anon, authenticated;

-- Authenticated read access (row visibility strictly enforced by RLS below)
GRANT SELECT ON TABLE
    public.profiles,
    public.customers,
    public.drivers,
    public.vehicles,
    public.fare_rules,
    public.bookings,
    public.booking_locations,
    public.driver_locations,
    public.payments,
    public.driver_earnings,
    public.reviews,
    public.notifications
TO authenticated;

-- Column-level UPDATE grants (prevents modifying role, status, kyc_status, ratings, etc.)
GRANT UPDATE (full_name, phone_e164, avatar_url) ON public.profiles TO authenticated;
GRANT UPDATE (company_name, gst_number, billing_address, default_city) ON public.customers TO authenticated;
GRANT UPDATE (availability_status) ON public.drivers TO authenticated;
GRANT UPDATE (is_read, read_at) ON public.notifications TO authenticated;

-- Customer may insert a single review for their own COMPLETED booking
GRANT INSERT (booking_id, customer_id, driver_id, rating, comment) ON public.reviews TO authenticated;

-- ----------------------------------------------------------------------------
-- 2. Enable RLS on every application table
-- ----------------------------------------------------------------------------
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.customers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.drivers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vehicles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.fare_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bookings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.booking_locations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_locations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_earnings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;

-- ----------------------------------------------------------------------------
-- 3. Drop legacy policy names if re-run over an earlier draft
-- ----------------------------------------------------------------------------
DROP POLICY IF EXISTS profiles_select_own ON public.profiles;
DROP POLICY IF EXISTS profiles_update_own ON public.profiles;
DROP POLICY IF EXISTS customers_select_own ON public.customers;
DROP POLICY IF EXISTS customers_update_own ON public.customers;
DROP POLICY IF EXISTS drivers_select_own ON public.drivers;
DROP POLICY IF EXISTS drivers_update_own ON public.drivers;
DROP POLICY IF EXISTS vehicles_select_owner_or_admin ON public.vehicles;
DROP POLICY IF EXISTS fare_rules_select_authenticated ON public.fare_rules;
DROP POLICY IF EXISTS bookings_select_participants ON public.bookings;
DROP POLICY IF EXISTS booking_locations_select_participants ON public.booking_locations;
DROP POLICY IF EXISTS driver_locations_select_authorized ON public.driver_locations;
DROP POLICY IF EXISTS payments_select_owner_or_admin ON public.payments;
DROP POLICY IF EXISTS driver_earnings_select_owner_or_admin ON public.driver_earnings;
DROP POLICY IF EXISTS reviews_select_participants ON public.reviews;
DROP POLICY IF EXISTS reviews_insert_customer_completed ON public.reviews;
DROP POLICY IF EXISTS notifications_select_recipient ON public.notifications;
DROP POLICY IF EXISTS notifications_update_read_recipient ON public.notifications;

-- ----------------------------------------------------------------------------
-- 4. RLS Policies (17 policies across 12 tables)
-- ----------------------------------------------------------------------------

-- 4.1 profiles (FIXED: zero recursion — column grants + BEFORE UPDATE trigger protect role/status/email)
CREATE POLICY profiles_select_own
    ON public.profiles
    FOR SELECT
    TO authenticated
    USING (
        id = (SELECT auth.uid())
        OR private.is_super_admin()
    );

CREATE POLICY profiles_update_own
    ON public.profiles
    FOR UPDATE
    TO authenticated
    USING (id = (SELECT auth.uid()))
    WITH CHECK (id = (SELECT auth.uid()));

-- 4.2 customers
CREATE POLICY customers_select_own
    ON public.customers
    FOR SELECT
    TO authenticated
    USING (
        profile_id = (SELECT auth.uid())
        OR private.is_super_admin()
    );

CREATE POLICY customers_update_own
    ON public.customers
    FOR UPDATE
    TO authenticated
    USING (profile_id = (SELECT auth.uid()))
    WITH CHECK (profile_id = (SELECT auth.uid()));

-- 4.3 drivers (drivers may only toggle availability; going ONLINE/ON_TRIP requires APPROVED KYC)
CREATE POLICY drivers_select_own
    ON public.drivers
    FOR SELECT
    TO authenticated
    USING (
        profile_id = (SELECT auth.uid())
        OR private.is_super_admin()
    );

CREATE POLICY drivers_update_own
    ON public.drivers
    FOR UPDATE
    TO authenticated
    USING (profile_id = (SELECT auth.uid()))
    WITH CHECK (
        profile_id = (SELECT auth.uid())
        AND (
            kyc_status = 'APPROVED'::public.kyc_status
            OR availability_status = 'OFFLINE'::public.driver_availability
        )
    );

-- 4.4 vehicles (read-only for owning driver or SUPER_ADMIN; writes backend-only)
CREATE POLICY vehicles_select_owner_or_admin
    ON public.vehicles
    FOR SELECT
    TO authenticated
    USING (
        driver_id IN (
            SELECT d.id
            FROM public.drivers AS d
            WHERE d.profile_id = (SELECT auth.uid())
        )
        OR private.is_super_admin()
    );

-- 4.5 fare_rules (active rules visible to non-anonymous authenticated users; all rules to SUPER_ADMIN)
CREATE POLICY fare_rules_select_authenticated
    ON public.fare_rules
    FOR SELECT
    TO authenticated
    USING (
        (
            is_active = TRUE
            AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE)
        )
        OR private.is_super_admin()
    );

-- 4.6 bookings (customer owns OR assigned driver OR SUPER_ADMIN; writes backend-only)
CREATE POLICY bookings_select_participants
    ON public.bookings
    FOR SELECT
    TO authenticated
    USING (
        customer_id IN (
            SELECT c.id
            FROM public.customers AS c
            WHERE c.profile_id = (SELECT auth.uid())
        )
        OR driver_id IN (
            SELECT d.id
            FROM public.drivers AS d
            WHERE d.profile_id = (SELECT auth.uid())
        )
        OR private.is_super_admin()
    );

-- 4.7 booking_locations (scoped strictly to booking participants or SUPER_ADMIN)
CREATE POLICY booking_locations_select_participants
    ON public.booking_locations
    FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1
            FROM public.bookings AS b
            WHERE b.id = booking_locations.booking_id
              AND (
                  b.customer_id IN (
                      SELECT c.id FROM public.customers AS c WHERE c.profile_id = (SELECT auth.uid())
                  )
                  OR b.driver_id IN (
                      SELECT d.id FROM public.drivers AS d WHERE d.profile_id = (SELECT auth.uid())
                  )
              )
        )
        OR private.is_super_admin()
    );

-- 4.8 driver_locations (owning driver OR customer of active matching booking OR SUPER_ADMIN)
CREATE POLICY driver_locations_select_authorized
    ON public.driver_locations
    FOR SELECT
    TO authenticated
    USING (
        driver_id IN (
            SELECT d.id
            FROM public.drivers AS d
            WHERE d.profile_id = (SELECT auth.uid())
        )
        OR EXISTS (
            SELECT 1
            FROM public.bookings AS b
            INNER JOIN public.customers AS c ON c.id = b.customer_id
            WHERE b.id = driver_locations.booking_id
              AND b.driver_id = driver_locations.driver_id
              AND c.profile_id = (SELECT auth.uid())
              AND b.status IN (
                  'DRIVER_ASSIGNED'::public.booking_status,
                  'DRIVER_ARRIVED_PICKUP'::public.booking_status,
                  'LOADING'::public.booking_status,
                  'IN_TRANSIT'::public.booking_status,
                  'ARRIVED_DROP'::public.booking_status
              )
        )
        OR private.is_super_admin()
    );

-- 4.9 payments (read-only for owning customer or SUPER_ADMIN; zero client writes)
CREATE POLICY payments_select_owner_or_admin
    ON public.payments
    FOR SELECT
    TO authenticated
    USING (
        customer_id IN (
            SELECT c.id
            FROM public.customers AS c
            WHERE c.profile_id = (SELECT auth.uid())
        )
        OR private.is_super_admin()
    );

-- 4.10 driver_earnings (read-only for owning driver or SUPER_ADMIN; zero client writes)
CREATE POLICY driver_earnings_select_owner_or_admin
    ON public.driver_earnings
    FOR SELECT
    TO authenticated
    USING (
        driver_id IN (
            SELECT d.id
            FROM public.drivers AS d
            WHERE d.profile_id = (SELECT auth.uid())
        )
        OR private.is_super_admin()
    );

-- 4.11 reviews (readable by booking participants or SUPER_ADMIN; insert only by customer on COMPLETED booking)
CREATE POLICY reviews_select_participants
    ON public.reviews
    FOR SELECT
    TO authenticated
    USING (
        customer_id IN (
            SELECT c.id
            FROM public.customers AS c
            WHERE c.profile_id = (SELECT auth.uid())
        )
        OR driver_id IN (
            SELECT d.id
            FROM public.drivers AS d
            WHERE d.profile_id = (SELECT auth.uid())
        )
        OR private.is_super_admin()
    );

CREATE POLICY reviews_insert_customer_completed
    ON public.reviews
    FOR INSERT
    TO authenticated
    WITH CHECK (
        EXISTS (
            SELECT 1
            FROM public.bookings AS b
            INNER JOIN public.customers AS c ON c.id = b.customer_id
            WHERE b.id = reviews.booking_id
              AND b.customer_id = reviews.customer_id
              AND b.driver_id = reviews.driver_id
              AND c.profile_id = (SELECT auth.uid())
              AND b.status = 'COMPLETED'::public.booking_status
        )
    );

-- 4.12 notifications (recipient can read and mark read only; SUPER_ADMIN can read for support audit)
CREATE POLICY notifications_select_recipient
    ON public.notifications
    FOR SELECT
    TO authenticated
    USING (
        recipient_id = (SELECT auth.uid())
        OR private.is_super_admin()
    );

CREATE POLICY notifications_update_read_recipient
    ON public.notifications
    FOR UPDATE
    TO authenticated
    USING (recipient_id = (SELECT auth.uid()))
    WITH CHECK (recipient_id = (SELECT auth.uid()));
