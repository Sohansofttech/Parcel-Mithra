-- ============================================================================
-- PARCEL MITHRA — Migration 015: Row Level Security (RLS) Policies & Grants
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- Note: Least-privilege policies. No USING (true) broad grants on private data.
--       Super Admin writes/mutations are enforced in Java Spring Boot.
-- ============================================================================

-- Trusted role helper reads ONLY user_roles table (never client-editable user_metadata)
CREATE OR REPLACE FUNCTION public.has_role(p_role public.app_role)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.user_roles ur
        WHERE ur.user_id = auth.uid()
          AND ur.role = p_role
    );
$$;

-- Revoke public execute and grant only to authenticated role
REVOKE ALL ON FUNCTION public.has_role(public.app_role) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.has_role(public.app_role) TO authenticated;

-- Enable RLS on every application table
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
ALTER TABLE public.support_tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.disputes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.announcements ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.system_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.idempotency_keys ENABLE ROW LEVEL SECURITY;

-- profiles (column-level grants prevent self-modifying account_status)
REVOKE UPDATE ON public.profiles FROM authenticated;
GRANT UPDATE (full_name, phone, avatar_path) ON public.profiles TO authenticated;
CREATE POLICY profiles_select_own ON public.profiles
    FOR SELECT USING (id = auth.uid() OR public.has_role('SUPER_ADMIN'));
CREATE POLICY profiles_update_own ON public.profiles
    FOR UPDATE USING (id = auth.uid())
    WITH CHECK (id = auth.uid());

-- user_roles: read-only for own roles (SUPER_ADMIN may read all; mutations backend-only)
CREATE POLICY user_roles_select_own ON public.user_roles
    FOR SELECT USING (user_id = auth.uid() OR public.has_role('SUPER_ADMIN'));

-- admin_audit_logs: read-only for SUPER_ADMIN (inserts backend-only)
CREATE POLICY audit_logs_select_admin ON public.admin_audit_logs
    FOR SELECT USING (public.has_role('SUPER_ADMIN'));

-- customer_profiles & customer_addresses
CREATE POLICY customer_profiles_select_own ON public.customer_profiles
    FOR SELECT USING (user_id = auth.uid() OR public.has_role('SUPER_ADMIN'));
CREATE POLICY customer_profiles_update_own ON public.customer_profiles
    FOR UPDATE USING (user_id = auth.uid())
    WITH CHECK (user_id = auth.uid());

CREATE POLICY customer_addresses_all_own ON public.customer_addresses
    FOR ALL USING (
        customer_id IN (SELECT id FROM public.customer_profiles WHERE user_id = auth.uid())
    )
    WITH CHECK (
        customer_id IN (SELECT id FROM public.customer_profiles WHERE user_id = auth.uid())
    );

-- driver_profiles, driver_documents, driver_verifications (prevent self-approving kyc_status)
REVOKE UPDATE ON public.driver_profiles FROM authenticated;
GRANT UPDATE (availability_status, operating_city) ON public.driver_profiles TO authenticated;
CREATE POLICY driver_profiles_select_own ON public.driver_profiles
    FOR SELECT USING (user_id = auth.uid() OR public.has_role('SUPER_ADMIN'));
CREATE POLICY driver_profiles_update_own ON public.driver_profiles
    FOR UPDATE USING (user_id = auth.uid())
    WITH CHECK (user_id = auth.uid());

CREATE POLICY driver_documents_select_own ON public.driver_documents
    FOR SELECT USING (
        driver_id IN (SELECT id FROM public.driver_profiles WHERE user_id = auth.uid())
        OR public.has_role('SUPER_ADMIN')
    );

CREATE POLICY driver_verifications_select_own ON public.driver_verifications
    FOR SELECT USING (
        driver_id IN (SELECT id FROM public.driver_profiles WHERE user_id = auth.uid())
        OR public.has_role('SUPER_ADMIN')
    );

-- vehicle_categories & service_zones (active catalog visible to authenticated users)
CREATE POLICY vehicle_categories_select_active ON public.vehicle_categories
    FOR SELECT USING (is_active = TRUE OR public.has_role('SUPER_ADMIN'));
CREATE POLICY service_zones_select_active ON public.service_zones
    FOR SELECT USING (is_active = TRUE OR public.has_role('SUPER_ADMIN'));
CREATE POLICY zone_coverage_select_active ON public.service_zone_coverage
    FOR SELECT USING (is_enabled = TRUE OR public.has_role('SUPER_ADMIN'));

-- vehicles & vehicle_documents
CREATE POLICY vehicles_select_own_or_admin ON public.vehicles
    FOR SELECT USING (
        driver_id IN (SELECT id FROM public.driver_profiles WHERE user_id = auth.uid())
        OR public.has_role('SUPER_ADMIN')
    );
CREATE POLICY vehicle_documents_select_own_or_admin ON public.vehicle_documents
    FOR SELECT USING (
        vehicle_id IN (
            SELECT v.id FROM public.vehicles v
            JOIN public.driver_profiles dp ON dp.id = v.driver_id
            WHERE dp.user_id = auth.uid()
        )
        OR public.has_role('SUPER_ADMIN')
    );

-- bookings, stops, status history
CREATE POLICY bookings_select_participants ON public.bookings
    FOR SELECT USING (
        customer_id IN (SELECT id FROM public.customer_profiles WHERE user_id = auth.uid())
        OR driver_id IN (SELECT id FROM public.driver_profiles WHERE user_id = auth.uid())
        OR public.has_role('SUPER_ADMIN')
    );
