-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 10/12
-- File: 20261224150010_indexes_and_constraints.sql
-- Scope: Operational, partial, and FK-covering indexes across all 35 tables.
-- ============================================================================

-- Identity & roles
CREATE INDEX IF NOT EXISTS idx_profiles_account_status ON public.profiles(account_status);
CREATE INDEX IF NOT EXISTS idx_user_roles_user_id ON public.user_roles(user_id);
CREATE INDEX IF NOT EXISTS idx_user_roles_role ON public.user_roles(role);
CREATE INDEX IF NOT EXISTS idx_user_roles_assigned_by ON public.user_roles(assigned_by) WHERE assigned_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_admin_audit_admin_created ON public.admin_audit_logs(admin_user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_admin_audit_resource ON public.admin_audit_logs(resource_type, resource_id);

-- Customers
CREATE INDEX IF NOT EXISTS idx_customer_addresses_customer ON public.customer_addresses(customer_id);

-- Drivers & KYC
CREATE INDEX IF NOT EXISTS idx_driver_profiles_kyc_status ON public.driver_profiles(kyc_status);
CREATE INDEX IF NOT EXISTS idx_driver_profiles_city_avail
    ON public.driver_profiles(operating_city, availability_status)
    WHERE kyc_status = 'APPROVED' AND is_active = TRUE;
CREATE INDEX IF NOT EXISTS idx_driver_documents_driver ON public.driver_documents(driver_id);
CREATE INDEX IF NOT EXISTS idx_driver_documents_status ON public.driver_documents(verification_status);
CREATE INDEX IF NOT EXISTS idx_driver_documents_reviewed_by ON public.driver_documents(reviewed_by) WHERE reviewed_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_driver_verifications_driver ON public.driver_verifications(driver_id, reviewed_at DESC);
CREATE INDEX IF NOT EXISTS idx_driver_verifications_document ON public.driver_verifications(document_id) WHERE document_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_driver_verifications_reviewed_by ON public.driver_verifications(reviewed_by);

-- Fleet & zones
CREATE INDEX IF NOT EXISTS idx_vehicles_driver ON public.vehicles(driver_id);
CREATE INDEX IF NOT EXISTS idx_vehicles_category_active ON public.vehicles(category_id, is_active);
CREATE INDEX IF NOT EXISTS idx_vehicle_documents_vehicle ON public.vehicle_documents(vehicle_id);
CREATE INDEX IF NOT EXISTS idx_vehicle_documents_reviewed_by ON public.vehicle_documents(reviewed_by) WHERE reviewed_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_service_zones_city_active ON public.service_zones(city, is_active);
CREATE INDEX IF NOT EXISTS idx_zone_coverage_zone ON public.service_zone_coverage(service_zone_id);
CREATE INDEX IF NOT EXISTS idx_zone_coverage_category ON public.service_zone_coverage(vehicle_category_id);

-- Bookings & pricing
CREATE INDEX IF NOT EXISTS idx_bookings_customer_created ON public.bookings(customer_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_bookings_driver_status ON public.bookings(driver_id, status);
CREATE INDEX IF NOT EXISTS idx_bookings_status_created ON public.bookings(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_bookings_vehicle ON public.bookings(vehicle_id) WHERE vehicle_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_bookings_category ON public.bookings(vehicle_category_id);
CREATE INDEX IF NOT EXISTS idx_bookings_zone ON public.bookings(service_zone_id) WHERE service_zone_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_booking_stops_booking ON public.booking_stops(booking_id);
CREATE INDEX IF NOT EXISTS idx_booking_history_booking ON public.booking_status_history(booking_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_booking_history_changed_by ON public.booking_status_history(changed_by) WHERE changed_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_pricing_rules_lookup ON public.pricing_rules(service_zone_id, vehicle_category_id, is_active);
CREATE INDEX IF NOT EXISTS idx_pricing_rules_category ON public.pricing_rules(vehicle_category_id);
CREATE INDEX IF NOT EXISTS idx_price_quotes_customer ON public.price_quotes(customer_id, expires_at DESC);
CREATE INDEX IF NOT EXISTS idx_price_quotes_rule ON public.price_quotes(pricing_rule_id);
CREATE INDEX IF NOT EXISTS idx_price_quotes_category ON public.price_quotes(vehicle_category_id);
CREATE INDEX IF NOT EXISTS idx_fare_breakdowns_rule ON public.fare_breakdowns(pricing_rule_id) WHERE pricing_rule_id IS NOT NULL;

-- Dispatch & tracking
CREATE INDEX IF NOT EXISTS idx_driver_assignments_booking ON public.driver_assignments(booking_id, assignment_status);
CREATE INDEX IF NOT EXISTS idx_driver_assignments_driver ON public.driver_assignments(driver_id, assignment_status);
CREATE INDEX IF NOT EXISTS idx_driver_assignments_vehicle ON public.driver_assignments(vehicle_id) WHERE vehicle_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_dispatch_events_booking ON public.dispatch_events(booking_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_dispatch_events_assignment ON public.dispatch_events(assignment_id) WHERE assignment_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_dispatch_events_created_by ON public.dispatch_events(created_by) WHERE created_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_trip_events_booking ON public.trip_tracking_events(booking_id, recorded_at DESC);
CREATE INDEX IF NOT EXISTS idx_trip_events_driver ON public.trip_tracking_events(driver_id) WHERE driver_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_trip_locations_booking ON public.trip_locations(booking_id, recorded_at DESC);
CREATE INDEX IF NOT EXISTS idx_trip_locations_driver ON public.trip_locations(driver_id, recorded_at DESC);

-- Payments, earnings & reviews
CREATE INDEX IF NOT EXISTS idx_payments_booking ON public.payments(booking_id);
CREATE INDEX IF NOT EXISTS idx_payments_customer_status ON public.payments(customer_id, status);
CREATE INDEX IF NOT EXISTS idx_payment_refunds_payment ON public.payment_refunds(payment_id);
CREATE INDEX IF NOT EXISTS idx_payment_refunds_initiated_by ON public.payment_refunds(initiated_by) WHERE initiated_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_webhook_events_processed ON public.payment_webhook_events(processed, received_at);
CREATE INDEX IF NOT EXISTS idx_driver_earnings_driver_created ON public.driver_earnings(driver_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_driver_earnings_booking ON public.driver_earnings(booking_id) WHERE booking_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_reviews_customer ON public.reviews(customer_id);
CREATE INDEX IF NOT EXISTS idx_reviews_driver ON public.reviews(driver_id, created_at DESC);

-- Support, notifications & platform
CREATE INDEX IF NOT EXISTS idx_support_tickets_status ON public.support_tickets(status, priority, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_support_tickets_requester ON public.support_tickets(requester_id);
CREATE INDEX IF NOT EXISTS idx_support_tickets_booking ON public.support_tickets(booking_id) WHERE booking_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_support_tickets_assigned_to ON public.support_tickets(assigned_to) WHERE assigned_to IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_support_messages_ticket ON public.support_messages(ticket_id, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_support_messages_sender ON public.support_messages(sender_id);
CREATE INDEX IF NOT EXISTS idx_disputes_status ON public.disputes(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_disputes_booking ON public.disputes(booking_id);
CREATE INDEX IF NOT EXISTS idx_disputes_payment ON public.disputes(payment_id) WHERE payment_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_disputes_raised_by ON public.disputes(raised_by);
CREATE INDEX IF NOT EXISTS idx_disputes_assigned_to ON public.disputes(assigned_to) WHERE assigned_to IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_notifications_recipient_unread ON public.notifications(recipient_id, is_read, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_booking ON public.notifications(booking_id) WHERE booking_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_announcements_active ON public.announcements(is_active, target_role);
CREATE INDEX IF NOT EXISTS idx_announcements_zone ON public.announcements(service_zone_id) WHERE service_zone_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_announcements_created_by ON public.announcements(created_by);
CREATE INDEX IF NOT EXISTS idx_system_settings_updated_by ON public.system_settings(updated_by) WHERE updated_by IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_idempotency_expires ON public.idempotency_keys(expires_at);
CREATE INDEX IF NOT EXISTS idx_idempotency_user ON public.idempotency_keys(user_id) WHERE user_id IS NOT NULL;
