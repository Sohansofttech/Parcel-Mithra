-- ============================================================================
-- PARCEL MITHRA — Migration 003: Driver Profiles, Documents & Verifications
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- ============================================================================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'kyc_status') THEN
        CREATE TYPE public.kyc_status AS ENUM ('NOT_SUBMITTED', 'PENDING', 'APPROVED', 'REJECTED');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'driver_availability') THEN
        CREATE TYPE public.driver_availability AS ENUM ('OFFLINE', 'ONLINE', 'ON_TRIP');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'driver_document_type') THEN
        CREATE TYPE public.driver_document_type AS ENUM (
            'DRIVING_LICENSE_FRONT',
            'DRIVING_LICENSE_BACK',
            'AADHAAR_MASKED',
            'PAN_CARD',
            'SELFIE_LIVE',
            'POLICE_VERIFICATION',
            'BANK_PROOF'
        );
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS public.driver_profiles (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                 UUID NOT NULL UNIQUE REFERENCES public.profiles(id) ON DELETE CASCADE,
    license_number          VARCHAR(40) UNIQUE,
    license_expiry_date     DATE,
    kyc_status              public.kyc_status NOT NULL DEFAULT 'NOT_SUBMITTED',
    availability_status     public.driver_availability NOT NULL DEFAULT 'OFFLINE',
    operating_city          VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    rating_avg              NUMERIC(3, 2) NOT NULL DEFAULT 0.00 CHECK (rating_avg BETWEEN 0 AND 5),
    completed_trips_count   INTEGER NOT NULL DEFAULT 0 CHECK (completed_trips_count >= 0),
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DROP TRIGGER IF EXISTS trg_driver_profiles_updated_at ON public.driver_profiles;
CREATE TRIGGER trg_driver_profiles_updated_at
    BEFORE UPDATE ON public.driver_profiles
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

-- Private storage paths only — never public URLs
CREATE TABLE IF NOT EXISTS public.driver_documents (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE CASCADE,
    document_type           public.driver_document_type NOT NULL,
    storage_bucket          VARCHAR(80) NOT NULL DEFAULT 'driver-documents',
    storage_path            TEXT NOT NULL UNIQUE,
    mime_type               VARCHAR(100) NOT NULL,
    file_size_bytes         BIGINT NOT NULL CHECK (file_size_bytes > 0 AND file_size_bytes <= 10485760),
    expiry_date             DATE,
    verification_status     public.kyc_status NOT NULL DEFAULT 'PENDING',
    rejection_reason        TEXT,
    reviewed_by             UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    reviewed_at             TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_driver_doc_rejection_reason CHECK (
        verification_status <> 'REJECTED' OR (rejection_reason IS NOT NULL AND length(trim(rejection_reason)) >= 5)
    )
);

DROP TRIGGER IF EXISTS trg_driver_documents_updated_at ON public.driver_documents;
CREATE TRIGGER trg_driver_documents_updated_at
    BEFORE UPDATE ON public.driver_documents
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

-- Immutable verification history / KYC audit trail per driver submission
CREATE TABLE IF NOT EXISTS public.driver_verifications (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE CASCADE,
    document_id             UUID REFERENCES public.driver_documents(id) ON DELETE SET NULL,
    previous_status         public.kyc_status NOT NULL,
    new_status              public.kyc_status NOT NULL,
    reason                  TEXT,
    reviewed_by             UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    reviewed_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_driver_verif_reject_reason CHECK (
        new_status <> 'REJECTED' OR (reason IS NOT NULL AND length(trim(reason)) >= 5)
    )
);
