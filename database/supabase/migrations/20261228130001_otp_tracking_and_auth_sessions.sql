-- ============================================================================
-- PARCEL MITHRA — Additive Supabase Migration (OTP, Sessions, Delivery OTP, Tracking)
-- File: 20261228130001_otp_tracking_and_auth_sessions.sql
-- Status: READY FOR REVIEW — DO NOT RUN ON PRODUCTION WITHOUT APPROVAL
--
-- Scope (ONLY genuinely missing structures — zero duplicate tables):
--   1. public.auth_otp_challenges     (backend-only: phone login OTP + rate limit history)
--   2. public.auth_sessions           (backend-only: hashed refresh tokens + revocation)
--   3. public.delivery_completion_otps (backend-only: salted HMAC hash of drop-off OTP)
--   4. public.booking_tracking_state  (latest real GPS + cached Google Routes ETA)
--   5. Additive profile timestamp columns for verified phone logins
-- ============================================================================

-- 0. Additive column on existing public.profiles (safe idempotent ALTER)
ALTER TABLE public.profiles
    ADD COLUMN IF NOT EXISTS phone_verified_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS last_login_at     TIMESTAMPTZ;

-- 1. Backend-only login OTP challenges & rate-limit audit
CREATE TABLE IF NOT EXISTS public.auth_otp_challenges (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_digits         VARCHAR(10) NOT NULL CHECK (phone_digits ~ '^[6-9][0-9]{9}$'),
    phone_e164           VARCHAR(15) NOT NULL CHECK (phone_e164 ~ '^\+91[6-9][0-9]{9}$'),
    otp_hash             VARCHAR(128),
    otp_salt             VARCHAR(64),
    provider             VARCHAR(32) NOT NULL
                         CHECK (provider IN ('FAST2SMS_SMART_OTP', 'SERVER_HASHED')),
    provider_ref         VARCHAR(160),
    purpose              VARCHAR(24) NOT NULL DEFAULT 'LOGIN'
                         CHECK (purpose IN ('LOGIN')),
    expires_at           TIMESTAMPTZ NOT NULL,
    resend_available_at  TIMESTAMPTZ NOT NULL,
    attempts_count       SMALLINT NOT NULL DEFAULT 0 CHECK (attempts_count >= 0),
    max_attempts         SMALLINT NOT NULL DEFAULT 5 CHECK (max_attempts BETWEEN 1 AND 10),
    verified_at          TIMESTAMPTZ,
    consumed_at          TIMESTAMPTZ,
    request_ip           VARCHAR(64),
    user_agent           VARCHAR(300),
    recaptcha_score      NUMERIC(4, 3) CHECK (recaptcha_score IS NULL OR recaptcha_score BETWEEN 0 AND 1),
    recaptcha_action     VARCHAR(64),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_auth_otp_server_hashed_fields CHECK (
        provider <> 'SERVER_HASHED' OR (otp_hash IS NOT NULL AND otp_salt IS NOT NULL)
    )
);

COMMENT ON TABLE public.auth_otp_challenges IS 'Backend-only mobile OTP challenge log. Never stores plaintext OTPs; zero client grants.';

