-- ============================================================================
-- PARCEL MITHRA — Migration 016: Private Storage Buckets & Access Policies
-- Status: REVIEWED DRAFT — DO NOT APPLY WITHOUT TEAM APPROVAL
-- Note: Sensitive KYC & vehicle docs are NEVER stored in public buckets.
-- ============================================================================

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES
    ('driver-documents', 'driver-documents', FALSE, 10485760, ARRAY['image/jpeg', 'image/png', 'application/pdf']),
    ('vehicle-documents', 'vehicle-documents', FALSE, 10485760, ARRAY['image/jpeg', 'image/png', 'application/pdf']),
    ('profile-avatars', 'profile-avatars', FALSE, 2097152, ARRAY['image/jpeg', 'image/png', 'image/webp']),
    ('booking-attachments', 'booking-attachments', FALSE, 10485760, ARRAY['image/jpeg', 'image/png', 'application/pdf']),
    ('support-attachments', 'support-attachments', FALSE, 10485760, ARRAY['image/jpeg', 'image/png', 'application/pdf'])
ON CONFLICT (id) DO NOTHING;

-- Object path convention: <owner_auth_uid>/<filename>
-- Drivers can upload/read only inside their own folder; SUPER_ADMIN can read for KYC review
CREATE POLICY storage_driver_docs_select ON storage.objects
    FOR SELECT USING (
        bucket_id = 'driver-documents'
        AND (
            (storage.foldername(name))[1] = auth.uid()::TEXT
            OR public.has_role('SUPER_ADMIN')
        )
    );

CREATE POLICY storage_driver_docs_insert ON storage.objects
    FOR INSERT WITH CHECK (
        bucket_id = 'driver-documents'
        AND (storage.foldername(name))[1] = auth.uid()::TEXT
    );

CREATE POLICY storage_vehicle_docs_select ON storage.objects
    FOR SELECT USING (
        bucket_id = 'vehicle-documents'
        AND (
            (storage.foldername(name))[1] = auth.uid()::TEXT
            OR public.has_role('SUPER_ADMIN')
        )
    );

CREATE POLICY storage_vehicle_docs_insert ON storage.objects
    FOR INSERT WITH CHECK (
        bucket_id = 'vehicle-documents'
        AND (storage.foldername(name))[1] = auth.uid()::TEXT
    );

CREATE POLICY storage_avatars_select ON storage.objects
    FOR SELECT USING (
        bucket_id = 'profile-avatars'
        AND (
            (storage.foldername(name))[1] = auth.uid()::TEXT
            OR public.has_role('SUPER_ADMIN')
        )
    );

CREATE POLICY storage_avatars_insert ON storage.objects
    FOR INSERT WITH CHECK (
        bucket_id = 'profile-avatars'
        AND (storage.foldername(name))[1] = auth.uid()::TEXT
    );

CREATE POLICY storage_support_select ON storage.objects
    FOR SELECT USING (
        bucket_id = 'support-attachments'
        AND (
            (storage.foldername(name))[1] = auth.uid()::TEXT
            OR public.has_role('SUPER_ADMIN')
        )
    );

CREATE POLICY storage_support_insert ON storage.objects
    FOR INSERT WITH CHECK (
        bucket_id = 'support-attachments'
        AND (storage.foldername(name))[1] = auth.uid()::TEXT
    );

CREATE POLICY storage_booking_attachments_select ON storage.objects
    FOR SELECT USING (
        bucket_id = 'booking-attachments'
        AND (
            (storage.foldername(name))[1] = auth.uid()::TEXT
            OR public.has_role('SUPER_ADMIN')
        )
    );

CREATE POLICY storage_booking_attachments_insert ON storage.objects
    FOR INSERT WITH CHECK (
        bucket_id = 'booking-attachments'
        AND (storage.foldername(name))[1] = auth.uid()::TEXT
    );
