-- ============================================================================
-- PARCEL MITHRA — Supabase CLI Migration 2/5
-- File: 20261224140002_core_tables.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: REVIEWED — NOT YET EXECUTED ON PRODUCTION
--
-- Scope:
--   - Create all 12 core application tables in strict foreign-key order.
--   - All primary keys use UUID; all timestamps use TIMESTAMPTZ (UTC).
--   - All monetary values use NUMERIC(12, 2) in INR.
--   - Sensitive documents store private Storage paths only (never public URLs).
--   - No raw payment card numbers, CVVs, or UPI PINs are stored.
-- ============================================================================

-- 1. profiles (1:1 anchor to Supabase auth.users.id)
CREATE TABLE IF NOT EXISTS public.profiles (
    id              UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    role            public.user_role NOT NULL DEFAULT 'CUSTOMER',
    full_name       VARCHAR(150) NOT NULL CHECK (char_length(trim(full_name)) >= 1),
    email           VARCHAR(255) UNIQUE,
    phone_e164      VARCHAR(20) UNIQUE,
    avatar_url      TEXT,
    status          public.account_status NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.profiles IS 'Core user profile anchored 1:1 to auth.users. Role/status are server-managed only.';
COMMENT ON COLUMN public.profiles.avatar_url IS 'Private storage object path in profile-avatars bucket (not a public URL).';

-- 2. customers
CREATE TABLE IF NOT EXISTS public.customers (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    profile_id          UUID NOT NULL UNIQUE REFERENCES public.profiles(id) ON DELETE CASCADE,
    company_name        VARCHAR(200),
    gst_number          VARCHAR(15),
    billing_address     TEXT,
    default_city        VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_customers_gst_length CHECK (gst_number IS NULL OR char_length(gst_number) = 15)
);

COMMENT ON TABLE public.customers IS 'Customer profile extension for individual and business shippers.';

-- 3. drivers
CREATE TABLE IF NOT EXISTS public.drivers (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    profile_id              UUID NOT NULL UNIQUE REFERENCES public.profiles(id) ON DELETE CASCADE,
    license_number          VARCHAR(40) UNIQUE,
    license_expiry_date     DATE,
    license_doc_path        TEXT,
    kyc_status              public.kyc_status NOT NULL DEFAULT 'NOT_SUBMITTED',
    kyc_verified_by         UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    kyc_verified_at         TIMESTAMPTZ,
    availability_status     public.driver_availability NOT NULL DEFAULT 'OFFLINE',
    rating_avg              NUMERIC(3, 2) NOT NULL DEFAULT 0.00,
    completed_trips_count   INTEGER NOT NULL DEFAULT 0,
    operating_city          VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_drivers_rating_range CHECK (rating_avg >= 0 AND rating_avg <= 5),
    CONSTRAINT chk_drivers_trips_non_negative CHECK (completed_trips_count >= 0),
    CONSTRAINT chk_drivers_kyc_audit_consistency CHECK (
        kyc_status <> 'APPROVED' OR kyc_verified_at IS NOT NULL
    )
);

COMMENT ON TABLE public.drivers IS 'Driver partner profile, KYC verification state, and availability status.';
COMMENT ON COLUMN public.drivers.license_doc_path IS 'Private storage object path in driver-documents bucket.';

-- 4. vehicles
CREATE TABLE IF NOT EXISTS public.vehicles (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES public.drivers(id) ON DELETE RESTRICT,
    category                public.vehicle_category NOT NULL,
    registration_number     VARCHAR(25) NOT NULL UNIQUE,
    make                    VARCHAR(80),
    model                   VARCHAR(80),
    payload_capacity_kg     NUMERIC(10, 2) NOT NULL,
    length_ft               NUMERIC(6, 2),
    width_ft                NUMERIC(6, 2),
    height_ft               NUMERIC(6, 2),
    rc_doc_path             TEXT,
    insurance_doc_path      TEXT,
    insurance_expiry_date   DATE,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_vehicles_capacity_positive CHECK (payload_capacity_kg > 0),
    CONSTRAINT chk_vehicles_dimensions_positive CHECK (
        (length_ft IS NULL OR length_ft > 0)
        AND (width_ft IS NULL OR width_ft > 0)
        AND (height_ft IS NULL OR height_ft > 0)
    )
);

COMMENT ON TABLE public.vehicles IS 'Driver-owned vehicles with payload specs and private compliance document paths.';

-- 5. fare_rules
CREATE TABLE IF NOT EXISTS public.fare_rules (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    city                    VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    vehicle_category        public.vehicle_category NOT NULL,
    base_fare_inr           NUMERIC(12, 2) NOT NULL,
    base_distance_km        NUMERIC(8, 2) NOT NULL,
    per_km_rate_inr         NUMERIC(12, 2) NOT NULL,
    per_min_waiting_inr     NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    minimum_fare_inr        NUMERIC(12, 2) NOT NULL,
    surge_multiplier_cap    NUMERIC(4, 2) NOT NULL DEFAULT 1.50,
    platform_commission_pct NUMERIC(5, 2) NOT NULL DEFAULT 15.00,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    effective_from          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    effective_to            TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_fare_non_negative CHECK (
        base_fare_inr >= 0 AND base_distance_km >= 0 AND per_km_rate_inr >= 0
        AND per_min_waiting_inr >= 0 AND minimum_fare_inr >= 0
    ),
    CONSTRAINT chk_fare_commission_pct CHECK (platform_commission_pct >= 0 AND platform_commission_pct <= 100),
    CONSTRAINT chk_fare_surge_cap CHECK (surge_multiplier_cap >= 1.00 AND surge_multiplier_cap <= 5.00),
    CONSTRAINT chk_fare_effective_window CHECK (effective_to IS NULL OR effective_to > effective_from)
);

COMMENT ON TABLE public.fare_rules IS 'Versioned city and vehicle category pricing slabs managed by backend/admin.';

-- 6. bookings
CREATE TABLE IF NOT EXISTS public.bookings (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_number          VARCHAR(32) NOT NULL UNIQUE,
    customer_id             UUID NOT NULL REFERENCES public.customers(id) ON DELETE RESTRICT,
    driver_id               UUID REFERENCES public.drivers(id) ON DELETE SET NULL,
    vehicle_id              UUID REFERENCES public.vehicles(id) ON DELETE SET NULL,
    vehicle_category        public.vehicle_category NOT NULL,
    fare_rule_id            UUID REFERENCES public.fare_rules(id) ON DELETE SET NULL,
    status                  public.booking_status NOT NULL DEFAULT 'DRAFT',
    city                    VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    goods_description       VARCHAR(300),
    estimated_weight_kg     NUMERIC(10, 2),
    estimated_distance_km   NUMERIC(10, 2),
    estimated_duration_min  INTEGER,
    estimated_fare_inr      NUMERIC(12, 2),
    final_fare_inr          NUMERIC(12, 2),
    currency                CHAR(3) NOT NULL DEFAULT 'INR',
    scheduled_at            TIMESTAMPTZ,
    started_at              TIMESTAMPTZ,
    completed_at            TIMESTAMPTZ,
    cancelled_at            TIMESTAMPTZ,
    cancellation_reason     TEXT,
    idempotency_key         VARCHAR(100) UNIQUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_bookings_weight_positive CHECK (estimated_weight_kg IS NULL OR estimated_weight_kg > 0),
    CONSTRAINT chk_bookings_distance_non_neg CHECK (estimated_distance_km IS NULL OR estimated_distance_km >= 0),
    CONSTRAINT chk_bookings_duration_non_neg CHECK (estimated_duration_min IS NULL OR estimated_duration_min >= 0),
    CONSTRAINT chk_bookings_fare_non_neg CHECK (
        (estimated_fare_inr IS NULL OR estimated_fare_inr >= 0)
        AND (final_fare_inr IS NULL OR final_fare_inr >= 0)
    ),
    CONSTRAINT chk_bookings_currency_iso CHECK (currency = upper(currency))
);

COMMENT ON TABLE public.bookings IS 'Core shipment lifecycle record. All writes go through Java Spring Boot.';

-- 7. booking_locations (ordered pickup, waypoint, and drop stops)
CREATE TABLE IF NOT EXISTS public.booking_locations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id      UUID NOT NULL REFERENCES public.bookings(id) ON DELETE CASCADE,
    stop_type       public.location_stop_type NOT NULL,
    sequence_order  SMALLINT NOT NULL,
    address_line    TEXT NOT NULL,
    landmark        VARCHAR(200),
    contact_name    VARCHAR(150),
    contact_phone   VARCHAR(20),
    latitude        DOUBLE PRECISION NOT NULL,
    longitude       DOUBLE PRECISION NOT NULL,
    google_place_id VARCHAR(255),
    arrived_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_booking_stop_sequence UNIQUE (booking_id, sequence_order),
    CONSTRAINT chk_booking_loc_seq_non_neg CHECK (sequence_order >= 0),
    CONSTRAINT chk_booking_loc_lat CHECK (latitude >= -90 AND latitude <= 90),
    CONSTRAINT chk_booking_loc_lng CHECK (longitude >= -180 AND longitude <= 180)
);

