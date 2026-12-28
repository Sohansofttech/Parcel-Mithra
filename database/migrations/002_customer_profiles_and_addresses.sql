-- ============================================================================
-- PARCEL MITHRA — Migration 002: Customer Profiles & Saved Addresses
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.customer_profiles (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             UUID NOT NULL UNIQUE REFERENCES public.profiles(id) ON DELETE CASCADE,
    customer_type       VARCHAR(20) NOT NULL DEFAULT 'INDIVIDUAL'
                        CHECK (customer_type IN ('INDIVIDUAL', 'BUSINESS')),
    company_name        VARCHAR(200),
    gst_number          VARCHAR(15)
                        CHECK (gst_number IS NULL OR char_length(gst_number) = 15),
    billing_address     TEXT,
    default_city        VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DROP TRIGGER IF EXISTS trg_customer_profiles_updated_at ON public.customer_profiles;
CREATE TRIGGER trg_customer_profiles_updated_at
    BEFORE UPDATE ON public.customer_profiles
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

CREATE TABLE IF NOT EXISTS public.customer_addresses (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id         UUID NOT NULL REFERENCES public.customer_profiles(id) ON DELETE CASCADE,
    label               VARCHAR(60) NOT NULL,
    address_line        TEXT NOT NULL,
    landmark            VARCHAR(200),
    city                VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    state               VARCHAR(80) NOT NULL DEFAULT 'Karnataka',
    postal_code         VARCHAR(10),
    contact_name        VARCHAR(150),
    contact_phone       VARCHAR(20),
    latitude            DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude           DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    google_place_id     VARCHAR(255),
    is_default          BOOLEAN NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DROP TRIGGER IF EXISTS trg_customer_addresses_updated_at ON public.customer_addresses;
CREATE TRIGGER trg_customer_addresses_updated_at
    BEFORE UPDATE ON public.customer_addresses
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();
