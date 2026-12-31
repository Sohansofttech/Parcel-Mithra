# Parcel Mithra — Super Admin Schema Comparison & Migration Plan

> **Branch:** `feature/super-admin-complete-dashboard`
> **Safety Status:** DRAFT FOR REVIEW — **NOT applied automatically** to Supabase.
> **Target:** Canonical PostgreSQL 17 schema under `database/supabase/migrations/` (38 existing tables from `20261224150001`–`20261228150014`).

## 1. Domain-by-Domain Schema Comparison

No existing table is duplicated, dropped, or overwritten.

| Proposed Domain | Existing Table(s) | Decision | Notes |
| --- | --- | --- | --- |
| `support_tickets` | `public.support_tickets` | **Reuse** | Already has `ticket_number`, `requester_id`, `booking_id`, `assigned_to`, `category`, `subject`, `description`, `priority`, `status`, `resolution_notes`, `resolved_at`. |
| `support_ticket_messages` | `public.support_messages` | **Reuse** | Already has `ticket_id`, `sender_id`, `message_body`, `attachment_path`, `is_internal`, `created_at`. |
| `disputes` | `public.disputes` | **Reuse** | Already has `booking_id`, `payment_id`, `raised_by`, `assigned_to`, `reason_code`, `description`, `status`, `resolution_notes`, `resolved_at`. |
| `dispute_evidence` | *(none)* | **Create** | Stores private storage metadata/references for dispute attachments (never public URLs). |
| `dispute_status_history` | *(none)* | **Create** | Append-only dispute transition & internal note audit trail. |
| `pricing_rules` | `public.pricing_rules` | **Reuse + Extend** | Add `rule_name`, `cancellation_charge_inr`, `additional_charge_inr`, `created_by`, `updated_by` (all nullable / safe defaults). |
| `agent_payouts` | `public.driver_payouts`, `public.driver_earnings`, `public.driver_bank_accounts` | **Reuse** | Canonical naming uses `driver_*`. Never duplicate as `agent_payouts`. |
| `platform_notifications` | `public.notifications`, `public.announcements` | **Reuse** | Supports user-targeted notifications and role/zone announcements. |
| `system_settings` | `public.system_settings` | **Reuse** | Non-secret operational configuration only (`setting_key`, `setting_value` JSONB, `is_public`). |
| `admin_audit_logs` | `public.admin_audit_logs` | **Reuse + Extend** | Add `ip_address`, `before_value`, `after_value`, `action_result` + append-only immutability trigger (`private.prevent_admin_audit_log_mutation()`). |
| `admin_dashboard_preferences` | *(none)* | **Create** | Per-admin dashboard layout/date-range/theme preferences. |
| `admin_saved_filters` | *(none)* | **Create** | Per-admin saved filters per module (`USERS`, `BOOKINGS`, `PAYMENTS`, etc.). |
| `report_exports` | *(none)* | **Create** | Tracks CSV report export requests, filters, row counts, and creator for auditability. |

## 2. Two-Wheeler Enforcement & Safety

- Approved categories remain strictly: `MOTORCYCLE` (25 kg), `SCOOTER` (30 kg), `ELECTRIC_TWO_WHEELER` (50 kg).
- Maximum payload cap remains `<= 50.00 kg`.
- Every new table has:
  - UUID primary key (`gen_random_uuid()`)
  - Foreign keys with explicit `ON DELETE` rules
  - `CHECK` constraints
  - Targeted B-tree indexes (including FK indexes)
  - `created_at` / `updated_at` timestamps with `private.set_updated_at()` trigger
  - `REVOKE ALL FROM PUBLIC, anon, authenticated` + least-privilege `GRANT SELECT`
  - Row Level Security (`ENABLE ROW LEVEL SECURITY`) with `(SELECT auth.uid())` and `(SELECT private.is_super_admin())` — zero `auth.role()`, zero `user_metadata`, zero `SECURITY DEFINER` functions in `public`.

## 3. Manual Execution Checklist (Do Not Auto-Run)

1. Confirm a Supabase backup / PITR snapshot exists.
2. Verify prerequisites `20261224150001`–`20261224150012` (and `20261228150014` if driver portal extensions are approved) are applied.
3. Review `database/supabase/migrations/20261229150015_super_admin_dashboard_extensions.sql`.
4. Apply manually on a **staging** branch first and verify RLS + immutability triggers.
5. Never run `database/seeds/dev_super_admin_demo_seed.sql` against production (`nhhfccgxdngwkgklyfhh`).

## 4. Rollback Guidance

All column additions use `ADD COLUMN IF NOT EXISTS` with safe defaults. New tables (`admin_dashboard_preferences`, `admin_saved_filters`, `dispute_evidence`, `dispute_status_history`, `report_exports`) are completely independent of existing booking/payment flows and can be rolled back cleanly if needed (after backing up any operational rows). Do **not** drop `public.admin_audit_logs` or disable its immutability trigger in production.
