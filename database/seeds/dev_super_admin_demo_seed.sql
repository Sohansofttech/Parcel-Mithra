-- ============================================================================
-- PARCEL MITHRA — ISOLATED DEVELOPMENT-ONLY DEMO SEED (SUPER ADMIN)
-- File: database/seeds/dev_super_admin_demo_seed.sql
--
-- WARNING: NEVER EXECUTE ON PRODUCTION (nhhfccgxdngwkgklyfhh)!
--
-- Safety guarantees:
--   1. Fails closed unless caller explicitly sets:
--      SET app.allow_dev_demo_seed = 'YES_DEV_ONLY';
--   2. Uses deterministic UUIDs + ON CONFLICT DO NOTHING (safe & repeatable).
--   3. All records are clearly flagged as DEMO (names, emails @demo.local,
--      booking_number prefix 'DEMO-PM-', metadata '{"demo":true}').
--   4. Zero fake verified KYC documents (all demo agents use PENDING/NOT_SUBMITTED).
--   5. Zero fake captured Razorpay payments (signature_verified = FALSE,
--      razorpay_order_id prefix 'demo_order_', statuses PENDING/AUTHORIZED/FAILED).
--   6. Two-wheelers ONLY: MOTORCYCLE (25kg), SCOOTER (30kg), ELECTRIC_TWO_WHEELER (50kg).
--
-- Exact demo record counts created:
--   - 25 Customers (plus 1 demo admin actor profile)
--   - 15 Delivery Agents
--   - 50 Bookings across all lifecycle statuses
--   - 40 Payment Transactions (DEMO ONLY — NOT real revenue)
--   - 10 Disputes
--   - 20 Notifications
--   - 30 Audit Log Entries
-- ============================================================================

DO $$
BEGIN
    IF current_setting('app.allow_dev_demo_seed', true) IS DISTINCT FROM 'YES_DEV_ONLY' THEN
        RAISE EXCEPTION 'Refusing to run dev_super_admin_demo_seed.sql! Set app.allow_dev_demo_seed = ''YES_DEV_ONLY'' in an isolated local/dev database ONLY.';
    END IF;
END $$;

BEGIN;

-- 0. Ensure 3 approved two-wheeler categories & Bengaluru zones exist (idempotent)
INSERT INTO public.vehicle_categories (id, code, display_name, description, max_payload_kg, is_active)
VALUES
    ('00000000-0000-4000-8000-00000000c001', 'MOTORCYCLE', 'Motorcycle', 'Fast petrol commuter bike for parcels up to 25 kg', 25.00, TRUE),
    ('00000000-0000-4000-8000-00000000c002', 'SCOOTER', 'Scooter', 'Urban scooter with footboard & box up to 30 kg', 30.00, TRUE),
    ('00000000-0000-4000-8000-00000000c003', 'ELECTRIC_TWO_WHEELER', 'Electric Two-Wheeler', 'Eco-friendly EV two-wheeler up to 50 kg', 50.00, TRUE)
ON CONFLICT (code) DO NOTHING;

INSERT INTO public.service_zones (id, code, name, city, state, center_latitude, center_longitude, radius_km, is_active)
VALUES
    ('00000000-0000-4000-8000-00000000z001', 'BLR-KOR', 'Koramangala', 'Bengaluru', 'Karnataka', 12.9352, 77.6245, 6.00, TRUE),
    ('00000000-0000-4000-8000-00000000z002', 'BLR-IND', 'Indiranagar', 'Bengaluru', 'Karnataka', 12.9719, 77.6412, 6.00, TRUE),
    ('00000000-0000-4000-8000-00000000z003', 'BLR-HSR', 'HSR Layout', 'Bengaluru', 'Karnataka', 12.9121, 77.6446, 6.50, TRUE),
    ('00000000-0000-4000-8000-00000000z004', 'BLR-WFD', 'Whitefield', 'Bengaluru', 'Karnataka', 12.9698, 77.7500, 8.00, TRUE),
    ('00000000-0000-4000-8000-00000000z005', 'BLR-JAY', 'Jayanagar', 'Bengaluru', 'Karnataka', 12.9308, 77.5838, 6.00, TRUE),
    ('00000000-0000-4000-8000-00000000z006', 'BLR-ECY', 'Electronic City', 'Bengaluru', 'Karnataka', 12.8452, 77.6602, 7.50, TRUE)
