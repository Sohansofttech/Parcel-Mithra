-- ============================================================================
-- PARCEL MITHRA — Migration 005: Service Zones & Vehicle Coverage
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- ============================================================================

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

DROP TRIGGER IF EXISTS trg_service_zones_updated_at ON public.service_zones;
CREATE TRIGGER trg_service_zones_updated_at
    BEFORE UPDATE ON public.service_zones
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

CREATE TABLE IF NOT EXISTS public.service_zone_coverage (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    service_zone_id         UUID NOT NULL REFERENCES public.service_zones(id) ON DELETE CASCADE,
    vehicle_category_id     UUID NOT NULL REFERENCES public.vehicle_categories(id) ON DELETE CASCADE,
    is_enabled              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_zone_category UNIQUE (service_zone_id, vehicle_category_id)
);

DROP TRIGGER IF EXISTS trg_service_zone_coverage_updated_at ON public.service_zone_coverage;
CREATE TRIGGER trg_service_zone_coverage_updated_at
    BEFORE UPDATE ON public.service_zone_coverage
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();
