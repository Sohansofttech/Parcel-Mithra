-- ============================================================================
-- PARCEL MITHRA — Migration 004: Vehicle Categories, Fleet & Documents
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.vehicle_categories (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(40) NOT NULL UNIQUE,
    display_name            VARCHAR(100) NOT NULL,
    description             TEXT,
    max_payload_kg          NUMERIC(10, 2) NOT NULL CHECK (max_payload_kg > 0),
    cargo_length_ft         NUMERIC(6, 2) CHECK (cargo_length_ft IS NULL OR cargo_length_ft > 0),
    cargo_width_ft          NUMERIC(6, 2) CHECK (cargo_width_ft IS NULL OR cargo_width_ft > 0),
    cargo_height_ft         NUMERIC(6, 2) CHECK (cargo_height_ft IS NULL OR cargo_height_ft > 0),
    sort_order              SMALLINT NOT NULL DEFAULT 0,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DROP TRIGGER IF EXISTS trg_vehicle_categories_updated_at ON public.vehicle_categories;
CREATE TRIGGER trg_vehicle_categories_updated_at
    BEFORE UPDATE ON public.vehicle_categories
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

CREATE TABLE IF NOT EXISTS public.vehicles (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE RESTRICT,
    category_id             UUID NOT NULL REFERENCES public.vehicle_categories(id) ON DELETE RESTRICT,
    registration_number     VARCHAR(25) NOT NULL UNIQUE,
    make                    VARCHAR(80),
    model                   VARCHAR(80),
    manufacture_year        SMALLINT CHECK (manufacture_year IS NULL OR manufacture_year BETWEEN 1995 AND 2035),
    payload_capacity_kg     NUMERIC(10, 2) NOT NULL CHECK (payload_capacity_kg > 0),
    compliance_status       public.kyc_status NOT NULL DEFAULT 'PENDING',
    is_available            BOOLEAN NOT NULL DEFAULT FALSE,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DROP TRIGGER IF EXISTS trg_vehicles_updated_at ON public.vehicles;
CREATE TRIGGER trg_vehicles_updated_at
    BEFORE UPDATE ON public.vehicles
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

CREATE TABLE IF NOT EXISTS public.vehicle_documents (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id              UUID NOT NULL REFERENCES public.vehicles(id) ON DELETE CASCADE,
    document_type           VARCHAR(40) NOT NULL CHECK (document_type IN ('RC', 'INSURANCE', 'PERMIT', 'FITNESS', 'PUC')),
    storage_bucket          VARCHAR(80) NOT NULL DEFAULT 'vehicle-documents',
    storage_path            TEXT NOT NULL UNIQUE,
    mime_type               VARCHAR(100) NOT NULL,
    file_size_bytes         BIGINT NOT NULL CHECK (file_size_bytes > 0 AND file_size_bytes <= 10485760),
    expiry_date             DATE,
    verification_status     public.kyc_status NOT NULL DEFAULT 'PENDING',
    rejection_reason        TEXT,
    reviewed_by             UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    reviewed_at             TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DROP TRIGGER IF EXISTS trg_vehicle_documents_updated_at ON public.vehicle_documents;
CREATE TRIGGER trg_vehicle_documents_updated_at
    BEFORE UPDATE ON public.vehicle_documents
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();
