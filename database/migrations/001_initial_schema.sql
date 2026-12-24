-- ============================================================================
-- Loadline Logistics Platform — Initial Schema Migration (DRAFT)
-- Target: Supabase PostgreSQL (PostgreSQL 15+)
--
-- IMPORTANT:
--   - Do NOT execute automatically against any existing Supabase database.
--   - Review every table, constraint, enum, and index before applying manually.
--   - All timestamps use TIMESTAMPTZ in UTC.
--   - All monetary values use NUMERIC(12, 2) in INR.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ----------------------------------------------------------------------------
-- Enums / Domain Types
-- ----------------------------------------------------------------------------
CREATE TYPE user_role AS ENUM ('CUSTOMER', 'DRIVER', 'SUPER_ADMIN');
CREATE TYPE account_status AS ENUM ('ACTIVE', 'PENDING_VERIFICATION', 'SUSPENDED', 'DEACTIVATED');
CREATE TYPE kyc_status AS ENUM ('NOT_SUBMITTED', 'PENDING', 'APPROVED', 'REJECTED');
CREATE TYPE driver_availability AS ENUM ('OFFLINE', 'ONLINE', 'ON_TRIP');
CREATE TYPE vehicle_category AS ENUM (
    'TWO_WHEELER',
    'THREE_WHEELER',
    'MINI_TRUCK_7FT',
    'MINI_TRUCK_8FT',
    'PICKUP_14FT'
);
CREATE TYPE location_stop_type AS ENUM ('PICKUP', 'WAYPOINT', 'DROP');
CREATE TYPE booking_status AS ENUM (
    'DRAFT',
    'REQUESTED',
    'SEARCHING_DRIVER',
    'DRIVER_ASSIGNED',
    'DRIVER_ARRIVED_PICKUP',
    'LOADING',
    'IN_TRANSIT',
    'ARRIVED_DROP',
    'COMPLETED',
    'CANCELLED_BY_CUSTOMER',
    'CANCELLED_BY_DRIVER',
    'CANCELLED_BY_ADMIN',
    'EXPIRED'
);
CREATE TYPE payment_status AS ENUM ('PENDING', 'AUTHORIZED', 'CAPTURED', 'FAILED', 'REFUNDED', 'PARTIALLY_REFUNDED');
CREATE TYPE payment_method AS ENUM ('RAZORPAY_UPI', 'RAZORPAY_CARD', 'RAZORPAY_NETBANKING', 'CASH_ON_DELIVERY', 'WALLET');
CREATE TYPE earning_entry_type AS ENUM ('TRIP_PAYOUT', 'PLATFORM_COMMISSION', 'BONUS', 'ADJUSTMENT', 'PENALTY', 'WITHDRAWAL');
CREATE TYPE notification_channel AS ENUM ('IN_APP', 'SMS', 'EMAIL', 'PUSH');

