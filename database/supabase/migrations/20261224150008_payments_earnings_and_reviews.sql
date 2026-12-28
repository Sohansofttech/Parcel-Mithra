-- ============================================================================
-- PARCEL MITHRA — Canonical Supabase CLI Migration 08/12
-- File: 20261224150008_payments_earnings_and_reviews.sql
-- Scope: payments, payment_refunds, payment_webhook_events,
--        driver_earnings (reconciled from 12-table), reviews (reconciled) (5 tables)
-- Note: Never store raw card numbers, CVVs, or UPI PINs.
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.payments (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id              UUID NOT NULL REFERENCES public.bookings(id) ON DELETE RESTRICT,
    customer_id             UUID NOT NULL REFERENCES public.customer_profiles(id) ON DELETE RESTRICT,
    amount_inr              NUMERIC(12, 2) NOT NULL CHECK (amount_inr > 0),
    currency                CHAR(3) NOT NULL DEFAULT 'INR' CHECK (currency = upper(currency)),
    payment_method          public.payment_method,
    status                  public.payment_status NOT NULL DEFAULT 'PENDING',
    razorpay_order_id       VARCHAR(100) UNIQUE,
    razorpay_payment_id     VARCHAR(100) UNIQUE,
    signature_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    failure_reason          TEXT,
    paid_at                 TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.payment_refunds (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id              UUID NOT NULL REFERENCES public.payments(id) ON DELETE RESTRICT,
    razorpay_refund_id      VARCHAR(100) UNIQUE,
    amount_inr              NUMERIC(12, 2) NOT NULL CHECK (amount_inr > 0),
    status                  VARCHAR(24) NOT NULL DEFAULT 'INITIATED'
                            CHECK (status IN ('INITIATED', 'PROCESSED', 'FAILED')),
    reason                  TEXT NOT NULL,
    initiated_by            UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    processed_at            TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Backend-only deduplicated webhook log (written after Razorpay HMAC verification)
CREATE TABLE IF NOT EXISTS public.payment_webhook_events (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    provider                VARCHAR(40) NOT NULL DEFAULT 'RAZORPAY',
    external_event_id       VARCHAR(120) NOT NULL UNIQUE,
    event_type              VARCHAR(80) NOT NULL,
    signature_valid         BOOLEAN NOT NULL,
    payload                 JSONB NOT NULL,
    processed               BOOLEAN NOT NULL DEFAULT FALSE,
    processed_at            TIMESTAMPTZ,
    error_message           TEXT,
    received_at             TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Reconciled from 12-table baseline: append-oriented driver payout ledger
CREATE TABLE IF NOT EXISTS public.driver_earnings (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id               UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE RESTRICT,
    booking_id              UUID REFERENCES public.bookings(id) ON DELETE SET NULL,
    entry_type              public.earning_entry_type NOT NULL,
    amount_inr              NUMERIC(12, 2) NOT NULL CHECK (amount_inr <> 0),
    currency                CHAR(3) NOT NULL DEFAULT 'INR' CHECK (currency = upper(currency)),
    description             VARCHAR(300),
    settled_at              TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Reconciled from 12-table baseline: one customer-to-driver rating per completed booking
CREATE TABLE IF NOT EXISTS public.reviews (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id              UUID NOT NULL UNIQUE REFERENCES public.bookings(id) ON DELETE CASCADE,
    customer_id             UUID NOT NULL REFERENCES public.customer_profiles(id) ON DELETE RESTRICT,
    driver_id               UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE RESTRICT,
    rating                  SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment                 TEXT,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
