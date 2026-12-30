package com.logistics.platform;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.dto.DocumentUploadUrlResponse;
import com.logistics.platform.driver.dto.DriverTripHistoryItemDto;
import com.logistics.platform.driver.dto.PodUploadUrlRequest;
import com.logistics.platform.driver.dto.SubmitPodRequest;
import com.logistics.platform.driver.service.StorageSignedUrlService;
import com.logistics.platform.driver.service.StorageSignedUrlService.SignedUploadUrl;
import com.logistics.platform.tracking.service.PostgresPodService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostgresPodServiceTest {

    private JdbcTemplate jdbc;
    private StorageSignedUrlService storageSignedUrlService;
    private PostgresPodService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();
    private final UUID otherDriverId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID bookingId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        storageSignedUrlService = mock(StorageSignedUrlService.class);
        service = new PostgresPodService(jdbc, storageSignedUrlService);
    }

    @Test
    void createPodUploadUrlScopesPathToUserAndValidatesStatus() {
        stubDriverLookup();
        stubTripHeader("IN_TRANSIT", "RAZORPAY_UPI", new BigDecimal("200.00"));
        when(storageSignedUrlService.createSignedUploadUrl(eq("booking-attachments"), any(), eq("image/png")))
                .thenAnswer(inv -> {
                    String path = inv.getArgument(1);
                    return new SignedUploadUrl("https://storage.example/upload/" + path, "tok-1", "booking-attachments", path, 300);
                });

        DocumentUploadUrlResponse res = service.createPodUploadUrl(
                userId,
                bookingId,
                new PodUploadUrlRequest("SIGNATURE", "signature.png", "image/png", 1024L)
        );

        assertEquals("booking-attachments", res.storageBucket());
        assertTrue(res.storagePath().startsWith(userId + "/pod-" + bookingId + "-signature-"));
        assertEquals("READY", res.status());
    }

    @Test
    void submitPodRejectsInvalidPodPayload() {
        ApiException missingIdentity = assertThrows(ApiException.class, () ->
                service.submitProofOfDelivery(
                        userId,
                        bookingId,
                        new SubmitPodRequest(" ", null, "photo.jpg", null, null, null, false)
                ));
        assertEquals(HttpStatus.BAD_REQUEST, missingIdentity.getStatus());
        assertEquals("INVALID_POD", missingIdentity.getErrorCode());

        ApiException missingArtifact = assertThrows(ApiException.class, () ->
                service.submitProofOfDelivery(
                        userId,
                        bookingId,
                        new SubmitPodRequest("Vikram", "POD-1", null, null, null, null, false)
                ));
        assertEquals(HttpStatus.BAD_REQUEST, missingArtifact.getStatus());
        assertEquals("INVALID_POD", missingArtifact.getErrorCode());
    }

    @Test
    void submitPodRejectsCrossDriverOwnershipWith403() {
        stubDriverLookup();
        stubBookingLock(otherDriverId, vehicleId, "IN_TRANSIT");

        ApiException ex = assertThrows(ApiException.class, () ->
                service.submitProofOfDelivery(
                        userId,
                        bookingId,
                        new SubmitPodRequest("Vikram", "POD-1", "photo.jpg", null, null, null, false)
                ));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("TRIP_OWNERSHIP_FORBIDDEN", ex.getErrorCode());
    }

    @Test
    void submitPodRejectsInvalidBookingStatusWith409() {
        stubDriverLookup();
        stubBookingLock(driverId, vehicleId, "LOADING");

        ApiException ex = assertThrows(ApiException.class, () ->
                service.submitProofOfDelivery(
                        userId,
                        bookingId,
                        new SubmitPodRequest("Vikram", "POD-1", "photo.jpg", null, null, null, false)
                ));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("INVALID_TRIP_TRANSITION", ex.getErrorCode());
    }

    @Test
    void submitPodRejectsForeignStoragePathWith403() {
        stubDriverLookup();
        stubBookingLock(driverId, vehicleId, "ARRIVED_DROP");
        stubDriverPodLock(BigDecimal.ZERO, new BigDecimal("1500.00"));
        stubVehicleAndAssignmentLock();
        stubTripHeader("ARRIVED_DROP", "RAZORPAY_UPI", new BigDecimal("200.00"));

        UUID otherUserId = UUID.randomUUID();
        ApiException ex = assertThrows(ApiException.class, () ->
                service.submitProofOfDelivery(
                        userId,
                        bookingId,
                        new SubmitPodRequest("Vikram", "POD-123", "photo.jpg", otherUserId + "/pod.jpg", null, null, false)
                ));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("STORAGE_PATH_FORBIDDEN", ex.getErrorCode());
    }

    @Test
    void submitPodEnforcesCodCashConfirmation() {
        stubDriverLookup();
        stubBookingLock(driverId, vehicleId, "IN_TRANSIT");
        stubDriverPodLock(new BigDecimal("100.00"), new BigDecimal("1500.00"));
        stubVehicleAndAssignmentLock();
        stubTripHeader("IN_TRANSIT", "CASH_ON_DELIVERY", new BigDecimal("200.00"));

        ApiException ex = assertThrows(ApiException.class, () ->
                service.submitProofOfDelivery(
                        userId,
                        bookingId,
                        new SubmitPodRequest("Vikram", "POD-123", "photo.jpg", null, null, null, false)
                ));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("COD_CASH_CONFIRMATION_REQUIRED", ex.getErrorCode());
    }

    @Test
    void submitPodEnforcesCanonicalLockOrderAndSettlesPrepaidEarningsAndReleasesIdleResources() {
        stubDriverLookup();
        stubBookingLock(driverId, vehicleId, "ARRIVED_DROP");
        stubDriverPodLock(BigDecimal.ZERO, new BigDecimal("1500.00"));
        stubVehicleAndAssignmentLock();
        stubTripHeader("ARRIVED_DROP", "RAZORPAY_UPI", new BigDecimal("200.00"));
        when(jdbc.query(contains("FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("FROM public.bookings WHERE vehicle_id = ?"), anyRowMapper(), eq(vehicleId), eq(bookingId)))
                .thenReturn(List.of());
        stubHistoryHeader("RAZORPAY_UPI", new BigDecimal("200.00"));
        stubStops();

        DriverTripHistoryItemDto completed = service.submitProofOfDelivery(
                userId,
                bookingId,
                new SubmitPodRequest("Vikram", "POD-901", "handover.jpg", null, null, null, false)
        );

        assertEquals("COMPLETED", completed.status());

        InOrder order = inOrder(jdbc);
        order.verify(jdbc).query(contains("FROM public.bookings WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(bookingId));
        order.verify(jdbc).query(contains("FROM public.driver_profiles WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(driverId));
        order.verify(jdbc).query(contains("FROM public.vehicles WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(vehicleId));
        order.verify(jdbc).query(contains("FROM public.driver_assignments WHERE booking_id = ?"), anyRowMapper(), eq(bookingId), eq(driverId));

        verify(jdbc).update(contains("'TRIP_PAYOUT'::public.earning_entry_type"), eq(driverId), eq(bookingId), eq(new BigDecimal("200.00")), any());
        verify(jdbc).update(contains("'PLATFORM_COMMISSION'::public.earning_entry_type"), eq(driverId), eq(bookingId), eq(new BigDecimal("-30.00")), any());
        verify(jdbc).update(contains("completed_trips_count = completed_trips_count + 1"), eq(driverId));
        verify(jdbc).update(contains("SET availability_status = 'ONLINE'"), eq(driverId));
        verify(jdbc).update(contains("SET is_available = TRUE"), eq(vehicleId));
    }

    @Test
    void submitPodForPrepaidForcesCashCollectedConfirmedToFalseEvenWhenClientSendsTrue() {
        stubDriverLookup();
        stubBookingLock(driverId, vehicleId, "ARRIVED_DROP");
        stubDriverPodLock(BigDecimal.ZERO, new BigDecimal("1500.00"));
        stubVehicleAndAssignmentLock();
        stubTripHeader("ARRIVED_DROP", "RAZORPAY_UPI", new BigDecimal("200.00"));
        when(jdbc.query(contains("FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("FROM public.bookings WHERE vehicle_id = ?"), anyRowMapper(), eq(vehicleId), eq(bookingId)))
                .thenReturn(List.of());
        stubHistoryHeader("RAZORPAY_UPI", new BigDecimal("200.00"));
        stubStops();

        DriverTripHistoryItemDto completed = service.submitProofOfDelivery(
                userId,
                bookingId,
                new SubmitPodRequest("Vikram", "POD-901", "handover.jpg", null, null, null, true)
        );

        assertEquals("COMPLETED", completed.status());
        verify(jdbc).update(
                contains("INSERT INTO public.delivery_proofs"),
                eq(bookingId),
                eq(driverId),
                eq("Vikram"),
                eq("POD-901"),
                any(),
                any(),
                eq(false),
                eq(new BigDecimal("0.00"))
        );
    }

    @Test
    void submitPodForCodUpdatesCashDueBlocksAndSkipsReleaseWhenAnotherBookingActive() {
        stubDriverLookup();
        stubBookingLock(driverId, vehicleId, "ARRIVED_DROP");
        stubDriverPodLock(new BigDecimal("1475.00"), new BigDecimal("1500.00"));
        stubVehicleAndAssignmentLock();
        stubTripHeader("ARRIVED_DROP", "CASH_ON_DELIVERY", new BigDecimal("200.00"));
        when(jdbc.query(contains("FROM public.bookings WHERE driver_id = ?"), anyRowMapper(), eq(driverId), eq(bookingId)))
                .thenReturn(List.of(UUID.randomUUID()));
        when(jdbc.query(contains("FROM public.bookings WHERE vehicle_id = ?"), anyRowMapper(), eq(vehicleId), eq(bookingId)))
                .thenReturn(List.of(UUID.randomUUID()));
        stubHistoryHeader("CASH_ON_DELIVERY", new BigDecimal("200.00"));
        stubStops();

        DriverTripHistoryItemDto completed = service.submitProofOfDelivery(
                userId,
                bookingId,
                new SubmitPodRequest("Vikram", "POD-COD", "handover.jpg", null, null, null, true)
        );

        assertEquals("COMPLETED", completed.status());
        verify(jdbc).update(contains("'PLATFORM_COMMISSION'::public.earning_entry_type"), eq(driverId), eq(bookingId), eq(new BigDecimal("-30.00")), any());
        verify(jdbc).update(contains("cash_due_inr = ?, cash_jobs_blocked = ?"), eq(new BigDecimal("1505.00")), eq(true), eq(driverId));
        verify(jdbc, never()).update(contains("SET availability_status = 'ONLINE'"), eq(driverId));
        verify(jdbc, never()).update(contains("SET is_available = TRUE"), eq(vehicleId));
    }

    @Test
    void submitPodPreventsDuplicateSubmissionAndDoesNotMutateBookingOnProofInsertFailure() {
        stubDriverLookup();
        stubBookingLock(driverId, vehicleId, "IN_TRANSIT");
        stubDriverPodLock(BigDecimal.ZERO, new BigDecimal("1500.00"));
        stubVehicleAndAssignmentLock();
        stubTripHeader("IN_TRANSIT", "RAZORPAY_UPI", new BigDecimal("200.00"));
        when(jdbc.update(contains("INSERT INTO public.delivery_proofs"),
                any(), any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        ApiException ex = assertThrows(ApiException.class, () ->
                service.submitProofOfDelivery(
                        userId,
                        bookingId,
                        new SubmitPodRequest("Vikram", "POD-DUP", "handover.jpg", null, null, null, false)
                ));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("POD_ALREADY_SUBMITTED", ex.getErrorCode());
        verify(jdbc, never()).update(contains("SET status = 'COMPLETED'::public.booking_status"), any(), any());
        verify(jdbc, never()).update(contains("INSERT INTO public.driver_earnings"), any(), any(), any(), any());
    }

    @Test
    void submitPodMapsMissingMigration14TableAndColumnsSafely() {
        stubDriverLookup();
        stubBookingLock(driverId, vehicleId, "ARRIVED_DROP");
        when(jdbc.query(contains("SELECT id, cash_due_inr, cash_due_limit_inr FROM public.driver_profiles"), anyRowMapper(), eq(driverId)))
                .thenThrow(new BadSqlGrammarException("cash_due_inr", "SELECT",
                        new SQLException("column cash_due_inr does not exist", "42703")));

        ApiException colEx = assertThrows(ApiException.class, () ->
                service.submitProofOfDelivery(
                        userId,
                        bookingId,
                        new SubmitPodRequest("Vikram", "POD-1", "handover.jpg", null, null, null, false)
                ));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, colEx.getStatus());
        assertEquals("SCHEMA_MIGRATION_REQUIRED", colEx.getErrorCode());

        stubDriverPodLock(BigDecimal.ZERO, new BigDecimal("1500.00"));
        stubVehicleAndAssignmentLock();
        stubTripHeader("ARRIVED_DROP", "RAZORPAY_UPI", new BigDecimal("200.00"));
        when(jdbc.update(contains("INSERT INTO public.delivery_proofs"),
                any(), any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new BadSqlGrammarException("delivery_proofs", "INSERT",
                        new SQLException("relation \"public.delivery_proofs\" does not exist", "42P01")));

        ApiException tableEx = assertThrows(ApiException.class, () ->
                service.submitProofOfDelivery(
                        userId,
                        bookingId,
                        new SubmitPodRequest("Vikram", "POD-1", "handover.jpg", null, null, null, false)
                ));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, tableEx.getStatus());
        assertEquals("SCHEMA_MIGRATION_REQUIRED", tableEx.getErrorCode());
    }

    private void stubDriverLookup() {
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ?"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(driverId));
    }

    private void stubBookingLock(UUID ownerDriverId, UUID vId, String status) {
        when(jdbc.query(contains("FROM public.bookings WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(bookingId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bookingId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(ownerDriverId);
                    when(rs.getObject("vehicle_id", UUID.class)).thenReturn(vId);
                    when(rs.getString("status")).thenReturn(status);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubDriverPodLock(BigDecimal cashDue, BigDecimal cashLimit) {
        when(jdbc.query(contains("FROM public.driver_profiles WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(driverId);
                    when(rs.getBigDecimal("cash_due_inr")).thenReturn(cashDue);
                    when(rs.getBigDecimal("cash_due_limit_inr")).thenReturn(cashLimit);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubVehicleAndAssignmentLock() {
        when(jdbc.query(contains("FROM public.vehicles WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(vehicleId)))
                .thenReturn(List.of(vehicleId));
        when(jdbc.query(contains("FROM public.driver_assignments WHERE booking_id = ?"), anyRowMapper(), eq(bookingId), eq(driverId)))
                .thenReturn(List.of(UUID.randomUUID()));
    }

    private void stubTripHeader(String status, String paymentMethod, BigDecimal fareInr) {
        when(jdbc.query(contains("AS estimated_fare_inr"), anyRowMapper(), eq(bookingId), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("booking_id", UUID.class)).thenReturn(bookingId);
                    when(rs.getString("booking_number")).thenReturn("PM-BLR-9012");
                    when(rs.getString("booking_status")).thenReturn(status);
                    when(rs.getBigDecimal("estimated_fare_inr")).thenReturn(fareInr);
                    when(rs.getBigDecimal("platform_commission_pct")).thenReturn(new BigDecimal("15.00"));
                    when(rs.getString("payment_method")).thenReturn(paymentMethod);
                    when(rs.getBigDecimal("payment_amount_inr")).thenReturn(fareInr);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubHistoryHeader(String paymentMethod, BigDecimal fareInr) {
        when(jdbc.query(contains("dpod.recipient_name AS pod_recipient_name"), anyRowMapper(), eq(bookingId), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("booking_id", UUID.class)).thenReturn(bookingId);
                    when(rs.getString("booking_number")).thenReturn("PM-BLR-9012");
                    when(rs.getString("booking_status")).thenReturn("COMPLETED");
                    when(rs.getString("city")).thenReturn("Bengaluru");
                    when(rs.getString("goods_description")).thenReturn("Parcel");
                    when(rs.getBigDecimal("estimated_weight_kg")).thenReturn(new BigDecimal("3.00"));
                    when(rs.getBigDecimal("estimated_distance_km")).thenReturn(new BigDecimal("6.00"));
                    when(rs.getBigDecimal("final_fare_inr")).thenReturn(fareInr);
                    when(rs.getBigDecimal("platform_commission_pct")).thenReturn(new BigDecimal("15.00"));
                    when(rs.getString("payment_method")).thenReturn(paymentMethod);
                    when(rs.getBigDecimal("payment_amount_inr")).thenReturn(fareInr);
                    when(rs.getString("currency")).thenReturn("INR");
                    when(rs.getTimestamp("completed_at")).thenReturn(Timestamp.from(Instant.now()));
                    when(rs.getString("pod_recipient_name")).thenReturn("Vikram");
                    when(rs.getString("pod_handover_reference")).thenReturn("POD-901");
                    when(rs.getString("pod_photo_path")).thenReturn(userId + "/pod.jpg");
                    when(rs.getObject("pod_cash_confirmed")).thenReturn(false);
                    when(rs.getBigDecimal("pod_cash_collected_inr")).thenReturn(BigDecimal.ZERO);
                    when(rs.getTimestamp("pod_delivered_at")).thenReturn(Timestamp.from(Instant.now()));
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubStops() {
        when(jdbc.query(contains("FROM public.booking_stops"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
    }

    @SuppressWarnings("unchecked")
    private <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }
}
