-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 01/12
-- File: 20261224150001_schemas_extensions_and_types.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: CANONICAL 35-TABLE DESIGN — NOT YET EXECUTED ON PRODUCTION
--
-- Scope:
--   - Create non-exposed `private` schema for internal security helpers.
--   - Enable `pgcrypto` extension for UUID generation support.
--   - Define 12 canonical PostgreSQL ENUM types in `public`.
--     (notifications.channel stays VARCHAR(20)+CHECK for Java JDBC compatibility.)
-- ============================================================================

CREATE SCHEMA IF NOT EXISTS private;
REVOKE ALL ON SCHEMA private FROM PUBLIC, anon, authenticated;

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'app_role' AND n.nspname = 'public') THEN
        CREATE TYPE public.app_role AS ENUM ('CUSTOMER', 'DRIVER', 'SUPER_ADMIN');
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'account_status' AND n.nspname = 'public') THEN
        CREATE TYPE public.account_status AS ENUM ('ACTIVE', 'PENDING_VERIFICATION', 'SUSPENDED', 'DEACTIVATED');
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'kyc_status' AND n.nspname = 'public') THEN
        CREATE TYPE public.kyc_status AS ENUM ('NOT_SUBMITTED', 'PENDING', 'APPROVED', 'REJECTED');
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'driver_availability' AND n.nspname = 'public') THEN
        CREATE TYPE public.driver_availability AS ENUM ('OFFLINE', 'ONLINE', 'ON_TRIP');
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'driver_document_type' AND n.nspname = 'public') THEN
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

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'booking_status' AND n.nspname = 'public') THEN
        CREATE TYPE public.booking_status AS ENUM (
            'DRAFT',
            'REQUESTED',
            'SEARCHING_DRIVER',
            'DRIVER_ASSIGNED',
            'DRIVER_ARRIVED_PICKUP',
            'LOADING',
            'IN_TRANSIT',
            'ARRIVED_DROP',
            'COMPLETED',
            'CANCELLED_BY_CUSTOMER',
            'CANCELLED_BY_DRIVER',
            'CANCELLED_BY_ADMIN',
            'EXPIRED'
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'booking_stop_type' AND n.nspname = 'public') THEN
        CREATE TYPE public.booking_stop_type AS ENUM ('PICKUP', 'WAYPOINT', 'DROP');
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'payment_status' AND n.nspname = 'public') THEN
        CREATE TYPE public.payment_status AS ENUM (
            'PENDING',
            'AUTHORIZED',
            'CAPTURED',
            'FAILED',
            'REFUNDED',
            'PARTIALLY_REFUNDED'
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'payment_method' AND n.nspname = 'public') THEN
        CREATE TYPE public.payment_method AS ENUM (
            'RAZORPAY_UPI',
            'RAZORPAY_CARD',
            'RAZORPAY_NETBANKING',
            'CASH_ON_DELIVERY',
            'WALLET'
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'earning_entry_type' AND n.nspname = 'public') THEN
        CREATE TYPE public.earning_entry_type AS ENUM (
            'TRIP_PAYOUT',
            'PLATFORM_COMMISSION',
            'BONUS',
            'ADJUSTMENT',
            'PENALTY',
            'WITHDRAWAL'
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'ticket_status' AND n.nspname = 'public') THEN
        CREATE TYPE public.ticket_status AS ENUM ('OPEN', 'IN_PROGRESS', 'WAITING_USER', 'RESOLVED', 'CLOSED');
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'ticket_priority' AND n.nspname = 'public') THEN
        CREATE TYPE public.ticket_priority AS ENUM ('LOW', 'MEDIUM', 'HIGH', 'URGENT');
    END IF;
END $$;
