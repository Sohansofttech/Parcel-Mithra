-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 12/12
-- File: 20261224150012_rls_policies_and_grants.sql
-- Scope:
--   - Explicit REVOKE ALL baseline on all 35 tables (zero anon access).
--   - Least-privilege SELECT + column-level UPDATE/INSERT grants.
--   - RLS enabled on ALL 35 tables.
--   - Zero deprecated auth.role(), zero USING (true), zero user_metadata checks.
--   - Explicit `TO authenticated` and `(SELECT auth.uid())` on every policy.
--   - Every UPDATE policy specifies both USING and WITH CHECK.
--   - `payment_webhook_events` and `idempotency_keys` have zero client grants.
-- ============================================================================

-- 1. Revoke all defaults from PUBLIC, anon, and authenticated
REVOKE ALL ON TABLE
    public.profiles, public.user_roles, public.admin_audit_logs,
    public.customer_profiles, public.customer_addresses,
    public.driver_profiles, public.driver_documents, public.driver_verifications,
    public.vehicle_categories, public.vehicles, public.vehicle_documents,
    public.service_zones, public.service_zone_coverage,
    public.bookings, public.booking_stops, public.booking_status_history,
    public.pricing_rules, public.price_quotes, public.fare_breakdowns,
    public.driver_assignments, public.dispatch_events,
    public.trip_tracking_events, public.trip_locations,
    public.payments, public.payment_refunds, public.payment_webhook_events,
    public.driver_earnings, public.reviews,
    public.support_tickets, public.support_messages, public.disputes,
    public.notifications, public.announcements,
    public.system_settings, public.idempotency_keys
FROM PUBLIC, anon, authenticated;

-- 2. Authenticated SELECT baseline (excluding backend-only webhook & idempotency tables)
GRANT SELECT ON TABLE
    public.profiles, public.user_roles, public.admin_audit_logs,
    public.customer_profiles, public.customer_addresses,
    public.driver_profiles, public.driver_documents, public.driver_verifications,
    public.vehicle_categories, public.vehicles, public.vehicle_documents,
    public.service_zones, public.service_zone_coverage,
    public.bookings, public.booking_stops, public.booking_status_history,
    public.pricing_rules, public.price_quotes, public.fare_breakdowns,
    public.driver_assignments, public.dispatch_events,
    public.trip_tracking_events, public.trip_locations,
    public.payments, public.payment_refunds,
    public.driver_earnings, public.reviews,
    public.support_tickets, public.support_messages, public.disputes,
    public.notifications, public.announcements,
    public.system_settings
TO authenticated;

-- 3. Strict column-level write grants
GRANT UPDATE (full_name, phone, avatar_path) ON public.profiles TO authenticated;
GRANT UPDATE (customer_type, company_name, gst_number, billing_address, default_city) ON public.customer_profiles TO authenticated;
GRANT INSERT, UPDATE, DELETE ON public.customer_addresses TO authenticated;
GRANT UPDATE (availability_status, operating_city) ON public.driver_profiles TO authenticated;
GRANT INSERT (booking_id, customer_id, driver_id, rating, comment) ON public.reviews TO authenticated;
GRANT UPDATE (is_read, read_at) ON public.notifications TO authenticated;

-- 4. Enable RLS on ALL 35 tables
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_audit_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.customer_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.customer_addresses ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_documents ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_verifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vehicle_categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vehicles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vehicle_documents ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.service_zones ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.service_zone_coverage ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bookings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.booking_stops ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.booking_status_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pricing_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.price_quotes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.fare_breakdowns ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_assignments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.dispatch_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.trip_tracking_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.trip_locations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payment_refunds ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payment_webhook_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_earnings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.disputes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.announcements ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.system_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.idempotency_keys ENABLE ROW LEVEL SECURITY;

