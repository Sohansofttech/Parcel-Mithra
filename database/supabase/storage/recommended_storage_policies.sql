-- ============================================================================
-- PARCEL MITHRA — Canonical Private Storage Buckets & Policies (MANUAL ONLY)
-- File: database/supabase/storage/recommended_storage_policies.sql
-- Project: PARCEL MITHRA (ref: nhhfccgxdngwkgklyfhh)
-- Status: TEMPLATE ONLY — DO NOT AUTO-CREATE BUCKETS OR RUN WITHOUT APPROVAL
--
-- Object path convention:
--   <bucket_id>/<auth_user_uuid>/<filename>
--
-- All 5 buckets are PRIVATE (public = FALSE). Sensitive KYC, vehicle, booking,
-- and support files are NEVER publicly accessible. Use server-side signed URLs.
-- Upsert operations require SELECT + INSERT + UPDATE policies.
-- ============================================================================

-- STEP 1 (MANUAL): Create buckets via Supabase Dashboard -> Storage,
-- OR uncomment and run this block once when approved:
/*
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES
    ('driver-documents',    'driver-documents',    FALSE, 10485760, ARRAY['image/jpeg', 'image/png', 'application/pdf']),
    ('vehicle-documents',   'vehicle-documents',   FALSE, 10485760, ARRAY['image/jpeg', 'image/png', 'application/pdf']),
    ('profile-avatars',     'profile-avatars',     FALSE,  2097152, ARRAY['image/jpeg', 'image/png', 'image/webp']),
    ('booking-attachments', 'booking-attachments', FALSE, 10485760, ARRAY['image/jpeg', 'image/png', 'application/pdf']),
    ('support-attachments', 'support-attachments', FALSE, 10485760, ARRAY['image/jpeg', 'image/png', 'application/pdf'])
ON CONFLICT (id) DO NOTHING;
*/

-- STEP 2 (MANUAL): Apply storage.objects RLS policies AFTER buckets exist
-- AND AFTER migration 20261224150011_functions_triggers_and_auth_hook.sql.
/*
DO $$
DECLARE
    b TEXT;
BEGIN
    FOREACH b IN ARRAY ARRAY[
        'driver-documents',
        'vehicle-documents',
        'profile-avatars',
        'booking-attachments',
        'support-attachments'
    ]
    LOOP
        EXECUTE format(
            'CREATE POLICY %I ON storage.objects FOR SELECT TO authenticated USING (bucket_id = %L AND ((storage.foldername(name))[1] = (SELECT auth.uid())::TEXT OR private.is_super_admin()))',
            'pm_' || replace(b, '-', '_') || '_select', b
        );
        EXECUTE format(
            'CREATE POLICY %I ON storage.objects FOR INSERT TO authenticated WITH CHECK (bucket_id = %L AND (storage.foldername(name))[1] = (SELECT auth.uid())::TEXT)',
            'pm_' || replace(b, '-', '_') || '_insert', b
        );
        EXECUTE format(
            'CREATE POLICY %I ON storage.objects FOR UPDATE TO authenticated USING (bucket_id = %L AND (storage.foldername(name))[1] = (SELECT auth.uid())::TEXT) WITH CHECK (bucket_id = %L AND (storage.foldername(name))[1] = (SELECT auth.uid())::TEXT)',
            'pm_' || replace(b, '-', '_') || '_update', b, b
        );
    END LOOP;
END $$;
*/
