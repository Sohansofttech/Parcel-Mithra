-- ============================================================================
-- PARCEL MITHRA — Migration 014: Performance Indexes & Additional Constraints
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- ============================================================================

-- Identity & roles
CREATE INDEX IF NOT EXISTS idx_profiles_account_status ON public.profiles(account_status);
CREATE INDEX IF NOT EXISTS idx_user_roles_user_id ON public.user_roles(user_id);
CREATE INDEX IF NOT EXISTS idx_user_roles_role ON public.user_roles(role);

-- Customers
CREATE INDEX IF NOT EXISTS idx_customer_addresses_customer ON public.customer_addresses(customer_id);

-- Drivers & KYC
CREATE INDEX IF NOT EXISTS idx_driver_profiles_kyc_status ON public.driver_profiles(kyc_status);
CREATE INDEX IF NOT EXISTS idx_driver_profiles_city_avail
    ON public.driver_profiles(operating_city, availability_status)
    WHERE kyc_status = 'APPROVED' AND is_active = TRUE;
CREATE INDEX IF NOT EXISTS idx_driver_documents_driver ON public.driver_documents(driver_id);
CREATE INDEX IF NOT EXISTS idx_driver_documents_status ON public.driver_documents(verification_status);
CREATE INDEX IF NOT EXISTS idx_driver_verifications_driver ON public.driver_verifications(driver_id, reviewed_at DESC);

-- Fleet
CREATE INDEX IF NOT EXISTS idx_vehicles_driver ON public.vehicles(driver_id);
CREATE INDEX IF NOT EXISTS idx_vehicles_category_active ON public.vehicles(category_id, is_active);
CREATE INDEX IF NOT EXISTS idx_vehicle_documents_vehicle ON public.vehicle_documents(vehicle_id);

-- Service zones
CREATE INDEX IF NOT EXISTS idx_service_zones_city_active ON public.service_zones(city, is_active);
CREATE INDEX IF NOT EXISTS idx_zone_coverage_zone ON public.service_zone_coverage(service_zone_id);

-- Bookings & dispatch
CREATE INDEX IF NOT EXISTS idx_bookings_customer_created ON public.bookings(customer_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_bookings_driver_status ON public.bookings(driver_id, status);
CREATE INDEX IF NOT EXISTS idx_bookings_status_created ON public.bookings(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_booking_stops_booking ON public.booking_stops(booking_id);
CREATE INDEX IF NOT EXISTS idx_booking_history_booking ON public.booking_status_history(booking_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_driver_assignments_booking ON public.driver_assignments(booking_id, assignment_status);
CREATE INDEX IF NOT EXISTS idx_dispatch_events_booking ON public.dispatch_events(booking_id, created_at DESC);

-- Pricing
CREATE INDEX IF NOT EXISTS idx_pricing_rules_lookup ON public.pricing_rules(service_zone_id, vehicle_category_id, is_active);
CREATE INDEX IF NOT EXISTS idx_price_quotes_customer ON public.price_quotes(customer_id, expires_at DESC);

-- Tracking
CREATE INDEX IF NOT EXISTS idx_trip_events_booking ON public.trip_tracking_events(booking_id, recorded_at DESC);
CREATE INDEX IF NOT EXISTS idx_trip_locations_booking ON public.trip_locations(booking_id, recorded_at DESC);
CREATE INDEX IF NOT EXISTS idx_trip_locations_driver ON public.trip_locations(driver_id, recorded_at DESC);

-- Payments
CREATE INDEX IF NOT EXISTS idx_payments_booking ON public.payments(booking_id);
CREATE INDEX IF NOT EXISTS idx_payments_customer_status ON public.payments(customer_id, status);
CREATE INDEX IF NOT EXISTS idx_payment_refunds_payment ON public.payment_refunds(payment_id);
CREATE INDEX IF NOT EXISTS idx_webhook_events_processed ON public.payment_webhook_events(processed, received_at);

-- Support, notifications, audit
CREATE INDEX IF NOT EXISTS idx_support_tickets_status ON public.support_tickets(status, priority, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_support_tickets_requester ON public.support_tickets(requester_id);
CREATE INDEX IF NOT EXISTS idx_support_messages_ticket ON public.support_messages(ticket_id, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_disputes_status ON public.disputes(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_recipient_unread ON public.notifications(recipient_id, is_read, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_announcements_active ON public.announcements(is_active, target_role);
CREATE INDEX IF NOT EXISTS idx_admin_audit_admin_created ON public.admin_audit_logs(admin_user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_admin_audit_resource ON public.admin_audit_logs(resource_type, resource_id);
CREATE INDEX IF NOT EXISTS idx_idempotency_expires ON public.idempotency_keys(expires_at);