CREATE INDEX IF NOT EXISTS idx_auth_otp_phone_created
    ON public.auth_otp_challenges (phone_digits, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_auth_otp_ip_created
    ON public.auth_otp_challenges (request_ip, created_at DESC)
    WHERE request_ip IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_auth_otp_active_phone
    ON public.auth_otp_challenges (phone_digits, expires_at DESC)
    WHERE consumed_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_auth_otp_expires_at
    ON public.auth_otp_challenges (expires_at);

-- 2. Backend-only mobile OTP session & refresh token registry
CREATE TABLE IF NOT EXISTS public.auth_sessions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    refresh_token_hash  VARCHAR(128) NOT NULL UNIQUE,
    role_snapshot       public.app_role NOT NULL,
    device_info         VARCHAR(300),
    ip_address          VARCHAR(64),
    expires_at          TIMESTAMPTZ NOT NULL,
    last_used_at        TIMESTAMPTZ,
    revoked_at          TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.auth_sessions IS 'Backend-only refresh token store (SHA-256 hashed). Supports instant revocation on logout and token rotation.';

CREATE INDEX IF NOT EXISTS idx_auth_sessions_user_active
    ON public.auth_sessions (user_id, expires_at DESC)
    WHERE revoked_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_auth_sessions_expires_at
    ON public.auth_sessions (expires_at);

-- 3. Backend-only delivery completion OTP (stores ONLY salted HMAC-SHA256 hash)
CREATE TABLE IF NOT EXISTS public.delivery_completion_otps (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id      UUID NOT NULL REFERENCES public.bookings(id) ON DELETE CASCADE,
    driver_id       UUID REFERENCES public.driver_profiles(id) ON DELETE SET NULL,
    otp_hash        VARCHAR(128) NOT NULL,
    otp_salt        VARCHAR(64) NOT NULL,
    expires_at      TIMESTAMPTZ NOT NULL,
    attempts_count  SMALLINT NOT NULL DEFAULT 0 CHECK (attempts_count >= 0),
    max_attempts    SMALLINT NOT NULL DEFAULT 5 CHECK (max_attempts BETWEEN 1 AND 10),
    verified_at     TIMESTAMPTZ,
    consumed_at     TIMESTAMPTZ,
    generated_by    UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.delivery_completion_otps IS 'Salted HMAC-SHA256 hashes for customer-shared drop-off OTPs. Zero plaintext storage; zero client grants.';

CREATE UNIQUE INDEX IF NOT EXISTS uq_delivery_otp_active_booking
    ON public.delivery_completion_otps (booking_id)
    WHERE consumed_at IS NULL AND verified_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_delivery_otp_booking_created
    ON public.delivery_completion_otps (booking_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_delivery_otp_driver
    ON public.delivery_completion_otps (driver_id)
    WHERE driver_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_delivery_otp_generated_by
    ON public.delivery_completion_otps (generated_by);

-- 4. Latest live GPS snapshot + cached Google Maps Routes API ETA per booking
CREATE TABLE IF NOT EXISTS public.booking_tracking_state (
    booking_id            UUID PRIMARY KEY REFERENCES public.bookings(id) ON DELETE CASCADE,
    driver_id             UUID NOT NULL REFERENCES public.driver_profiles(id) ON DELETE CASCADE,
    latitude              DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude             DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    heading_deg           NUMERIC(5, 2) CHECK (heading_deg IS NULL OR heading_deg BETWEEN 0 AND 360),
    speed_kmph            NUMERIC(6, 2) CHECK (speed_kmph IS NULL OR speed_kmph >= 0),
    accuracy_m            NUMERIC(8, 2) CHECK (accuracy_m IS NULL OR accuracy_m >= 0),
    location_recorded_at  TIMESTAMPTZ NOT NULL,
    eta_seconds           INTEGER CHECK (eta_seconds IS NULL OR eta_seconds >= 0),
    remaining_distance_m  INTEGER CHECK (remaining_distance_m IS NULL OR remaining_distance_m >= 0),
    eta_route_polyline    TEXT,
    eta_computed_at       TIMESTAMPTZ,
    eta_status            VARCHAR(20) NOT NULL DEFAULT 'UNAVAILABLE'
                          CHECK (eta_status IN ('OK', 'STALE', 'UNAVAILABLE')),
    sharing_active        BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.booking_tracking_state IS 'Latest verified agent GPS position and cached Google Routes ETA for active bookings.';

CREATE INDEX IF NOT EXISTS idx_booking_tracking_active
    ON public.booking_tracking_state (sharing_active, updated_at DESC)
    WHERE sharing_active = TRUE;
CREATE INDEX IF NOT EXISTS idx_booking_tracking_driver
    ON public.booking_tracking_state (driver_id);

DROP TRIGGER IF EXISTS trg_booking_tracking_state_updated_at ON public.booking_tracking_state;
CREATE TRIGGER trg_booking_tracking_state_updated_at
    BEFORE UPDATE ON public.booking_tracking_state
    FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

-- 5. Security: Revoke defaults & enable RLS on all 4 new tables
REVOKE ALL ON TABLE
    public.auth_otp_challenges,
    public.auth_sessions,
    public.delivery_completion_otps,
    public.booking_tracking_state
FROM PUBLIC, anon, authenticated;

-- ONLY booking_tracking_state is readable via PostgREST/Realtime by authorized participants
GRANT SELECT ON TABLE public.booking_tracking_state TO authenticated;

ALTER TABLE public.auth_otp_challenges      ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.auth_sessions            ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.delivery_completion_otps ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.booking_tracking_state   ENABLE ROW LEVEL SECURITY;

-- Zero policies on auth_otp_challenges, auth_sessions, delivery_completion_otps
-- (strictly backend-only access via Spring Boot service JDBC connection).

CREATE POLICY booking_tracking_state_select_authorized ON public.booking_tracking_state
    FOR SELECT TO authenticated
    USING (
        driver_id IN (SELECT dp.id FROM public.driver_profiles AS dp WHERE dp.user_id = (SELECT auth.uid()))
        OR (
            sharing_active = TRUE
            AND EXISTS (
                SELECT 1
                FROM public.bookings AS b
                INNER JOIN public.customer_profiles AS cp ON cp.id = b.customer_id
                WHERE b.id = booking_tracking_state.booking_id
                  AND b.driver_id = booking_tracking_state.driver_id
                  AND cp.user_id = (SELECT auth.uid())
                  AND b.status IN (
                      'DRIVER_ASSIGNED'::public.booking_status,
                      'DRIVER_ARRIVED_PICKUP'::public.booking_status,
                      'LOADING'::public.booking_status,
                      'IN_TRANSIT'::public.booking_status,
                      'ARRIVED_DROP'::public.booking_status
                  )
            )
        )
        OR (SELECT private.is_super_admin())
    );

-- 6. SECURITY HARDENING NOTE (existing migration 20261224150012):
-- Existing migration 20261224150012 grants `UPDATE (full_name, phone, avatar_path)` on
-- public.profiles to `authenticated`. Because mobile OTP authenticates by phone number,
-- revoke direct client updates to `phone` so authenticated users cannot spoof another
-- user's verified phone number via PostgREST:
--   REVOKE UPDATE (phone) ON public.profiles FROM authenticated;
--   (Or run via migration review after confirming no client writes phone directly.)
--
-- 7. SUPABASE REALTIME PUBLICATION NOTE:
-- Mobile OTP logins issue a custom HS256 JWT (`parcel-mithra-api`), NOT a Supabase Auth
-- JWT, so `auth.uid()` is NULL on Supabase Realtime subscriptions unless a Supabase-signed
-- JWT is used. Spring Boot polling (`/api/v1/bookings/{id}/tracking`) enforces auth safely.
-- If Supabase Auth JWTs are used for Realtime in production, run manually:
--   ALTER PUBLICATION supabase_realtime ADD TABLE public.booking_tracking_state;