-- ----------------------------------------------------------------------------
-- Shared trigger function for updated_at maintenance
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- ----------------------------------------------------------------------------
-- 1. profiles (1:1 anchor to Supabase auth.users.id)
-- ----------------------------------------------------------------------------
CREATE TABLE profiles (
    id              UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    role            user_role NOT NULL DEFAULT 'CUSTOMER',
    full_name       VARCHAR(150) NOT NULL,
    email           VARCHAR(255) UNIQUE,
    phone_e164      VARCHAR(20) UNIQUE,
    avatar_url      TEXT,
    status          account_status NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_profiles_role ON profiles(role);
CREATE INDEX idx_profiles_status ON profiles(status);

CREATE TRIGGER trg_profiles_updated_at
    BEFORE UPDATE ON profiles
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ----------------------------------------------------------------------------
-- 2. customers
-- ----------------------------------------------------------------------------
CREATE TABLE customers (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    profile_id          UUID NOT NULL UNIQUE REFERENCES profiles(id) ON DELETE CASCADE,
    company_name        VARCHAR(200),
    gst_number          VARCHAR(15),
    billing_address     TEXT,
    default_city        VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_customers_gst_length CHECK (gst_number IS NULL OR char_length(gst_number) = 15)
);

CREATE TRIGGER trg_customers_updated_at
    BEFORE UPDATE ON customers
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ----------------------------------------------------------------------------
-- 3. drivers
-- ----------------------------------------------------------------------------
CREATE TABLE drivers (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    profile_id              UUID NOT NULL UNIQUE REFERENCES profiles(id) ON DELETE CASCADE,
    license_number          VARCHAR(40) UNIQUE,
    license_expiry_date     DATE,
    license_doc_path        TEXT,
    kyc_status              kyc_status NOT NULL DEFAULT 'NOT_SUBMITTED',
    kyc_verified_by         UUID REFERENCES profiles(id) ON DELETE SET NULL,
    kyc_verified_at         TIMESTAMPTZ,
    availability_status     driver_availability NOT NULL DEFAULT 'OFFLINE',
    rating_avg              NUMERIC(3, 2) NOT NULL DEFAULT 0.00,
    completed_trips_count   INTEGER NOT NULL DEFAULT 0,
    operating_city          VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_drivers_rating_range CHECK (rating_avg >= 0 AND rating_avg <= 5),
    CONSTRAINT chk_drivers_trips_non_negative CHECK (completed_trips_count >= 0)
);

CREATE INDEX idx_drivers_availability_city ON drivers(operating_city, availability_status)
    WHERE kyc_status = 'APPROVED';
CREATE INDEX idx_drivers_kyc_status ON drivers(kyc_status);

CREATE TRIGGER trg_drivers_updated_at
    BEFORE UPDATE ON drivers
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ----------------------------------------------------------------------------
-- 4. vehicles
-- ----------------------------------------------------------------------------
CREATE TABLE vehicles (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES drivers(id) ON DELETE RESTRICT,
    category                vehicle_category NOT NULL,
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
    CONSTRAINT chk_vehicles_capacity_positive CHECK (payload_capacity_kg > 0)
);

CREATE INDEX idx_vehicles_driver_id ON vehicles(driver_id);
CREATE INDEX idx_vehicles_category_active ON vehicles(category, is_active);

CREATE TRIGGER trg_vehicles_updated_at
    BEFORE UPDATE ON vehicles
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ----------------------------------------------------------------------------
-- 5. fare_rules
-- ----------------------------------------------------------------------------
CREATE TABLE fare_rules (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    city                    VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    vehicle_category        vehicle_category NOT NULL,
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

CREATE INDEX idx_fare_rules_lookup ON fare_rules(city, vehicle_category, is_active);

CREATE TRIGGER trg_fare_rules_updated_at
    BEFORE UPDATE ON fare_rules
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ----------------------------------------------------------------------------
-- 6. bookings
-- ----------------------------------------------------------------------------
CREATE TABLE bookings (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_number          VARCHAR(32) NOT NULL UNIQUE,
    customer_id             UUID NOT NULL REFERENCES customers(id) ON DELETE RESTRICT,
    driver_id               UUID REFERENCES drivers(id) ON DELETE SET NULL,
    vehicle_id              UUID REFERENCES vehicles(id) ON DELETE SET NULL,
    vehicle_category        vehicle_category NOT NULL,
    fare_rule_id            UUID REFERENCES fare_rules(id) ON DELETE SET NULL,
    status                  booking_status NOT NULL DEFAULT 'DRAFT',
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
    CONSTRAINT chk_bookings_distance_non_neg CHECK (estimated_distance_km IS NULL OR estimated_distance_km >= 0),
    CONSTRAINT chk_bookings_fare_non_neg CHECK (
        (estimated_fare_inr IS NULL OR estimated_fare_inr >= 0)
        AND (final_fare_inr IS NULL OR final_fare_inr >= 0)
    )
);

CREATE INDEX idx_bookings_customer_created ON bookings(customer_id, created_at DESC);
CREATE INDEX idx_bookings_driver_status ON bookings(driver_id, status);
CREATE INDEX idx_bookings_status_city ON bookings(city, status, created_at DESC);

CREATE TRIGGER trg_bookings_updated_at
    BEFORE UPDATE ON bookings
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ----------------------------------------------------------------------------
-- 7. booking_locations (ordered pickup, waypoint, and drop stops)
-- ----------------------------------------------------------------------------
CREATE TABLE booking_locations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id      UUID NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    stop_type       location_stop_type NOT NULL,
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
    CONSTRAINT chk_booking_loc_lat CHECK (latitude >= -90 AND latitude <= 90),
    CONSTRAINT chk_booking_loc_lng CHECK (longitude >= -180 AND longitude <= 180)
);

CREATE INDEX idx_booking_locations_booking_id ON booking_locations(booking_id);

CREATE TRIGGER trg_booking_locations_updated_at
    BEFORE UPDATE ON booking_locations
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ----------------------------------------------------------------------------
-- 8. driver_locations (latest GPS coordinate per driver + trip reference)
-- ----------------------------------------------------------------------------
CREATE TABLE driver_locations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id       UUID NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
    booking_id      UUID REFERENCES bookings(id) ON DELETE SET NULL,
    latitude        DOUBLE PRECISION NOT NULL,
    longitude       DOUBLE PRECISION NOT NULL,
    heading_deg     NUMERIC(5, 2),
    speed_kmph      NUMERIC(6, 2),
    accuracy_m      NUMERIC(8, 2),
    recorded_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_driver_loc_lat CHECK (latitude >= -90 AND latitude <= 90),
    CONSTRAINT chk_driver_loc_lng CHECK (longitude >= -180 AND longitude <= 180)
);

