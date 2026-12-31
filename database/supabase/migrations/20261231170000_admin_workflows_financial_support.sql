-- ============================================================================
-- PARCEL MITHRA — Additive Admin Workflows Migration (COD, Bank, Payouts, Support)
-- File: 20261231170000_admin_workflows_financial_support.sql
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
--
-- Prerequisites (must be reviewed, approved, and applied BEFORE this file):
--   1. Core schema: 20261224150001 through 20261224150012
--      (provides `private` schema, private.has_role, private.is_super_admin,
--       enums, profiles, customer_profiles, driver_profiles, vehicles,
--       bookings, support_tickets, support_messages, and base RLS/grants).
--   2. Driver portal extensions: 20261228150014_driver_portal_extensions.sql
--      (REVIEWED DRAFT — must NOT be assumed applied; provides
--       driver_profiles.cash_due_inr, driver_profiles.cash_jobs_blocked,
--       driver_bank_accounts, driver_payouts, and delivery_proofs).
--   3. Chronologically preceding migrations in supabase/migrations/:
--      20261226150013_booking_quote_binding_and_fare_snapshot.sql
--      20261228130001_otp_tracking_and_auth_sessions.sql
--   4. Recommended for full Super Admin dashboard:
--      20261229150015_super_admin_dashboard_extensions.sql (REVIEWED DRAFT).
--
-- Legacy bank account compatibility (DO NOT run automatically):
--   chk_driver_bank_rejection_reason is added as NOT VALID so existing rows
--   remain intact and readable while all new INSERT/UPDATE rows marking a bank
--   account REJECTED must supply a rejection reason (>= 5 trimmed characters).
--   Before validating the constraint on an isolated test DB or target DB, run:
--     SELECT driver_id, verification_status, rejection_reason, updated_at
--     FROM public.driver_bank_accounts
--     WHERE verification_status = 'REJECTED'::public.kyc_status
--       AND (rejection_reason IS NULL OR char_length(btrim(rejection_reason)) < 5);
--   Backfill verified legacy reasons via authorized admin remediation, then run:
--     ALTER TABLE public.driver_bank_accounts
--         VALIDATE CONSTRAINT chk_driver_bank_rejection_reason;
-- ============================================================================

-- 1. Additive audit/workflow columns on existing tables
ALTER TABLE public.driver_profiles
    ADD COLUMN IF NOT EXISTS cash_block_reason TEXT,
    ADD COLUMN IF NOT EXISTS cash_blocked_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS cash_blocked_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL;

ALTER TABLE public.vehicles
    ADD COLUMN IF NOT EXISTS compliance_reviewed_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS compliance_reviewed_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS compliance_rejection_reason TEXT;

ALTER TABLE public.driver_bank_accounts
    ADD COLUMN IF NOT EXISTS rejection_reason TEXT,
    ADD COLUMN IF NOT EXISTS reviewed_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMPTZ;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conrelid = 'public.driver_bank_accounts'::regclass
          AND conname = 'chk_driver_bank_rejection_reason'
    ) THEN
        ALTER TABLE public.driver_bank_accounts
            ADD CONSTRAINT chk_driver_bank_rejection_reason
            CHECK (
                verification_status <> 'REJECTED'::public.kyc_status
                OR (rejection_reason IS NOT NULL AND char_length(btrim(rejection_reason)) >= 5)
            ) NOT VALID;
    END IF;
END $$;

ALTER TABLE public.driver_payouts
    ADD COLUMN IF NOT EXISTS initiated_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS external_transfer_reference VARCHAR(120),
    ADD COLUMN IF NOT EXISTS failure_reason TEXT;

CREATE UNIQUE INDEX IF NOT EXISTS uq_driver_payout_external_transfer_reference
    ON public.driver_payouts(external_transfer_reference)
    WHERE external_transfer_reference IS NOT NULL;