COMMENT ON TABLE public.booking_locations IS 'Ordered pickup, waypoint, and drop-off stops for a booking.';

-- 8. driver_locations (GPS telemetry scoped to driver and optional active booking)
CREATE TABLE IF NOT EXISTS public.driver_locations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id       UUID NOT NULL REFERENCES public.drivers(id) ON DELETE CASCADE,
    booking_id      UUID REFERENCES public.bookings(id) ON DELETE SET NULL,
    latitude        DOUBLE PRECISION NOT NULL,
    longitude       DOUBLE PRECISION NOT NULL,
    heading_deg     NUMERIC(5, 2),
    speed_kmph      NUMERIC(6, 2),
    accuracy_m      NUMERIC(8, 2),
    recorded_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_driver_loc_lat CHECK (latitude >= -90 AND latitude <= 90),
    CONSTRAINT chk_driver_loc_lng CHECK (longitude >= -180 AND longitude <= 180),
    CONSTRAINT chk_driver_loc_heading CHECK (heading_deg IS NULL OR (heading_deg >= 0 AND heading_deg <= 360)),
    CONSTRAINT chk_driver_loc_speed_non_neg CHECK (speed_kmph IS NULL OR speed_kmph >= 0),
    CONSTRAINT chk_driver_loc_accuracy_non_neg CHECK (accuracy_m IS NULL OR accuracy_m >= 0)
);

