# Database Directory

This directory contains **reviewed SQL drafts** for **Supabase PostgreSQL**.

> **Safety Notice:**
> - Migrations in this repository are **NOT** executed automatically by Spring Boot (`spring.jpa.hibernate.ddl-auto=validate`).
> - Do **NOT** execute SQL against any existing Supabase database without explicit review and approval.

## Structure

- `migrations/` — Versioned, forward-only DDL migrations (`001_initial_schema.sql`).
- `policies/` — Draft Supabase Row Level Security (RLS) policies (`001_rls_policies.sql`).
- `seeds/` — Placeholder directory for future non-production reference data (e.g., Bengaluru vehicle classes and initial fare rules).

## Migration Review Checklist

Before applying a migration to Supabase PostgreSQL:
1. Verify all primary keys use `UUID` (`gen_random_uuid()` via `pgcrypto` or built-in PostgreSQL 13+ support).
2. Confirm foreign keys, `ON DELETE` behaviors, and uniqueness constraints.
3. Confirm financial columns use `NUMERIC(12, 2)` (never floating point).
4. Review indexes for Bengaluru dispatch and booking status queries.
5. Apply RLS policies before exposing any table to Supabase PostgREST/Realtime.