-- 2. Append-only COD settlement ledger
CREATE TABLE IF NOT EXISTS public.driver_cod_settlements (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id           UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE RESTRICT,
    amount_inr          NUMERIC(12, 2) NOT NULL CHECK (amount_inr > 0),
    reference_number    VARCHAR(120) NOT NULL UNIQUE CHECK (char_length(btrim(reference_number)) >= 4),
    reason              VARCHAR(1000) NOT NULL CHECK (char_length(btrim(reason)) >= 5),
    verified_by         UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    settled_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_driver_cod_settlements_driver_settled
    ON public.driver_cod_settlements(driver_id, settled_at DESC);

-- Immutability guard in non-exposed `private` schema (matches migration 15 convention)
CREATE OR REPLACE FUNCTION private.prevent_driver_cod_settlement_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
    RAISE EXCEPTION 'COD settlement history is append-only: % operations are prohibited.', TG_OP
        USING ERRCODE = '42501';
END;
$$;

REVOKE ALL ON FUNCTION private.prevent_driver_cod_settlement_mutation() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_driver_cod_settlements_append_only ON public.driver_cod_settlements;
DROP FUNCTION IF EXISTS public.prevent_driver_cod_settlement_mutation();

CREATE TRIGGER trg_driver_cod_settlements_append_only
    BEFORE UPDATE OR DELETE ON public.driver_cod_settlements
    FOR EACH ROW EXECUTE FUNCTION private.prevent_driver_cod_settlement_mutation();

DROP TRIGGER IF EXISTS trg_driver_cod_settlements_no_truncate ON public.driver_cod_settlements;
CREATE TRIGGER trg_driver_cod_settlements_no_truncate
    BEFORE TRUNCATE ON public.driver_cod_settlements
    FOR EACH STATEMENT EXECUTE FUNCTION private.prevent_driver_cod_settlement_mutation();

REVOKE ALL ON TABLE public.driver_cod_settlements FROM PUBLIC, anon, authenticated;
GRANT SELECT ON TABLE public.driver_cod_settlements TO authenticated;

ALTER TABLE public.driver_cod_settlements ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS driver_cod_settlements_select_own_or_admin ON public.driver_cod_settlements;
CREATE POLICY driver_cod_settlements_select_own_or_admin ON public.driver_cod_settlements
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (SELECT private.is_super_admin())
    );

-- 3. Support tickets: strict column-level INSERT & participant booking ownership
-- Customers and drivers can create tickets only for themselves (and only against
-- a booking they participate in, if booking_id is supplied). Workflow/admin fields
-- keep database defaults and are modified exclusively via the authorized Java API.
REVOKE INSERT, UPDATE, DELETE, TRUNCATE ON public.support_tickets FROM PUBLIC, anon;
REVOKE INSERT ON public.support_tickets FROM authenticated;

GRANT INSERT (
    ticket_number,
    requester_id,
    booking_id,
    category,
    subject,
    description
)
ON public.support_tickets TO authenticated;

DROP POLICY IF EXISTS support_tickets_insert_self ON public.support_tickets;
CREATE POLICY support_tickets_insert_self ON public.support_tickets
    FOR INSERT TO authenticated
    WITH CHECK (
        requester_id = (SELECT auth.uid())
        AND (
            (SELECT private.has_role('CUSTOMER'::public.app_role))
            OR (SELECT private.has_role('DRIVER'::public.app_role))
        )
        AND status = 'OPEN'::public.ticket_status
        AND priority = 'MEDIUM'::public.ticket_priority
        AND assigned_to IS NULL
        AND resolution_notes IS NULL
        AND resolved_at IS NULL
        AND (
            booking_id IS NULL
            OR EXISTS (
                SELECT 1
                FROM public.bookings AS b
                WHERE b.id = support_tickets.booking_id
                  AND (
                      b.customer_id IN (
                          SELECT cp.id
                          FROM public.customer_profiles AS cp
                          WHERE cp.user_id = (SELECT auth.uid())
                      )
                      OR b.driver_id IN (
                          SELECT dp.id
                          FROM public.driver_profiles AS dp
                          WHERE dp.user_id = (SELECT auth.uid())
                      )
                  )
            )
        )
    );

-- Ticket administration remains exclusively on the role-checked Java API.
DROP POLICY IF EXISTS support_tickets_admin_update ON public.support_tickets;
REVOKE UPDATE, DELETE, TRUNCATE ON public.support_tickets FROM authenticated;
REVOKE UPDATE (status, priority, assigned_to, resolution_notes, resolved_at, updated_at)
    ON public.support_tickets FROM authenticated;

-- 4. Support messages: strict column-level INSERT & owner-only non-terminal replies
-- Policy name retained for idempotent drop/recreate; admin replies and internal
-- notes are written exclusively via the authorized Java API.
REVOKE INSERT, UPDATE, DELETE, TRUNCATE ON public.support_messages FROM PUBLIC, anon;
REVOKE INSERT, UPDATE, DELETE, TRUNCATE ON public.support_messages FROM authenticated;

GRANT INSERT (
    ticket_id,
    sender_id,
    message_body
)
ON public.support_messages TO authenticated;

DROP POLICY IF EXISTS support_messages_insert_owner_or_admin ON public.support_messages;
CREATE POLICY support_messages_insert_owner_or_admin ON public.support_messages
    FOR INSERT TO authenticated
    WITH CHECK (
        sender_id = (SELECT auth.uid())
        AND (
            (SELECT private.has_role('CUSTOMER'::public.app_role))
            OR (SELECT private.has_role('DRIVER'::public.app_role))
        )
        AND is_internal = FALSE
        AND attachment_path IS NULL
        AND ticket_id IN (
            SELECT st.id
            FROM public.support_tickets AS st
            WHERE st.requester_id = (SELECT auth.uid())
              AND st.status NOT IN ('RESOLVED'::public.ticket_status, 'CLOSED'::public.ticket_status)
        )
    );
