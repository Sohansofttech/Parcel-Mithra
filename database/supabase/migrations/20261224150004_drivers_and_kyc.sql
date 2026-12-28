-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 04/12
-- File: 20261224150004_drivers_and_kyc.sql
-- Scope: driver_profiles, driver_documents, driver_verifications (3 tables)
-- ============================================================================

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
        verification_status <> 'REJECTED' OR (rejection_reason IS NOT NULL AND char_length(btrim(rejection_reason)) >= 5)
    ),
    CONSTRAINT chk_driver_doc_review_consistency CHECK (
        verification_status <> 'APPROVED' OR reviewed_at IS NOT NULL
    )
);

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
        new_status <> 'REJECTED' OR (reason IS NOT NULL AND char_length(btrim(reason)) >= 5)
    )
);
