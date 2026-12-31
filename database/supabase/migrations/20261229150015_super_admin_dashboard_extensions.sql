-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 15/15
-- File: 20261229150015_super_admin_dashboard_extensions.sql
-- Status: REVIEWED DRAFT — DO NOT APPLY AUTOMATICALLY WITHOUT TEAM APPROVAL
-- Prerequisites: 20261224150001 through 20261224150012 (and 20261228150014 recommended)
--
-- Scope (purely additive, zero duplicate tables):
--   1. Extend public.pricing_rules with rule_name, cancellation/additional charges, actor columns
--   2. Extend public.admin_audit_logs with ip_address, before/after JSONB, action_result
--      + immutable append-only trigger (private.prevent_admin_audit_log_mutation)
--   3. New tables:
--      - public.admin_dashboard_preferences
--      - public.admin_saved_filters
--      - public.dispute_evidence
--      - public.dispute_status_history
--      - public.report_exports
--   4. Indexes, updated_at triggers, least-privilege grants, and RLS policies
-- ============================================================================

-- 1. Extend public.pricing_rules (reusing existing table — no duplicate)
ALTER TABLE public.pricing_rules
    ADD COLUMN IF NOT EXISTS rule_name                VARCHAR(120),
    ADD COLUMN IF NOT EXISTS cancellation_charge_inr  NUMERIC(12, 2) NOT NULL DEFAULT 0.00
        CHECK (cancellation_charge_inr >= 0),
    ADD COLUMN IF NOT EXISTS additional_charge_inr    NUMERIC(12, 2) NOT NULL DEFAULT 0.00
        CHECK (additional_charge_inr >= 0),
    ADD COLUMN IF NOT EXISTS created_by               UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS updated_by               UUID REFERENCES public.profiles(id) ON DELETE SET NULL;

-- 2. Extend public.admin_audit_logs (reusing existing table — append-only)
ALTER TABLE public.admin_audit_logs
    ADD COLUMN IF NOT EXISTS ip_address     VARCHAR(64),
    ADD COLUMN IF NOT EXISTS before_value   JSONB,
    ADD COLUMN IF NOT EXISTS after_value    JSONB,
    ADD COLUMN IF NOT EXISTS action_result  VARCHAR(24) NOT NULL DEFAULT 'SUCCESS'
        CHECK (action_result IN ('SUCCESS', 'FAILED', 'DENIED'));

-- Append-only immutability guard in non-exposed private schema
CREATE OR REPLACE FUNCTION private.prevent_admin_audit_log_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
    RAISE EXCEPTION 'admin_audit_logs is immutable: % operations are prohibited.', TG_OP
        USING ERRCODE = '42501';
END;
$$;

REVOKE ALL ON FUNCTION private.prevent_admin_audit_log_mutation() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_admin_audit_logs_immutable_row ON public.admin_audit_logs;
CREATE TRIGGER trg_admin_audit_logs_immutable_row
    BEFORE UPDATE OR DELETE ON public.admin_audit_logs
    FOR EACH ROW EXECUTE FUNCTION private.prevent_admin_audit_log_mutation();

DROP TRIGGER IF EXISTS trg_admin_audit_logs_immutable_truncate ON public.admin_audit_logs;
CREATE TRIGGER trg_admin_audit_logs_immutable_truncate
    BEFORE TRUNCATE ON public.admin_audit_logs
    FOR EACH STATEMENT EXECUTE FUNCTION private.prevent_admin_audit_log_mutation();

-- Defense-in-depth revokes on audit log mutations
REVOKE INSERT, UPDATE, DELETE, TRUNCATE ON TABLE public.admin_audit_logs FROM PUBLIC, anon, authenticated;