COMMENT ON TABLE public.driver_locations IS 'Driver GPS telemetry. Avoid excessive write frequency; prune historical rows via retention job.';

-- 9. payments (Razorpay orders, captures, refunds — backend writes only)
CREATE TABLE IF NOT EXISTS public.payments (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id              UUID NOT NULL REFERENCES public.bookings(id) ON DELETE RESTRICT,
    customer_id             UUID NOT NULL REFERENCES public.customers(id) ON DELETE RESTRICT,
    amount_inr              NUMERIC(12, 2) NOT NULL,
    currency                CHAR(3) NOT NULL DEFAULT 'INR',
    method                  public.payment_method,
    status                  public.payment_status NOT NULL DEFAULT 'PENDING',
    razorpay_order_id       VARCHAR(100) UNIQUE,
    razorpay_payment_id     VARCHAR(100) UNIQUE,
    signature_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    failure_reason          TEXT,
    paid_at                 TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payments_amount_positive CHECK (amount_inr > 0),
    CONSTRAINT chk_payments_currency_iso CHECK (currency = upper(currency))
);

COMMENT ON TABLE public.payments IS 'Payment ledger containing Razorpay references only. Never writable by browser clients.';

-- 10. driver_earnings (append-oriented payout ledger — backend writes only)
CREATE TABLE IF NOT EXISTS public.driver_earnings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id       UUID NOT NULL REFERENCES public.drivers(id) ON DELETE RESTRICT,
    booking_id      UUID REFERENCES public.bookings(id) ON DELETE SET NULL,
    entry_type      public.earning_entry_type NOT NULL,
    amount_inr      NUMERIC(12, 2) NOT NULL,
    currency        CHAR(3) NOT NULL DEFAULT 'INR',
    description     VARCHAR(300),
    settled_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_driver_earnings_nonzero CHECK (amount_inr <> 0),
    CONSTRAINT chk_driver_earnings_currency_iso CHECK (currency = upper(currency))
);

COMMENT ON TABLE public.driver_earnings IS 'Append-oriented driver payout ledger. Never writable by browser clients.';

-- 11. reviews (one customer rating per completed booking)
CREATE TABLE IF NOT EXISTS public.reviews (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id      UUID NOT NULL UNIQUE REFERENCES public.bookings(id) ON DELETE CASCADE,
    customer_id     UUID NOT NULL REFERENCES public.customers(id) ON DELETE RESTRICT,
    driver_id       UUID NOT NULL REFERENCES public.drivers(id) ON DELETE RESTRICT,
    rating          SMALLINT NOT NULL,
    comment         TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_reviews_rating_range CHECK (rating >= 1 AND rating <= 5)
);

COMMENT ON TABLE public.reviews IS 'One customer-to-driver review per completed booking.';

-- 12. notifications
CREATE TABLE IF NOT EXISTS public.notifications (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_id    UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    booking_id      UUID REFERENCES public.bookings(id) ON DELETE SET NULL,
    channel         public.notification_channel NOT NULL DEFAULT 'IN_APP',
    title           VARCHAR(160) NOT NULL,
    body            TEXT NOT NULL,
    metadata_json   JSONB,
    is_read         BOOLEAN NOT NULL DEFAULT FALSE,
    read_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.notifications IS 'In-app and outbound notifications scoped to recipient_id.';