ON CONFLICT (code) DO NOTHING;

-- 1. Generate 1 demo admin actor + 25 demo customers + 15 demo agents in auth.users / profiles
DO $$
DECLARE
    v_admin_uid UUID := '10000000-0000-4000-9000-000000000001';
    v_cust_names TEXT[] := ARRAY[
        'Aarav Sharma', 'Priya Nair', 'Rohan Kulkarni', 'Ananya Rao', 'Vikram Reddy',
        'Sneha Hegde', 'Karthik Bhat', 'Divya Menon', 'Siddharth Joshi', 'Meera Iyer',
        'Arjun Shetty', 'Kavya Gowda', 'Nikhil Verma', 'Pooja Deshmukh', 'Harish Murthy',
        'Ritu Agarwal', 'Suresh Kumar', 'Nandini Kamath', 'Pranav Kulkarni', 'Deepa Patil',
        'Manish Gupta', 'Shreya Jain', 'Varun Acharya', 'Lakshmi Devi', 'Rahul Prasad'
    ];
    v_agent_names TEXT[] := ARRAY[
        'Ramesh Gowda', 'Mahesh Kumar', 'Sandeep Naik', 'Chethan Raj', 'Venkatesh Rao',
        'Ganesh Murthy', 'Kiran Shetty', 'Pradeep Babu', 'Naveen Hegde', 'Ashok Reddy',
        'Santosh Patil', 'Ravi Shankar', 'Deepak Nair', 'Umesh Yadav', 'Manoj Poojary'
    ];
    v_localities TEXT[] := ARRAY[
        'Koramangala 4th Block', 'Indiranagar 100ft Rd', 'HSR Layout Sector 2',
        'Whitefield ITPL Main Rd', 'Jayanagar 4th Block', 'Malleswaram 8th Cross',
        'Electronic City Phase 1', 'MG Road Church Street', 'Bellandur EcoSpace',
        'BTM Layout 2nd Stage', 'JP Nagar 6th Phase', 'Hebbal Outer Ring Rd'
    ];
    v_lats DOUBLE PRECISION[] := ARRAY[12.9352,12.9719,12.9121,12.9698,12.9308,13.0031,12.8452,12.9750,12.9260,12.9166,12.9063,13.0358];
    v_lngs DOUBLE PRECISION[] := ARRAY[77.6245,77.6412,77.6446,77.7500,77.5838,77.5643,77.6602,77.6062,77.6762,77.6101,77.5857,77.5970];
    v_statuses public.booking_status[] := ARRAY[
        'REQUESTED','SEARCHING_DRIVER','DRIVER_ASSIGNED','DRIVER_ARRIVED_PICKUP','LOADING',
        'IN_TRANSIT','ARRIVED_DROP','COMPLETED','CANCELLED_BY_CUSTOMER','CANCELLED_BY_ADMIN'
    ]::public.booking_status[];
    v_pay_statuses public.payment_status[] := ARRAY['PENDING','AUTHORIZED','FAILED']::public.payment_status[];
    v_pay_methods public.payment_method[] := ARRAY['RAZORPAY_UPI','RAZORPAY_CARD','WALLET','RAZORPAY_NETBANKING']::public.payment_method[];
    v_uid UUID;
    v_cp_id UUID;
    v_dp_id UUID;
    v_cat_id UUID;
    v_zone_id UUID;
    v_bk_id UUID;
    v_pay_id UUID;
    v_st public.booking_status;
    v_i INT;
    v_c INT;
    v_a INT;
    v_loc_p INT;
    v_loc_d INT;
    v_fare NUMERIC(12,2);
