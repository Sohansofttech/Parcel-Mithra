# Seed Data (Reserved — No Production Seed Data)

No seed SQL scripts are executed or included for the production Supabase project (`nhhfccgxdngwkgklyfhh`).

## Policy

- **Never** insert fake customers, drivers, bookings, payments, or personal data into production.
- **Never** hardcode credentials, tokens, or `SUPER_ADMIN` passwords in seed scripts.
- **Never** promote a user to `SUPER_ADMIN` from a client-side script. Use a trusted server-side process or Supabase Dashboard SQL Editor (updating both `auth.users.raw_app_meta_data` and `public.profiles.role`).

## Planned Non-Production Development Seeds (Optional, Dev/Staging Only)

When a dedicated dev/staging branch is provisioned, reference-only seed scripts may define:
- Approved Bengaluru `pricing_rules` and `vehicle_categories` for **two-wheelers only**: `MOTORCYCLE`, `SCOOTER`, and `ELECTRIC_TWO_WHEELER` (max payload `<= 50.00 kg`). Non-two-wheeler categories (three-wheelers, auto-rickshaws, tempos, mini-trucks, pickups, trucks) are prohibited by database `CHECK` constraints and backend validation.
- Test accounts created explicitly via Supabase Auth test dashboard (with `app_metadata.role` set only in non-prod).
