-- ============================================================================
-- PARCEL MITHRA — Supabase CLI Migration 1/5
-- File: 20261224140001_schemas_extensions_and_types.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh, PostgreSQL 17, ap-south-1)
-- Status: REVIEWED — NOT YET EXECUTED ON PRODUCTION
--
-- Scope:
--   - Create non-exposed `private` schema for internal security helpers.
--   - Enable `pgcrypto` extension (if not already enabled).
--   - Define strictly controlled PostgreSQL ENUM types in `public`.
-- ============================================================================

-- Internal schema NOT exposed by Supabase PostgREST Data API
CREATE SCHEMA IF NOT EXISTS private;
REVOKE ALL ON SCHEMA private FROM PUBLIC, anon, authenticated;

-- UUID generation support (PostgreSQL 17 also provides built-in gen_random_uuid())
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- Controlled domain enums (idempotent creation)
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'user_role' AND n.nspname = 'public') THEN
        CREATE TYPE public.user_role AS ENUM ('CUSTOMER', 'DRIVER', 'SUPER_ADMIN');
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

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'vehicle_category' AND n.nspname = 'public') THEN
        CREATE TYPE public.vehicle_category AS ENUM (
            'TWO_WHEELER',
            'THREE_WHEELER',
            'MINI_TRUCK_7FT',
            'MINI_TRUCK_8FT',
            'PICKUP_14FT'
        );
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'location_stop_type' AND n.nspname = 'public') THEN
        CREATE TYPE public.location_stop_type AS ENUM ('PICKUP', 'WAYPOINT', 'DROP');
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

    IF NOT EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace WHERE t.typname = 'notification_channel' AND n.nspname = 'public') THEN
        CREATE TYPE public.notification_channel AS ENUM ('IN_APP', 'SMS', 'EMAIL', 'PUSH');
    END IF;
END $$;