CREATE POLICY booking_stops_select_participants ON public.booking_stops
    FOR SELECT USING (
        booking_id IN (
            SELECT id FROM public.bookings
            WHERE customer_id IN (SELECT id FROM public.customer_profiles WHERE user_id = auth.uid())
               OR driver_id IN (SELECT id FROM public.driver_profiles WHERE user_id = auth.uid())
        )
        OR public.has_role('SUPER_ADMIN')
    );
CREATE POLICY booking_history_select_participants ON public.booking_status_history
    FOR SELECT USING (
        booking_id IN (
            SELECT id FROM public.bookings
            WHERE customer_id IN (SELECT id FROM public.customer_profiles WHERE user_id = auth.uid())
               OR driver_id IN (SELECT id FROM public.driver_profiles WHERE user_id = auth.uid())
        )
        OR public.has_role('SUPER_ADMIN')
    );

-- pricing_rules, price_quotes, fare_breakdowns
CREATE POLICY pricing_rules_select_active ON public.pricing_rules
    FOR SELECT USING (is_active = TRUE OR public.has_role('SUPER_ADMIN'));
CREATE POLICY price_quotes_select_own ON public.price_quotes
    FOR SELECT USING (
        customer_id IN (SELECT id FROM public.customer_profiles WHERE user_id = auth.uid())
        OR public.has_role('SUPER_ADMIN')
    );
CREATE POLICY fare_breakdowns_select_participants ON public.fare_breakdowns
    FOR SELECT USING (
        booking_id IN (
            SELECT id FROM public.bookings
            WHERE customer_id IN (SELECT id FROM public.customer_profiles WHERE user_id = auth.uid())
               OR driver_id IN (SELECT id FROM public.driver_profiles WHERE user_id = auth.uid())
        )
        OR public.has_role('SUPER_ADMIN')
    );

-- driver_assignments & dispatch_events
CREATE POLICY assignments_select_driver_or_admin ON public.driver_assignments
    FOR SELECT USING (
        driver_id IN (SELECT id FROM public.driver_profiles WHERE user_id = auth.uid())
        OR public.has_role('SUPER_ADMIN')
    );
CREATE POLICY dispatch_events_select_admin ON public.dispatch_events
    FOR SELECT USING (public.has_role('SUPER_ADMIN'));

-- trip_tracking_events & trip_locations
CREATE POLICY trip_events_select_participants ON public.trip_tracking_events
    FOR SELECT USING (
        booking_id IN (
            SELECT id FROM public.bookings
            WHERE customer_id IN (SELECT id FROM public.customer_profiles WHERE user_id = auth.uid())
               OR driver_id IN (SELECT id FROM public.driver_profiles WHERE user_id = auth.uid())
        )
        OR public.has_role('SUPER_ADMIN')
    );
CREATE POLICY trip_locations_select_authorized ON public.trip_locations
    FOR SELECT USING (
        driver_id IN (SELECT id FROM public.driver_profiles WHERE user_id = auth.uid())
        OR booking_id IN (
            SELECT id FROM public.bookings
            WHERE customer_id IN (SELECT id FROM public.customer_profiles WHERE user_id = auth.uid())
              AND status IN ('DRIVER_ASSIGNED', 'DRIVER_ARRIVED_PICKUP', 'LOADING', 'IN_TRANSIT', 'ARRIVED_DROP')
        )
        OR public.has_role('SUPER_ADMIN')
    );

-- payments, refunds, webhook events (writes backend-only)
CREATE POLICY payments_select_owner_or_admin ON public.payments
    FOR SELECT USING (
        customer_id IN (SELECT id FROM public.customer_profiles WHERE user_id = auth.uid())
        OR public.has_role('SUPER_ADMIN')
    );
CREATE POLICY payment_refunds_select_owner_or_admin ON public.payment_refunds
    FOR SELECT USING (
        payment_id IN (
            SELECT id FROM public.payments
            WHERE customer_id IN (SELECT id FROM public.customer_profiles WHERE user_id = auth.uid())
        )
        OR public.has_role('SUPER_ADMIN')
    );
-- webhook events & idempotency keys intentionally have NO client SELECT policy (backend-only)

-- support tickets, messages, disputes
CREATE POLICY support_tickets_select_own_or_admin ON public.support_tickets
    FOR SELECT USING (requester_id = auth.uid() OR public.has_role('SUPER_ADMIN'));
CREATE POLICY support_messages_select_visible ON public.support_messages
    FOR SELECT USING (
        (
            ticket_id IN (SELECT id FROM public.support_tickets WHERE requester_id = auth.uid())
            AND is_internal = FALSE
        )
        OR public.has_role('SUPER_ADMIN')
    );
CREATE POLICY disputes_select_own_or_admin ON public.disputes
    FOR SELECT USING (raised_by = auth.uid() OR public.has_role('SUPER_ADMIN'));

-- notifications & announcements
CREATE POLICY notifications_select_recipient ON public.notifications
    FOR SELECT USING (recipient_id = auth.uid());
CREATE POLICY notifications_update_recipient ON public.notifications
    FOR UPDATE USING (recipient_id = auth.uid())
    WITH CHECK (recipient_id = auth.uid());
CREATE POLICY announcements_select_targeted ON public.announcements
    FOR SELECT USING (
        (is_active = TRUE AND (target_role IS NULL OR public.has_role(target_role)))
        OR public.has_role('SUPER_ADMIN')
    );

-- system_settings: only explicitly public settings readable by clients
CREATE POLICY system_settings_select_public ON public.system_settings
    FOR SELECT USING (is_public = TRUE OR public.has_role('SUPER_ADMIN'));
