-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 14/14
-- File: 20261228150014_driver_portal_extensions.sql
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- Scope:
--   - Additive, idempotent extensions to driver_profiles, vehicles, and bookings.
--   - New tables: driver_bank_accounts, driver_payouts, delivery_proofs.
--   - Least-privilege REVOKE ALL / GRANT SELECT and RLS policies matching
--     20261224150012_rls_policies_and_grants.sql.
-- ============================================================================

-- 1. Extend public.driver_profiles
ALTER TABLE public.driver_profiles
    ADD COLUMN IF NOT EXISTS emergency_contact       VARCHAR(20),
    ADD COLUMN IF NOT EXISTS preferred_language      VARCHAR(60) DEFAULT 'English / Kannada',
    ADD COLUMN IF NOT EXISTS license_class           VARCHAR(16) CHECK (license_class IN ('MCWG', 'MCWOG')),
    ADD COLUMN IF NOT EXISTS government_id_type      VARCHAR(24),
    ADD COLUMN IF NOT EXISTS government_id_masked    VARCHAR(40),
    ADD COLUMN IF NOT EXISTS service_areas           TEXT[] NOT NULL DEFAULT '{}',
    ADD COLUMN IF NOT EXISTS service_radius_km       INTEGER NOT NULL DEFAULT 5 CHECK (service_radius_km BETWEEN 1 AND 30),
    ADD COLUMN IF NOT EXISTS onboarding_submitted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS kyc_rejection_reason    TEXT,
    ADD COLUMN IF NOT EXISTS cash_due_inr            NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS cash_due_limit_inr      NUMERIC(12, 2) NOT NULL DEFAULT 1500.00,
    ADD COLUMN IF NOT EXISTS cash_jobs_blocked       BOOLEAN NOT NULL DEFAULT FALSE;

-- 2. Driver bank & UPI payout accounts (never auto-approved by client)
CREATE TABLE IF NOT EXISTS public.driver_bank_accounts (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL UNIQUE REFERENCES public.driver_profiles(id) ON DELETE CASCADE,
    account_holder_name     VARCHAR(150) NOT NULL,
    bank_name               VARCHAR(120) NOT NULL,
    account_number_masked   VARCHAR(32) NOT NULL,
    ifsc_code               VARCHAR(11) NOT NULL CHECK (ifsc_code ~ '^[A-Z]{4}0[A-Z0-9]{6}$'),
    upi_id                  VARCHAR(100),
    verification_status     public.kyc_status NOT NULL DEFAULT 'PENDING',
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DROP TRIGGER IF EXISTS trg_driver_bank_accounts_updated_at ON public.driver_bank_accounts;
CREATE TRIGGER trg_driver_bank_accounts_updated_at
    BEFORE UPDATE ON public.driver_bank_accounts
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

-- 3. Driver payout settlement history
CREATE TABLE IF NOT EXISTS public.driver_payouts (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE RESTRICT,
    reference_number        VARCHAR(80) NOT NULL UNIQUE,
    amount_inr              NUMERIC(12, 2) NOT NULL CHECK (amount_inr > 0),
    currency                CHAR(3) NOT NULL DEFAULT 'INR' CHECK (currency = upper(currency)),
    bank_account_masked     VARCHAR(32) NOT NULL,
    ifsc_code               VARCHAR(11) NOT NULL,
    status                  VARCHAR(24) NOT NULL DEFAULT 'INITIATED'
                            CHECK (status IN ('INITIATED', 'PROCESSING', 'PROCESSED', 'FAILED')),
    initiated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    settled_at              TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_driver_payouts_driver_created
    ON public.driver_payouts(driver_id, created_at DESC);

-- 4. Extend public.vehicles
ALTER TABLE public.vehicles
    ADD COLUMN IF NOT EXISTS length_ft               NUMERIC(6, 2),
    ADD COLUMN IF NOT EXISTS width_ft                NUMERIC(6, 2),
    ADD COLUMN IF NOT EXISTS height_ft               NUMERIC(6, 2),
    ADD COLUMN IF NOT EXISTS insurance_policy_number VARCHAR(80),
    ADD COLUMN IF NOT EXISTS insurance_expiry_date   DATE;

-- 5. Extend public.bookings
ALTER TABLE public.bookings
    ADD COLUMN IF NOT EXISTS pickup_otp_hash         VARCHAR(128),
    ADD COLUMN IF NOT EXISTS pickup_otp_verified_at  TIMESTAMPTZ;

-- 6. Proof of delivery records
CREATE TABLE IF NOT EXISTS public.delivery_proofs (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id                  UUID NOT NULL UNIQUE REFERENCES public.bookings(id) ON DELETE CASCADE,
    driver_id                   UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE RESTRICT,
    recipient_name              VARCHAR(150) NOT NULL,
    handover_reference          VARCHAR(100),
    photo_storage_bucket        VARCHAR(80) NOT NULL DEFAULT 'booking-attachments',
    photo_storage_path          TEXT,
    signature_storage_path      TEXT,
    cash_collected_confirmed    BOOLEAN NOT NULL DEFAULT FALSE,
    cash_collected_inr          NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (cash_collected_inr >= 0),
    delivered_at                TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_delivery_proofs_driver_delivered
    ON public.delivery_proofs(driver_id, delivered_at DESC);

-- 7. Explicit REVOKE ALL / GRANT SELECT baseline and RLS policies
REVOKE ALL ON TABLE
    public.driver_bank_accounts,
    public.driver_payouts,
    public.delivery_proofs
FROM PUBLIC, anon, authenticated;

GRANT SELECT ON TABLE
    public.driver_bank_accounts,
    public.driver_payouts,
    public.delivery_proofs
TO authenticated;

ALTER TABLE public.driver_bank_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.driver_payouts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.delivery_proofs ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS driver_bank_accounts_select_own_or_admin ON public.driver_bank_accounts;
CREATE POLICY driver_bank_accounts_select_own_or_admin ON public.driver_bank_accounts
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

DROP POLICY IF EXISTS driver_payouts_select_own_or_admin ON public.driver_payouts;
CREATE POLICY driver_payouts_select_own_or_admin ON public.driver_payouts
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

DROP POLICY IF EXISTS delivery_proofs_select_own_or_admin ON public.delivery_proofs;
CREATE POLICY delivery_proofs_select_own_or_admin ON public.delivery_proofs
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );
