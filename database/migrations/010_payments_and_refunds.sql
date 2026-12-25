-- ============================================================================
-- PARCEL MITHRA — Migration 010: Payments, Refunds & Webhook Events
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- Note: Never store raw card numbers, CVVs, or UPI PINs.
-- ============================================================================

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'payment_status') THEN
        CREATE TYPE public.payment_status AS ENUM ('PENDING', 'AUTHORIZED', 'CAPTURED', 'FAILED', 'REFUNDED', 'PARTIALLY_REFUNDED');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'payment_method') THEN
        CREATE TYPE public.payment_method AS ENUM ('RAZORPAY_UPI', 'RAZORPAY_CARD', 'RAZORPAY_NETBANKING', 'CASH_ON_DELIVERY', 'WALLET');
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS public.payments (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id              UUID NOT NULL REFERENCES public.bookings(id) ON DELETE RESTRICT,
    customer_id             UUID NOT NULL REFERENCES public.customer_profiles(id) ON DELETE RESTRICT,
    amount_inr              NUMERIC(12, 2) NOT NULL CHECK (amount_inr > 0),
    currency                CHAR(3) NOT NULL DEFAULT 'INR',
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

DROP TRIGGER IF EXISTS trg_payments_updated_at ON public.payments;
CREATE TRIGGER trg_payments_updated_at
    BEFORE UPDATE ON public.payments
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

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

DROP TRIGGER IF EXISTS trg_payment_refunds_updated_at ON public.payment_refunds;
CREATE TRIGGER trg_payment_refunds_updated_at
    BEFORE UPDATE ON public.payment_refunds
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

-- Deduplicated webhook event log (only written by Spring Boot backend after HMAC verification)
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