-- 3. New table: public.admin_dashboard_preferences
CREATE TABLE IF NOT EXISTS public.admin_dashboard_preferences (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_user_id       UUID NOT NULL UNIQUE REFERENCES public.profiles(id) ON DELETE CASCADE,
    default_date_range  VARCHAR(24) NOT NULL DEFAULT '30D'
                        CHECK (default_date_range IN ('TODAY', '7D', '30D', '90D', 'YTD')),
    sidebar_collapsed   BOOLEAN NOT NULL DEFAULT FALSE,
    auto_refresh_sec    INTEGER NOT NULL DEFAULT 30 CHECK (auto_refresh_sec BETWEEN 10 AND 300),
    widget_layout       JSONB NOT NULL DEFAULT '{}'::JSONB,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DROP TRIGGER IF EXISTS trg_admin_dashboard_preferences_updated_at ON public.admin_dashboard_preferences;
CREATE TRIGGER trg_admin_dashboard_preferences_updated_at
    BEFORE UPDATE ON public.admin_dashboard_preferences
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

-- 4. New table: public.admin_saved_filters
CREATE TABLE IF NOT EXISTS public.admin_saved_filters (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_user_id       UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    module_key          VARCHAR(40) NOT NULL
                        CHECK (module_key IN ('USERS', 'AGENTS', 'BOOKINGS', 'PAYMENTS', 'DISPUTES', 'SUPPORT', 'REPORTS', 'AUDIT_LOGS')),
    filter_name         VARCHAR(80) NOT NULL CHECK (char_length(btrim(filter_name)) >= 2),
    filter_payload      JSONB NOT NULL DEFAULT '{}'::JSONB,
    is_default          BOOLEAN NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_admin_saved_filter_name UNIQUE (admin_user_id, module_key, filter_name)
);

CREATE INDEX IF NOT EXISTS idx_admin_saved_filters_user_module
    ON public.admin_saved_filters(admin_user_id, module_key);

DROP TRIGGER IF EXISTS trg_admin_saved_filters_updated_at ON public.admin_saved_filters;
CREATE TRIGGER trg_admin_saved_filters_updated_at
    BEFORE UPDATE ON public.admin_saved_filters
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

-- 5. New table: public.dispute_evidence (private storage metadata only)
CREATE TABLE IF NOT EXISTS public.dispute_evidence (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    dispute_id          UUID NOT NULL REFERENCES public.disputes(id) ON DELETE CASCADE,
    uploaded_by         UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    storage_bucket      VARCHAR(80) NOT NULL DEFAULT 'booking-attachments',
    storage_path        TEXT NOT NULL UNIQUE,
    mime_type           VARCHAR(100) NOT NULL,
    file_size_bytes     BIGINT NOT NULL CHECK (file_size_bytes > 0 AND file_size_bytes <= 10485760),
    description         VARCHAR(300),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_dispute_evidence_dispute_created
    ON public.dispute_evidence(dispute_id, created_at DESC);

-- 6. New table: public.dispute_status_history (append-only)
CREATE TABLE IF NOT EXISTS public.dispute_status_history (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    dispute_id          UUID NOT NULL REFERENCES public.disputes(id) ON DELETE CASCADE,
    from_status         VARCHAR(24),
    to_status           VARCHAR(24) NOT NULL
                        CHECK (to_status IN ('OPEN', 'UNDER_REVIEW', 'RESOLVED_REFUND', 'RESOLVED_NO_ACTION', 'REJECTED')),
    changed_by          UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    internal_note       TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_dispute_status_history_dispute_created
    ON public.dispute_status_history(dispute_id, created_at DESC);

-- 7. New table: public.report_exports
CREATE TABLE IF NOT EXISTS public.report_exports (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    requested_by        UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    report_type         VARCHAR(40) NOT NULL
                        CHECK (report_type IN ('BOOKINGS', 'REVENUE', 'AGENTS', 'CUSTOMERS', 'CANCELLATIONS', 'PAYMENTS', 'REFUNDS', 'COMMISSION', 'PAYOUTS')),
    export_format       VARCHAR(16) NOT NULL DEFAULT 'CSV'
                        CHECK (export_format IN ('CSV')),
    filter_params       JSONB NOT NULL DEFAULT '{}'::JSONB,
    row_count           INTEGER NOT NULL DEFAULT 0 CHECK (row_count >= 0),
    status              VARCHAR(24) NOT NULL DEFAULT 'COMPLETED'
                        CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_report_exports_requested_created
    ON public.report_exports(requested_by, created_at DESC);

-- 8. Helpful operational indexes on existing tables for Super Admin queries
CREATE INDEX IF NOT EXISTS idx_bookings_created_status
    ON public.bookings(created_at DESC, status);
CREATE INDEX IF NOT EXISTS idx_payments_created_status
    ON public.payments(created_at DESC, status);
CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_action_created
    ON public.admin_audit_logs(action, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_resource_created
    ON public.admin_audit_logs(resource_type, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_trip_locations_booking_recorded
    ON public.trip_locations(booking_id, recorded_at DESC);

-- 9. Least-privilege REVOKE ALL / GRANT SELECT & strict RLS policies
REVOKE ALL ON TABLE
    public.admin_dashboard_preferences,
    public.admin_saved_filters,
    public.dispute_evidence,
    public.dispute_status_history,
    public.report_exports
FROM PUBLIC, anon, authenticated;

GRANT SELECT ON TABLE
    public.admin_dashboard_preferences,
    public.admin_saved_filters,
    public.dispute_evidence,
    public.dispute_status_history,
    public.report_exports
TO authenticated;

-- Admin self-manage policies strictly scoped by auth.uid() + private.is_super_admin()
GRANT INSERT, UPDATE ON TABLE public.admin_dashboard_preferences TO authenticated;
GRANT INSERT, UPDATE, DELETE ON TABLE public.admin_saved_filters TO authenticated;

ALTER TABLE public.admin_dashboard_preferences ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_saved_filters ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.dispute_evidence ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.dispute_status_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.report_exports ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS admin_prefs_select_own ON public.admin_dashboard_preferences;
CREATE POLICY admin_prefs_select_own ON public.admin_dashboard_preferences
    FOR SELECT TO authenticated
    USING ((SELECT auth.uid()) = admin_user_id AND (SELECT private.is_super_admin()));

DROP POLICY IF EXISTS admin_prefs_insert_own ON public.admin_dashboard_preferences;
CREATE POLICY admin_prefs_insert_own ON public.admin_dashboard_preferences
    FOR INSERT TO authenticated
    WITH CHECK ((SELECT auth.uid()) = admin_user_id AND (SELECT private.is_super_admin()));

DROP POLICY IF EXISTS admin_prefs_update_own ON public.admin_dashboard_preferences;
CREATE POLICY admin_prefs_update_own ON public.admin_dashboard_preferences
    FOR UPDATE TO authenticated
    USING ((SELECT auth.uid()) = admin_user_id AND (SELECT private.is_super_admin()))
    WITH CHECK ((SELECT auth.uid()) = admin_user_id AND (SELECT private.is_super_admin()));

DROP POLICY IF EXISTS admin_filters_select_own ON public.admin_saved_filters;
CREATE POLICY admin_filters_select_own ON public.admin_saved_filters
    FOR SELECT TO authenticated
    USING ((SELECT auth.uid()) = admin_user_id AND (SELECT private.is_super_admin()));

DROP POLICY IF EXISTS admin_filters_insert_own ON public.admin_saved_filters;
CREATE POLICY admin_filters_insert_own ON public.admin_saved_filters
    FOR INSERT TO authenticated
    WITH CHECK ((SELECT auth.uid()) = admin_user_id AND (SELECT private.is_super_admin()));

DROP POLICY IF EXISTS admin_filters_update_own ON public.admin_saved_filters;
CREATE POLICY admin_filters_update_own ON public.admin_saved_filters
    FOR UPDATE TO authenticated
    USING ((SELECT auth.uid()) = admin_user_id AND (SELECT private.is_super_admin()))
    WITH CHECK ((SELECT auth.uid()) = admin_user_id AND (SELECT private.is_super_admin()));

DROP POLICY IF EXISTS admin_filters_delete_own ON public.admin_saved_filters;
CREATE POLICY admin_filters_delete_own ON public.admin_saved_filters
    FOR DELETE TO authenticated
    USING ((SELECT auth.uid()) = admin_user_id AND (SELECT private.is_super_admin()));

DROP POLICY IF EXISTS dispute_evidence_select_admin ON public.dispute_evidence;
CREATE POLICY dispute_evidence_select_admin ON public.dispute_evidence
    FOR SELECT TO authenticated
    USING ((SELECT private.is_super_admin()));

DROP POLICY IF EXISTS dispute_history_select_admin ON public.dispute_status_history;
CREATE POLICY dispute_history_select_admin ON public.dispute_status_history
    FOR SELECT TO authenticated
    USING ((SELECT private.is_super_admin()));

DROP POLICY IF EXISTS report_exports_select_admin ON public.report_exports;
CREATE POLICY report_exports_select_admin ON public.report_exports
    FOR SELECT TO authenticated
    USING ((SELECT private.is_super_admin()));