CREATE INDEX idx_driver_locations_driver_recorded ON driver_locations(driver_id, recorded_at DESC);
CREATE INDEX idx_driver_locations_booking_recorded ON driver_locations(booking_id, recorded_at DESC)
    WHERE booking_id IS NOT NULL;

CREATE TRIGGER trg_driver_locations_updated_at
    BEFORE UPDATE ON driver_locations
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ----------------------------------------------------------------------------
-- 9. payments (Razorpay orders, captures, refunds)
-- ----------------------------------------------------------------------------
CREATE TABLE payments (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id              UUID NOT NULL REFERENCES bookings(id) ON DELETE RESTRICT,
    customer_id             UUID NOT NULL REFERENCES customers(id) ON DELETE RESTRICT,
    amount_inr              NUMERIC(12, 2) NOT NULL,
    currency                CHAR(3) NOT NULL DEFAULT 'INR',
    method                  payment_method,
    status                  payment_status NOT NULL DEFAULT 'PENDING',
    razorpay_order_id       VARCHAR(100) UNIQUE,
    razorpay_payment_id     VARCHAR(100) UNIQUE,
    signature_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    failure_reason          TEXT,
    paid_at                 TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payments_amount_positive CHECK (amount_inr > 0)
);

CREATE INDEX idx_payments_booking_id ON payments(booking_id);
CREATE INDEX idx_payments_customer_status ON payments(customer_id, status);

CREATE TRIGGER trg_payments_updated_at
    BEFORE UPDATE ON payments
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ----------------------------------------------------------------------------
-- 10. driver_earnings (append-oriented payout ledger)
-- ----------------------------------------------------------------------------
CREATE TABLE driver_earnings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id       UUID NOT NULL REFERENCES drivers(id) ON DELETE RESTRICT,
    booking_id      UUID REFERENCES bookings(id) ON DELETE SET NULL,
    entry_type      earning_entry_type NOT NULL,
    amount_inr      NUMERIC(12, 2) NOT NULL,
    currency        CHAR(3) NOT NULL DEFAULT 'INR',
    description     VARCHAR(300),
    settled_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_driver_earnings_driver_created ON driver_earnings(driver_id, created_at DESC);
CREATE INDEX idx_driver_earnings_booking_id ON driver_earnings(booking_id);

CREATE TRIGGER trg_driver_earnings_updated_at
    BEFORE UPDATE ON driver_earnings
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ----------------------------------------------------------------------------
-- 11. reviews
-- ----------------------------------------------------------------------------
CREATE TABLE reviews (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id      UUID NOT NULL UNIQUE REFERENCES bookings(id) ON DELETE CASCADE,
    customer_id     UUID NOT NULL REFERENCES customers(id) ON DELETE RESTRICT,
    driver_id       UUID NOT NULL REFERENCES drivers(id) ON DELETE RESTRICT,
    rating          SMALLINT NOT NULL,
    comment         TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_reviews_rating_range CHECK (rating >= 1 AND rating <= 5)
);

CREATE INDEX idx_reviews_driver_id ON reviews(driver_id, created_at DESC);

CREATE TRIGGER trg_reviews_updated_at
    BEFORE UPDATE ON reviews
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ----------------------------------------------------------------------------
-- 12. notifications
-- ----------------------------------------------------------------------------
CREATE TABLE notifications (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_id    UUID NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    booking_id      UUID REFERENCES bookings(id) ON DELETE SET NULL,
    channel         notification_channel NOT NULL DEFAULT 'IN_APP',
    title           VARCHAR(160) NOT NULL,
    body            TEXT NOT NULL,
    metadata_json   JSONB,
    is_read         BOOLEAN NOT NULL DEFAULT FALSE,
    read_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notifications_recipient_unread ON notifications(recipient_id, is_read, created_at DESC);

CREATE TRIGGER trg_notifications_updated_at
    BEFORE UPDATE ON notifications
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
