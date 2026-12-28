-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 05/12
-- File: 20261224150005_fleet_and_zones.sql
-- Scope: vehicle_categories, vehicles, vehicle_documents, service_zones,
--        service_zone_coverage (5 tables)
-- ============================================================================

-- PARCEL MITHRA supports TWO-WHEELER delivery vehicles ONLY:
--   MOTORCYCLE, SCOOTER, ELECTRIC_TWO_WHEELER (max payload <= 50 kg).
CREATE TABLE IF NOT EXISTS public.vehicle_categories (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(40) NOT NULL UNIQUE
                            CHECK (code IN ('MOTORCYCLE', 'SCOOTER', 'ELECTRIC_TWO_WHEELER')),
    display_name            VARCHAR(100) NOT NULL,
    description             TEXT,
    max_payload_kg          NUMERIC(10, 2) NOT NULL
                            CHECK (max_payload_kg > 0 AND max_payload_kg <= 50.00),
    cargo_length_ft         NUMERIC(6, 2) CHECK (cargo_length_ft IS NULL OR cargo_length_ft > 0),
    cargo_width_ft          NUMERIC(6, 2) CHECK (cargo_width_ft IS NULL OR cargo_width_ft > 0),
    cargo_height_ft         NUMERIC(6, 2) CHECK (cargo_height_ft IS NULL OR cargo_height_ft > 0),
    sort_order              SMALLINT NOT NULL DEFAULT 0,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.vehicle_categories IS 'Approved two-wheeler delivery categories only: MOTORCYCLE, SCOOTER, ELECTRIC_TWO_WHEELER.';

CREATE TABLE IF NOT EXISTS public.vehicles (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE RESTRICT,
    category_id             UUID NOT NULL REFERENCES public.vehicle_categories(id) ON DELETE RESTRICT,
    registration_number     VARCHAR(25) NOT NULL UNIQUE,
    make                    VARCHAR(80),
    model                   VARCHAR(80),
    manufacture_year        SMALLINT CHECK (manufacture_year IS NULL OR manufacture_year BETWEEN 1995 AND 2035),
    payload_capacity_kg     NUMERIC(10, 2) NOT NULL
                            CHECK (payload_capacity_kg > 0 AND payload_capacity_kg <= 50.00),
    compliance_status       public.kyc_status NOT NULL DEFAULT 'PENDING',
    is_available            BOOLEAN NOT NULL DEFAULT FALSE,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.vehicles IS 'Registered two-wheeler delivery vehicles only (max payload 50 kg).';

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
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_vehicle_doc_rejection_reason CHECK (
        verification_status <> 'REJECTED' OR (rejection_reason IS NOT NULL AND char_length(btrim(rejection_reason)) >= 5)
    ),
    CONSTRAINT chk_vehicle_doc_review_consistency CHECK (
        verification_status <> 'APPROVED' OR reviewed_at IS NOT NULL
    )
);

CREATE TABLE IF NOT EXISTS public.service_zones (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                VARCHAR(40) NOT NULL UNIQUE,
    name                VARCHAR(120) NOT NULL,
    city                VARCHAR(80) NOT NULL DEFAULT 'Bengaluru',
    state               VARCHAR(80) NOT NULL DEFAULT 'Karnataka',
    center_latitude     DOUBLE PRECISION NOT NULL CHECK (center_latitude BETWEEN -90 AND 90),
    center_longitude    DOUBLE PRECISION NOT NULL CHECK (center_longitude BETWEEN -180 AND 180),
    radius_km           NUMERIC(6, 2) CHECK (radius_km IS NULL OR radius_km > 0),
    boundary_geojson    JSONB,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.service_zone_coverage (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    service_zone_id         UUID NOT NULL REFERENCES public.service_zones(id) ON DELETE CASCADE,
    vehicle_category_id     UUID NOT NULL REFERENCES public.vehicle_categories(id) ON DELETE CASCADE,
    is_enabled              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_zone_category UNIQUE (service_zone_id, vehicle_category_id)
);
