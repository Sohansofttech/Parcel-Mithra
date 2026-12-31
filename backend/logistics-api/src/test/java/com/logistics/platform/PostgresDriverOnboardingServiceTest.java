package com.logistics.platform;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.ConfirmDocumentUploadRequest;
import com.logistics.platform.driver.dto.DocumentUploadUrlRequest;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverDocumentStatusDto;
import com.logistics.platform.driver.dto.DriverOnboardingResponse;
import com.logistics.platform.driver.dto.SubmitOnboardingRequest;
import com.logistics.platform.driver.service.PostgresDriverOnboardingService;
import com.logistics.platform.driver.service.StorageSignedUrlService;
import com.logistics.platform.driver.service.StorageSignedUrlService.SignedUploadUrl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostgresDriverOnboardingServiceTest {

    private JdbcTemplate jdbc;
    private StorageSignedUrlService storageSignedUrlService;
    private PostgresDriverOnboardingService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID docId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        storageSignedUrlService = mock(StorageSignedUrlService.class);
        service = new PostgresDriverOnboardingService(jdbc, storageSignedUrlService);
    }

    @Test
    void getOnboardingStatusReturnsAllEightDocumentSlots() throws Exception {
        stubOnboardingHeader("NOT_SUBMITTED");
        when(jdbc.query(contains("FROM public.driver_documents WHERE driver_id"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("FROM public.vehicles WHERE driver_id"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of());

        DriverOnboardingResponse response = service.getOnboardingStatus(userId);

        assertEquals("NOT_SUBMITTED", response.kycStatus());
        assertEquals(8, response.documents().size());
        assertEquals("NOT_SUBMITTED", response.documents().get("identityProof").status());
        assertEquals("NOT_SUBMITTED", response.documents().get("vehicleRc").status());
    }

    @Test
    void createDocumentUploadUrlScopesPathToUserIdAndMapsDriverDocument() {
        stubDriverLookup();
        when(storageSignedUrlService.createSignedUploadUrl(eq("driver-documents"), anyString(), eq("application/pdf")))
                .thenAnswer(inv -> new SignedUploadUrl(
                        "https://example.supabase.co/storage/v1/object/upload/sign/driver-documents/" + inv.getArgument(1),
                        "tok-1",
                        "driver-documents",
                        inv.getArgument(1),
                        300
                ));
        when(jdbc.query(contains("SELECT id FROM public.driver_documents"), anyRowMapper(), eq(driverId), eq("AADHAAR_MASKED")))
                .thenReturn(List.of());
        when(jdbc.queryForObject(contains("INSERT INTO public.driver_documents"), eq(UUID.class),
                eq(driverId), eq("AADHAAR_MASKED"), eq("driver-documents"), anyString(), eq("application/pdf"), eq(2048L)))
                .thenReturn(docId);

        DocumentUploadUrlResponse result = service.createDocumentUploadUrl(
                userId,
                new DocumentUploadUrlRequest("identityProof", "../../etc/passwd.pdf", "application/pdf", 2048L)
        );

        assertEquals(docId, result.documentId());
        assertEquals("driver-documents", result.storageBucket());
        assertTrue(result.storagePath().startsWith(userId + "/identityProof-"));
        assertTrue(result.storagePath().endsWith(".pdf"));
        assertEquals("PENDING", result.status());
    }

    @Test
    void createDocumentUploadUrlMapsVehicleRcToVehicleDocumentsBucketAndTable() {
        stubDriverLookup();
        when(jdbc.query(contains("SELECT id FROM public.vehicles WHERE driver_id"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of(vehicleId));
        when(storageSignedUrlService.createSignedUploadUrl(eq("vehicle-documents"), anyString(), eq("image/jpeg")))
                .thenAnswer(inv -> new SignedUploadUrl(
                        "https://example.supabase.co/storage/v1/object/upload/sign/vehicle-documents/" + inv.getArgument(1),
                        "tok-rc",
                        "vehicle-documents",
                        inv.getArgument(1),
                        300
                ));
        when(jdbc.query(contains("SELECT id FROM public.vehicle_documents"), anyRowMapper(), eq(vehicleId), eq("RC")))
                .thenReturn(List.of());
        when(jdbc.queryForObject(contains("INSERT INTO public.vehicle_documents"), eq(UUID.class),
                eq(vehicleId), eq("RC"), eq("vehicle-documents"), anyString(), eq("image/jpeg"), eq(4096L)))
                .thenReturn(docId);

        DocumentUploadUrlResponse result = service.createDocumentUploadUrl(
                userId,
                new DocumentUploadUrlRequest("vehicleRc", "rc.jpg", "image/jpeg", 4096L)
        );

        assertEquals("vehicle-documents", result.storageBucket());
        assertTrue(result.storagePath().startsWith(userId + "/vehicleRc-"));
        assertTrue(result.storagePath().endsWith(".jpg"));
        assertEquals("PENDING", result.status());
    }

    @Test
    void createDocumentUploadUrlRejectsUnsupportedMimeAndUnknownTypeAndBadSize() {
        ApiException badType = assertThrows(ApiException.class, () ->
                service.createDocumentUploadUrl(userId, new DocumentUploadUrlRequest("unknownDoc", "a.pdf", "application/pdf", 1024L)));
        assertEquals(HttpStatus.BAD_REQUEST, badType.getStatus());
        assertEquals("INVALID_DOCUMENT_TYPE", badType.getErrorCode());

        ApiException badMime = assertThrows(ApiException.class, () ->
                service.createDocumentUploadUrl(userId, new DocumentUploadUrlRequest("identityProof", "a.gif", "image/gif", 1024L)));
        assertEquals(HttpStatus.BAD_REQUEST, badMime.getStatus());
        assertEquals("UNSUPPORTED_MIME_TYPE", badMime.getErrorCode());

        ApiException badSize = assertThrows(ApiException.class, () ->
                service.createDocumentUploadUrl(userId, new DocumentUploadUrlRequest("identityProof", "a.pdf", "application/pdf", 5_242_881L)));
        assertEquals(HttpStatus.BAD_REQUEST, badSize.getStatus());
        assertEquals("INVALID_FILE_SIZE", badSize.getErrorCode());
    }

    @Test
    void createDocumentUploadUrlPropagatesStorageNotConfiguredWithoutDbInsert() {
        stubDriverLookup();
        when(storageSignedUrlService.createSignedUploadUrl(anyString(), anyString(), anyString()))
                .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "STORAGE_NOT_CONFIGURED", "Not configured"));

        ApiException ex = assertThrows(ApiException.class, () ->
                service.createDocumentUploadUrl(userId, new DocumentUploadUrlRequest("identityProof", "id.pdf", "application/pdf", 1024L)));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertEquals("STORAGE_NOT_CONFIGURED", ex.getErrorCode());
        verify(jdbc, never()).queryForObject(contains("INSERT INTO public.driver_documents"), eq(UUID.class), any());
    }

    @Test
    void confirmDocumentUploadRejectsPathOutsideAuthenticatedUserFolder() {
        UUID otherUserId = UUID.randomUUID();
        ApiException ex = assertThrows(ApiException.class, () ->
                service.confirmDocumentUpload(
                        userId,
                        new ConfirmDocumentUploadRequest("identityProof", otherUserId + "/identityProof-123.pdf")
                ));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("STORAGE_PATH_FORBIDDEN", ex.getErrorCode());
    }

    @Test
    void confirmDocumentUploadUpdatesPendingAndNeverApproves() {
        stubDriverLookup();
        String ownPath = userId + "/identityProof-123.pdf";
        when(jdbc.query(contains("FROM public.driver_documents"), anyRowMapper(), eq(driverId), eq("AADHAAR_MASKED"), eq(ownPath)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(docId);
                    when(rs.getString("storage_path")).thenReturn(ownPath);
                    when(rs.getString("mime_type")).thenReturn("application/pdf");
                    when(rs.getLong("file_size_bytes")).thenReturn(2048L);
                    when(rs.getTimestamp("updated_at")).thenReturn(Timestamp.from(Instant.now()));
                    return List.of(mapper.mapRow(rs, 0));
                });

        DriverDocumentStatusDto result = service.confirmDocumentUpload(
                userId,
                new ConfirmDocumentUploadRequest("identityProof", ownPath)
        );

        assertEquals("PENDING", result.status());
        assertEquals(ownPath, result.storagePath());
        verify(jdbc).update(contains("verification_status = 'PENDING'::public.kyc_status"), eq(docId));
    }

    @Test
    void submitOnboardingAlwaysSetsKycStatusPendingAndMasksSensitiveFields() throws Exception {
        stubDriverLookup();
        stubOnboardingHeader("PENDING");
        when(jdbc.query(contains("FROM public.driver_documents WHERE driver_id"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("FROM public.vehicles WHERE driver_id"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of());

        SubmitOnboardingRequest request = new SubmitOnboardingRequest(
                "AADHAAR",
                "123456784912",
                "KA0320210045812",
                LocalDate.now().plusYears(3),
                "MCWG",
                "Karthik Gowda",
                "HDFC Bank",
                "98765432107412",
                "HDFC0001234",
                "karthik@okhdfcbank",
                true
        );

        DriverOnboardingResponse response = service.submitOnboarding(userId, request);

        assertEquals("PENDING", response.kycStatus());
        assertNotEquals("APPROVED", response.kycStatus());
        verify(jdbc).update(
                contains("availability_status = 'OFFLINE'::public.driver_availability"),
                eq("AADHAAR"),
                eq("XXXX-XXXX-4912"),
                eq("KA0320210045812"),
                any(Date.class),
                eq("MCWG"),
                eq(driverId)
        );
        verify(jdbc).update(
                argThat(sql -> sql != null
                        && sql.contains("INSERT INTO public.driver_bank_accounts")
                        && sql.contains("verification_status = 'PENDING'::public.kyc_status")
                        && sql.contains("rejection_reason = NULL")
                        && sql.contains("reviewed_by = NULL")
                        && sql.contains("reviewed_at = NULL")),
                eq(driverId),
                eq("Karthik Gowda"),
                eq("HDFC Bank"),
                eq("XXXXXXXXXX7412"),
                eq("HDFC0001234"),
                eq("karthik@okhdfcbank")
        );
    }

    private void stubDriverLookup() {
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ?"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(driverId));
    }

    private void stubOnboardingHeader(String kycStatus) throws Exception {
        when(jdbc.query(contains("FROM public.driver_profiles dp"), anyRowMapper(), eq(userId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(driverId);
                    when(rs.getString("kyc_status")).thenReturn(kycStatus);
                    when(rs.getString("kyc_rejection_reason")).thenReturn(null);
                    when(rs.getTimestamp("onboarding_submitted_at")).thenReturn(Timestamp.from(Instant.parse("2026-12-28T06:00:00Z")));
                    when(rs.getString("government_id_type")).thenReturn("AADHAAR");
                    when(rs.getString("government_id_masked")).thenReturn("XXXX-XXXX-4912");
                    when(rs.getString("license_number")).thenReturn("KA0320210045812");
                    when(rs.getDate("license_expiry_date")).thenReturn(Date.valueOf(LocalDate.now().plusYears(3)));
                    when(rs.getString("license_class")).thenReturn("MCWG");
                    when(rs.getString("bank_account_holder")).thenReturn("Karthik Gowda");
                    when(rs.getString("bank_name")).thenReturn("HDFC Bank");
                    when(rs.getString("bank_account_masked")).thenReturn("XXXXXXXXXX7412");
                    when(rs.getString("bank_ifsc_code")).thenReturn("HDFC0001234");
                    when(rs.getString("bank_upi_id")).thenReturn("karthik@okhdfcbank");
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    @SuppressWarnings("unchecked")
    private <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }
}
