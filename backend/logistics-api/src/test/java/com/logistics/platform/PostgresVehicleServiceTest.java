package com.logistics.platform;

import com.logistics.platform.common.constants.TwoWheelerCategory;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.vehicle.dto.SaveVehicleRequest;
import com.logistics.platform.vehicle.dto.TwoWheelerVehicleResponse;
import com.logistics.platform.vehicle.service.PostgresTwoWheelerVehicleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostgresVehicleServiceTest {

    private JdbcTemplate jdbc;
    private PostgresTwoWheelerVehicleService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();
    private final UUID otherDriverId = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        service = new PostgresTwoWheelerVehicleService(jdbc);
    }

    private SaveVehicleRequest validRequest(String regNumber, String twoWheelerType, BigDecimal payloadKg) {
        return new SaveVehicleRequest(
                "TWO_WHEELER",
                twoWheelerType,
                regNumber,
                "Ather",
                "450X Pro",
                payloadKg,
                new BigDecimal("1.60"),
                new BigDecimal("1.30"),
                new BigDecimal("1.40"),
                "ACKO-BLR-994120",
                LocalDate.now().plusYears(1),
                true
        );
    }

    @Test
    void getDriverVehicleReturnsNullWhenNoneRegistered() {
        stubDriverLookup();
        when(jdbc.query(contains("FROM public.vehicles v"), anyRowMapper(), eq(driverId)))
                .thenReturn(List.of());

        assertNull(service.getDriverVehicle(userId));
    }

    @Test
    void registerVehicleRejectsNonTwoWheelerAndOver50Kg() {
        ApiException non2w = assertThrows(ApiException.class, () ->
                service.registerVehicle(userId, validRequest("KA03MN4821", "THREE_WHEELER", new BigDecimal("25.00"))));
        assertEquals(HttpStatus.BAD_REQUEST, non2w.getStatus());
        assertEquals(TwoWheelerCategory.ERROR_CODE, non2w.getErrorCode());

        ApiException heavy = assertThrows(ApiException.class, () ->
                service.registerVehicle(userId, validRequest("KA03MN4821", "SCOOTER", new BigDecimal("50.01"))));
        assertEquals(HttpStatus.BAD_REQUEST, heavy.getStatus());
        assertEquals("PAYLOAD_LIMIT_EXCEEDED", heavy.getErrorCode());
    }

    @Test
    void registerVehicleNormalizesPlateResolvesCategoryAndPersistsPending() throws Exception {
        stubDriverLookup();
        stubCategoryLookup("ELECTRIC_TWO_WHEELER");
        when(jdbc.queryForObject(
                contains("INSERT INTO public.vehicles"),
                eq(UUID.class),
                eq(driverId),
                eq(categoryId),
                eq("KA03MN4821"),
                eq("Ather"),
                eq("450X Pro"),
                eq(new BigDecimal("25.00")),
                eq(new BigDecimal("1.60")),
                eq(new BigDecimal("1.30")),
                eq(new BigDecimal("1.40")),
                eq("ACKO-BLR-994120"),
                any(Date.class),
                eq(true)
        )).thenReturn(vehicleId);
        stubVehicleById("KA03MN4821", "PENDING");

        TwoWheelerVehicleResponse response = service.registerVehicle(
                userId,
                validRequest("ka-03 mn 4821", "ELECTRIC_TWO_WHEELER", new BigDecimal("25.00"))
        );

        assertEquals(vehicleId, response.id());
        assertEquals("TWO_WHEELER", response.category());
        assertEquals("KA03MN4821", response.registrationNumber());
        assertEquals("PENDING", response.verificationStatus());
    }

    @Test
    void registerVehicleMapsDuplicatePlateTo409Conflict() {
        stubDriverLookup();
        stubCategoryLookup("SCOOTER");
        when(jdbc.queryForObject(contains("INSERT INTO public.vehicles"), eq(UUID.class),
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new DataIntegrityViolationException("unique violation"));

        ApiException ex = assertThrows(ApiException.class, () ->
                service.registerVehicle(userId, validRequest("KA03MN4821", "SCOOTER", new BigDecimal("25.00"))));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("VEHICLE_REGISTRATION_EXISTS", ex.getErrorCode());
    }

    @Test
    void updateVehicleRejectsCrossDriverOwnershipWith403() {
        stubDriverLookup();
        stubExistingVehicleLock(otherDriverId, "KA01AB1234", "APPROVED");

        ApiException ex = assertThrows(ApiException.class, () ->
                service.updateVehicle(userId, vehicleId, validRequest("KA01AB1234", "SCOOTER", new BigDecimal("25.00"))));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("VEHICLE_OWNERSHIP_FORBIDDEN", ex.getErrorCode());
    }

    @Test
    void updateVehicleResetsComplianceToPendingWhenRegistrationChanges() throws Exception {
        stubDriverLookup();
        stubExistingVehicleLock(driverId, "KA01AB1234", "APPROVED");
        stubCategoryLookup("MOTORCYCLE");
        stubVehicleById("KA03MN9999", "PENDING");

        TwoWheelerVehicleResponse updated = service.updateVehicle(
                userId,
                vehicleId,
                validRequest("KA03MN9999", "MOTORCYCLE", new BigDecimal("20.00"))
        );

        assertEquals("PENDING", updated.verificationStatus());
        verify(jdbc).update(
                contains("UPDATE public.vehicles SET"),
                eq(categoryId),
                eq("KA03MN9999"),
                eq("Ather"),
                eq("450X Pro"),
                eq(new BigDecimal("20.00")),
                any(), any(), any(), any(), any(),
                eq("PENDING"),
                eq(true), eq(true), eq(true), eq(true), eq(true),
                eq(vehicleId),
                eq(driverId)
        );
    }

    @Test
    void updateVehiclePreservesComplianceWhenRegistrationUnchanged() throws Exception {
        stubDriverLookup();
        stubExistingVehicleLock(driverId, "KA03MN4821", "APPROVED");
        stubCategoryLookup("ELECTRIC_TWO_WHEELER");
        stubVehicleById("KA03MN4821", "APPROVED");

        TwoWheelerVehicleResponse updated = service.updateVehicle(
                userId,
                vehicleId,
                validRequest("KA03MN4821", "ELECTRIC_TWO_WHEELER", new BigDecimal("25.00"))
        );

        assertEquals("APPROVED", updated.verificationStatus());
        verify(jdbc).update(
                contains("UPDATE public.vehicles SET"),
                eq(categoryId),
                eq("KA03MN4821"),
                any(), any(), any(), any(), any(), any(), any(), any(),
                eq("APPROVED"),
                eq(false), eq(false), eq(false), eq(false), eq(true),
                eq(vehicleId),
                eq(driverId)
        );
    }

    private void stubDriverLookup() {
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ?"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(driverId));
    }

    private void stubCategoryLookup(String code) {
        when(jdbc.query(contains("SELECT id FROM public.vehicle_categories WHERE code = ?"), anyRowMapper(), eq(code)))
                .thenReturn(List.of(categoryId));
    }

    private void stubExistingVehicleLock(UUID ownerDriverId, String regNumber, String complianceStatus) {
        when(jdbc.query(contains("FROM public.vehicles WHERE id = ? FOR UPDATE"), anyRowMapper(), eq(vehicleId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(vehicleId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(ownerDriverId);
                    when(rs.getString("registration_number")).thenReturn(regNumber);
                    when(rs.getString("compliance_status")).thenReturn(complianceStatus);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubVehicleById(String regNumber, String complianceStatus) throws Exception {
        when(jdbc.query(contains("WHERE v.id = ?"), anyRowMapper(), eq(vehicleId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(vehicleId);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(driverId);
                    when(rs.getString("two_wheeler_type")).thenReturn("ELECTRIC_TWO_WHEELER");
                    when(rs.getString("registration_number")).thenReturn(regNumber);
                    when(rs.getString("make")).thenReturn("Ather");
                    when(rs.getString("model")).thenReturn("450X Pro");
                    when(rs.getBigDecimal("payload_capacity_kg")).thenReturn(new BigDecimal("25.00"));
                    when(rs.getBigDecimal("length_ft")).thenReturn(new BigDecimal("1.60"));
                    when(rs.getBigDecimal("width_ft")).thenReturn(new BigDecimal("1.30"));
                    when(rs.getBigDecimal("height_ft")).thenReturn(new BigDecimal("1.40"));
                    when(rs.getString("rc_doc_path")).thenReturn(userId + "/vehicleRc-123.pdf");
                    when(rs.getString("insurance_doc_path")).thenReturn(userId + "/insurance-456.pdf");
                    when(rs.getString("insurance_policy_number")).thenReturn("ACKO-BLR-994120");
                    when(rs.getDate("insurance_expiry_date")).thenReturn(Date.valueOf(LocalDate.now().plusYears(1)));
                    when(rs.getString("verification_status")).thenReturn(complianceStatus);
                    when(rs.getObject("is_active")).thenReturn(true);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    @SuppressWarnings("unchecked")
    private <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }
}