BEGIN
    -- Demo admin profile (non-real email, isolated dev-only)
    INSERT INTO auth.users (id, email, created_at, updated_at)
    VALUES (v_admin_uid, 'demo-admin@parcelmithra.demo.local', NOW() - INTERVAL '90 days', NOW())
    ON CONFLICT (id) DO NOTHING;

    INSERT INTO public.profiles (id, full_name, email, phone, account_status, created_at)
    VALUES (v_admin_uid, '[DEMO] Super Admin', 'demo-admin@parcelmithra.demo.local', '+919000099999', 'ACTIVE', NOW() - INTERVAL '90 days')
    ON CONFLICT (id) DO NOTHING;

    INSERT INTO public.user_roles (user_id, role)
    VALUES (v_admin_uid, 'SUPER_ADMIN')
    ON CONFLICT (user_id, role) DO NOTHING;

    -- 25 Demo Customers
    FOR v_i IN 1..25 LOOP
        v_uid := ('11000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID;
        v_cp_id := ('12000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID;

        INSERT INTO auth.users (id, email, created_at, updated_at)
        VALUES (v_uid, 'customer' || v_i || '@parcelmithra.demo.local', NOW() - (v_i || ' days')::INTERVAL, NOW())
        ON CONFLICT (id) DO NOTHING;

        INSERT INTO public.profiles (id, full_name, email, phone, account_status, created_at)
        VALUES (
            v_uid,
            v_cust_names[v_i] || ' [DEMO]',
            'customer' || v_i || '@parcelmithra.demo.local',
            '+91900001' || lpad(v_i::TEXT, 4, '0'),
            CASE WHEN v_i = 24 THEN 'SUSPENDED' WHEN v_i = 25 THEN 'DEACTIVATED' ELSE 'ACTIVE' END::public.account_status,
            NOW() - ((v_i * 2) || ' days')::INTERVAL
        )
        ON CONFLICT (id) DO NOTHING;

        INSERT INTO public.user_roles (user_id, role)
        VALUES (v_uid, 'CUSTOMER')
        ON CONFLICT (user_id, role) DO NOTHING;

        INSERT INTO public.customer_profiles (id, user_id, customer_type, default_city, created_at)
        VALUES (v_cp_id, v_uid, CASE WHEN v_i % 5 = 0 THEN 'BUSINESS' ELSE 'INDIVIDUAL' END, 'Bengaluru', NOW() - ((v_i * 2) || ' days')::INTERVAL)
        ON CONFLICT (id) DO NOTHING;
    END LOOP;

    -- 15 Demo Agents (NO fake verified KYC documents — PENDING / NOT_SUBMITTED only)
    FOR v_i IN 1..15 LOOP
        v_uid := ('21000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID;
        v_dp_id := ('22000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID;

        INSERT INTO auth.users (id, email, created_at, updated_at)
        VALUES (v_uid, 'agent' || v_i || '@parcelmithra.demo.local', NOW() - (v_i || ' days')::INTERVAL, NOW())
        ON CONFLICT (id) DO NOTHING;

        INSERT INTO public.profiles (id, full_name, email, phone, account_status, created_at)
        VALUES (
            v_uid,
            v_agent_names[v_i] || ' [DEMO]',
            'agent' || v_i || '@parcelmithra.demo.local',
            '+91900002' || lpad(v_i::TEXT, 4, '0'),
            'ACTIVE',
            NOW() - ((v_i * 3) || ' days')::INTERVAL
        )
        ON CONFLICT (id) DO NOTHING;

        INSERT INTO public.user_roles (user_id, role)
        VALUES (v_uid, 'DRIVER')
        ON CONFLICT (user_id, role) DO NOTHING;

        INSERT INTO public.driver_profiles (
            id, user_id, license_number, kyc_status, availability_status, operating_city, rating_avg, completed_trips_count, is_active, created_at
        )
        VALUES (
            v_dp_id,
            v_uid,
            'DEMO-KA01-' || lpad(v_i::TEXT, 6, '0'),
            CASE WHEN v_i <= 10 THEN 'PENDING' ELSE 'NOT_SUBMITTED' END::public.kyc_status,
            CASE WHEN v_i % 3 = 0 THEN 'ONLINE' WHEN v_i % 3 = 1 THEN 'ON_TRIP' ELSE 'OFFLINE' END::public.driver_availability,
            'Bengaluru',
            ROUND((3.8 + ((v_i % 12) * 0.1))::NUMERIC, 2),
            (v_i * 4),
            TRUE,
            NOW() - ((v_i * 3) || ' days')::INTERVAL
        )
        ON CONFLICT (id) DO NOTHING;
    END LOOP;

    -- 50 Demo Bookings
    FOR v_i IN 1..50 LOOP
        v_bk_id := ('31000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID;
        v_c := ((v_i - 1) % 25) + 1;
        v_a := ((v_i - 1) % 15) + 1;
        v_cp_id := ('12000000-0000-4000-9000-' || lpad(v_c::TEXT, 12, '0'))::UUID;
        v_dp_id := ('22000000-0000-4000-9000-' || lpad(v_a::TEXT, 12, '0'))::UUID;
        v_cat_id := ('00000000-0000-4000-8000-00000000c00' || (((v_i - 1) % 3) + 1))::UUID;
        v_zone_id := ('00000000-0000-4000-8000-00000000z00' || (((v_i - 1) % 6) + 1))::UUID;
        v_st := v_statuses[((v_i - 1) % 10) + 1];
        v_loc_p := ((v_i - 1) % 12) + 1;
        v_loc_d := ((v_i + 3) % 12) + 1;
        v_fare := 49 + (v_i * 4.5);

        INSERT INTO public.bookings (
            id, booking_number, customer_id, driver_id, vehicle_category_id, service_zone_id,
            status, goods_description, estimated_weight_kg, estimated_distance_km, estimated_duration_min,
            quoted_amount_inr, final_amount_inr, currency, created_at
        )
        VALUES (
            v_bk_id,
            'DEMO-PM-' || lpad(v_i::TEXT, 5, '0'),
            v_cp_id,
            CASE WHEN v_st IN ('REQUESTED','SEARCHING_DRIVER') THEN NULL ELSE v_dp_id END,
            v_cat_id,
            v_zone_id,
            v_st,
            '[DEMO] City courier parcel #' || v_i,
            LEAST(48.0, 2.5 + (v_i % 20)),
            3.0 + (v_i % 18),
            18 + (v_i % 35),
            v_fare,
            CASE WHEN v_st = 'COMPLETED' THEN v_fare ELSE NULL END,
            'INR',
            NOW() - ((v_i % 30) || ' days')::INTERVAL - ((v_i % 12) || ' hours')::INTERVAL
        )
        ON CONFLICT (id) DO NOTHING;

        INSERT INTO public.booking_stops (id, booking_id, stop_type, sequence_order, address_line, latitude, longitude)
        VALUES
            (('32000000-0000-4000-9000-' || lpad((v_i * 2 - 1)::TEXT, 12, '0'))::UUID, v_bk_id, 'PICKUP', 0, v_localities[v_loc_p] || ', Bengaluru', v_lats[v_loc_p], v_lngs[v_loc_p]),
            (('32000000-0000-4000-9000-' || lpad((v_i * 2)::TEXT, 12, '0'))::UUID, v_bk_id, 'DROP', 1, v_localities[v_loc_d] || ', Bengaluru', v_lats[v_loc_d], v_lngs[v_loc_d])
        ON CONFLICT (id) DO NOTHING;
    END LOOP;

    -- 40 Demo Payment Transactions (signature_verified = FALSE, NO fake real Razorpay captures)
    FOR v_i IN 1..40 LOOP
        v_pay_id := ('41000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID;
        v_bk_id := ('31000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID;
        v_c := ((v_i - 1) % 25) + 1;
        v_cp_id := ('12000000-0000-4000-9000-' || lpad(v_c::TEXT, 12, '0'))::UUID;

        INSERT INTO public.payments (
            id, booking_id, customer_id, amount_inr, currency, payment_method, status,
            razorpay_order_id, signature_verified, failure_reason, created_at
        )
        VALUES (
            v_pay_id, v_bk_id, v_cp_id, 49 + (v_i * 4.5), 'INR',
            v_pay_methods[((v_i - 1) % 4) + 1],
            v_pay_statuses[((v_i - 1) % 3) + 1],
            'demo_order_' || lpad(v_i::TEXT, 6, '0'),
            FALSE,
            CASE WHEN ((v_i - 1) % 3) = 2 THEN '[DEMO] Simulated bank timeout — not a real charge' ELSE NULL END,
            NOW() - ((v_i % 30) || ' days')::INTERVAL
        )
        ON CONFLICT (id) DO NOTHING;
    END LOOP;

    -- 10 Demo Disputes
    FOR v_i IN 1..10 LOOP
        INSERT INTO public.disputes (id, booking_id, payment_id, raised_by, assigned_to, reason_code, description, status, created_at)
        VALUES (
            ('51000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID,
            ('31000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID,
            ('41000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID,
            ('11000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID,
            v_admin_uid,
            CASE WHEN v_i % 2 = 0 THEN 'DELAYED_DELIVERY' ELSE 'FARE_DISCREPANCY' END,
            '[DEMO] Sample dispute record #' || v_i || ' for local Super Admin dashboard testing.',
            CASE WHEN v_i <= 4 THEN 'OPEN' WHEN v_i <= 7 THEN 'UNDER_REVIEW' ELSE 'RESOLVED_NO_ACTION' END,
            NOW() - ((v_i * 2) || ' days')::INTERVAL
        )
        ON CONFLICT (id) DO NOTHING;
    END LOOP;

    -- 20 Demo Notifications
    FOR v_i IN 1..20 LOOP
        INSERT INTO public.notifications (id, recipient_id, booking_id, channel, category, title, body, metadata, is_read, created_at)
        VALUES (
            ('61000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID,
            v_admin_uid,
            ('31000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID,
            'IN_APP',
            CASE WHEN v_i % 3 = 0 THEN 'BOOKING' WHEN v_i % 3 = 1 THEN 'PAYMENT' ELSE 'SYSTEM' END,
            '[DEMO] Operational Alert #' || v_i,
            'Sample notification generated exclusively for local development testing.',
            '{"demo": true}'::JSONB,
            (v_i > 8),
            NOW() - (v_i || ' hours')::INTERVAL
        )
        ON CONFLICT (id) DO NOTHING;
    END LOOP;

    -- 30 Demo Audit Log Entries
    FOR v_i IN 1..30 LOOP
        INSERT INTO public.admin_audit_logs (id, admin_user_id, action, resource_type, reason, metadata, created_at)
        VALUES (
            ('71000000-0000-4000-9000-' || lpad(v_i::TEXT, 12, '0'))::UUID,
            v_admin_uid,
            CASE WHEN v_i % 3 = 0 THEN 'UPDATE_PRICING_RULE' WHEN v_i % 3 = 1 THEN 'UPDATE_USER_STATUS' ELSE 'UPDATE_DISPUTE' END,
            CASE WHEN v_i % 3 = 0 THEN 'PRICING_RULE' WHEN v_i % 3 = 1 THEN 'USER' ELSE 'DISPUTE' END,
            '[DEMO] Sample audit entry #' || v_i,
            jsonb_build_object('demo', true, 'sequence', v_i),
            NOW() - (v_i || ' hours')::INTERVAL
        )
        ON CONFLICT (id) DO NOTHING;
    END LOOP;
END $$;

COMMIT;