-- 5. Identity & access policies
CREATE POLICY profiles_select_own ON public.profiles
    FOR SELECT TO authenticated
    USING (id = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY profiles_update_own ON public.profiles
    FOR UPDATE TO authenticated
    USING (id = (SELECT auth.uid()))
    WITH CHECK (id = (SELECT auth.uid()));

CREATE POLICY user_roles_select_own ON public.user_roles
    FOR SELECT TO authenticated
    USING (user_id = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY audit_logs_select_admin ON public.admin_audit_logs
    FOR SELECT TO authenticated
    USING ((SELECT private.is_super_admin()));

-- 6. Customer policies
CREATE POLICY customer_profiles_select_own ON public.customer_profiles
    FOR SELECT TO authenticated
    USING (user_id = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY customer_profiles_update_own ON public.customer_profiles
    FOR UPDATE TO authenticated
    USING (user_id = (SELECT auth.uid()))
    WITH CHECK (user_id = (SELECT auth.uid()));

CREATE POLICY customer_addresses_select_own ON public.customer_addresses
    FOR SELECT TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY customer_addresses_insert_own ON public.customer_addresses
    FOR INSERT TO authenticated
    WITH CHECK (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
    );

CREATE POLICY customer_addresses_update_own ON public.customer_addresses
    FOR UPDATE TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
    )
    WITH CHECK (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
    );

CREATE POLICY customer_addresses_delete_own ON public.customer_addresses
    FOR DELETE TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
    );

-- 7. Driver & KYC policies
CREATE POLICY driver_profiles_select_own ON public.driver_profiles
    FOR SELECT TO authenticated
    USING (user_id = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY driver_profiles_update_own ON public.driver_profiles
    FOR UPDATE TO authenticated
    USING (user_id = (SELECT auth.uid()))
    WITH CHECK (
        user_id = (SELECT auth.uid())
        AND EXISTS (
            SELECT 1
            FROM public.profiles AS p
            WHERE p.id = (SELECT auth.uid())
              AND p.account_status = 'ACTIVE'::public.account_status
        )
        AND availability_status IN (
            'OFFLINE'::public.driver_availability,
            'ONLINE'::public.driver_availability
        )
        AND (
            kyc_status = 'APPROVED'::public.kyc_status
            OR availability_status = 'OFFLINE'::public.driver_availability
        )
    );

CREATE POLICY driver_documents_select_own ON public.driver_documents
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY driver_verifications_select_own ON public.driver_verifications
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

-- 8. Fleet & zone catalog policies
CREATE POLICY vehicle_categories_select_active ON public.vehicle_categories
    FOR SELECT TO authenticated
    USING (
        (is_active = TRUE AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY service_zones_select_active ON public.service_zones
    FOR SELECT TO authenticated
    USING (
        (is_active = TRUE AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY zone_coverage_select_active ON public.service_zone_coverage
    FOR SELECT TO authenticated
    USING (
        (is_enabled = TRUE AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY vehicles_select_own_or_admin ON public.vehicles
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY vehicle_documents_select_own_or_admin ON public.vehicle_documents
    FOR SELECT TO authenticated
    USING (
        vehicle_id IN (
            SELECT v.id
            FROM public.vehicles AS v
            INNER JOIN public.driver_profiles AS dp ON dp.id = v.driver_id
            WHERE dp.user_id = (SELECT auth.uid())
        )
        OR (SELECT private.is_super_admin())
    );

-- 9. Bookings & pricing policies
CREATE POLICY bookings_select_participants ON public.bookings
    FOR SELECT TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
        OR driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY booking_stops_select_participants ON public.booking_stops
    FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.bookings AS b
            WHERE b.id = booking_stops.booking_id
              AND (
                  b.customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
                  OR b.driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
              )
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY booking_history_select_participants ON public.booking_status_history
    FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.bookings AS b
            WHERE b.id = booking_status_history.booking_id
              AND (
                  b.customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
                  OR b.driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
              )
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY pricing_rules_select_active ON public.pricing_rules
    FOR SELECT TO authenticated
    USING (
        (
            is_active = TRUE
            AND effective_from <= NOW()
            AND (effective_to IS NULL OR effective_to > NOW())
            AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE)
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY price_quotes_select_own ON public.price_quotes
    FOR SELECT TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY fare_breakdowns_select_participants ON public.fare_breakdowns
    FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.bookings AS b
            WHERE b.id = fare_breakdowns.booking_id
              AND (
                  b.customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
                  OR b.driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
              )
        )
        OR (SELECT private.is_super_admin())
    );

-- 10. Dispatch & tracking policies (anti-spoofing driver_id match on trip_locations)
CREATE POLICY assignments_select_driver_or_admin ON public.driver_assignments
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY dispatch_events_select_admin ON public.dispatch_events
    FOR SELECT TO authenticated
    USING ((SELECT private.is_super_admin()));

CREATE POLICY trip_events_select_participants ON public.trip_tracking_events
    FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.bookings AS b
            WHERE b.id = trip_tracking_events.booking_id
              AND (
                  b.customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
                  OR b.driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
              )
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY trip_locations_select_authorized ON public.trip_locations
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR EXISTS (
            SELECT 1
            FROM public.bookings AS b
            INNER JOIN public.customer_profiles AS cp ON cp.id = b.customer_id
            WHERE b.id = trip_locations.booking_id
              AND b.driver_id = trip_locations.driver_id
              AND cp.user_id = (SELECT auth.uid())
              AND b.status IN (
                  'DRIVER_ASSIGNED'::public.booking_status,
                  'DRIVER_ARRIVED_PICKUP'::public.booking_status,
                  'LOADING'::public.booking_status,
                  'IN_TRANSIT'::public.booking_status,
                  'ARRIVED_DROP'::public.booking_status
              )
        )
        OR (SELECT private.is_super_admin())
    );

-- 11. Payments, driver_earnings & reviews policies
CREATE POLICY payments_select_owner_or_admin ON public.payments
    FOR SELECT TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY payment_refunds_select_owner_or_admin ON public.payment_refunds
    FOR SELECT TO authenticated
    USING (
        payment_id IN (
            SELECT pay.id
            FROM public.payments AS pay
            INNER JOIN public.customer_profiles AS cp ON cp.id = pay.customer_id
            WHERE cp.user_id = (SELECT auth.uid())
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY driver_earnings_select_owner_or_admin ON public.driver_earnings
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY reviews_select_participants ON public.reviews
    FOR SELECT TO authenticated
    USING (
        customer_id IN (SELECT cp.id FROM public.customer_profiles AS cp WHERE cp.user_id = (SELECT auth.uid()))
        OR driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY reviews_insert_customer_completed ON public.reviews
    FOR INSERT TO authenticated
    WITH CHECK (
        EXISTS (
            SELECT 1
            FROM public.bookings AS b
            INNER JOIN public.customer_profiles AS cp ON cp.id = b.customer_id
            WHERE b.id = reviews.booking_id
              AND b.customer_id = reviews.customer_id
              AND b.driver_id = reviews.driver_id
              AND cp.user_id = (SELECT auth.uid())
              AND b.status = 'COMPLETED'::public.booking_status
        )
    );

-- 12. Support, disputes, notifications, announcements & settings
CREATE POLICY support_tickets_select_own_or_admin ON public.support_tickets
    FOR SELECT TO authenticated
    USING (requester_id = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY support_messages_select_visible ON public.support_messages
    FOR SELECT TO authenticated
    USING (
        (
            ticket_id IN (SELECT st.id FROM public.support_tickets AS st WHERE st.requester_id = (SELECT auth.uid()))
            AND is_internal = FALSE
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY disputes_select_own_or_admin ON public.disputes
    FOR SELECT TO authenticated
    USING (raised_by = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY notifications_select_recipient ON public.notifications
    FOR SELECT TO authenticated
    USING (recipient_id = (SELECT auth.uid()) OR (SELECT private.is_super_admin()));

CREATE POLICY notifications_update_recipient ON public.notifications
    FOR UPDATE TO authenticated
    USING (recipient_id = (SELECT auth.uid()))
    WITH CHECK (recipient_id = (SELECT auth.uid()));

CREATE POLICY announcements_select_targeted ON public.announcements
    FOR SELECT TO authenticated
    USING (
        (
            is_active = TRUE
            AND published_at IS NOT NULL
            AND published_at <= NOW()
            AND (expires_at IS NULL OR expires_at > NOW())
            AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE)
            AND (target_role IS NULL OR private.has_role(target_role))
        )
        OR (SELECT private.is_super_admin())
    );

CREATE POLICY system_settings_select_public ON public.system_settings
    FOR SELECT TO authenticated
    USING (
        (is_public = TRUE AND NOT COALESCE((SELECT (auth.jwt() ->> 'is_anonymous')::BOOLEAN), FALSE))
        OR (SELECT private.is_super_admin())
    );
