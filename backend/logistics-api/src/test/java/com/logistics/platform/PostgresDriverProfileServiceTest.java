package com.logistics.platform;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.common.exception.ForbiddenException;
import com.logistics.platform.common.exception.ResourceNotFoundException;
import com.logistics.platform.driver.dto.ApplyDriverRequest;
import com.logistics.platform.driver.dto.DriverPortalProfileResponse;
import com.logistics.platform.driver.dto.DriverReviewDto;
import com.logistics.platform.driver.dto.UpdateBankDetailsRequest;
import com.logistics.platform.driver.dto.UpdateDriverPortalAvailabilityRequest;
import com.logistics.platform.driver.dto.UpdateDriverPortalProfileRequest;
import com.logistics.platform.driver.dto.UpdateServiceAreasRequest;
import com.logistics.platform.driver.service.PostgresDriverProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostgresDriverProfileServiceTest {

    private JdbcTemplate jdbc;
    private PostgresDriverProfileService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID driverId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        service = new PostgresDriverProfileService(jdbc);
    }

    @Test
    void applyAsDriverCreatesNotSubmittedProfileAndGrantsDriverRole() throws Exception {
        when(jdbc.query(contains("SELECT account_status::TEXT FROM public.profiles"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of("ACTIVE"));
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ? FOR UPDATE"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of());
        stubLoadedProfile("NOT_SUBMITTED", "OFFLINE", null);

        ApplyDriverRequest request = new ApplyDriverRequest(
                "Karthik Gowda",
                "+919845012345",
                "Bengaluru",
                "English / Kannada",
                List.of("Indiranagar", "Koramangala"),
                true
        );

        DriverPortalProfileResponse result = service.applyAsDriver(userId, request);

        assertEquals(driverId, result.id());
        assertEquals("NOT_SUBMITTED", result.kycStatus());
        assertEquals("OFFLINE", result.availabilityStatus());
        verify(jdbc).update(contains("INSERT INTO public.driver_profiles"),
                eq(userId), eq("Bengaluru"), eq("English / Kannada"), eq("English / Kannada"), eq("Indiranagar,Koramangala"));
        verify(jdbc).update(contains("INSERT INTO public.user_roles"), eq(userId), eq(userId));
    }

    @Test
    void applyAsDriverRejectsSuspendedAccount() {
        when(jdbc.query(contains("SELECT account_status::TEXT FROM public.profiles"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of("SUSPENDED"));

        ApplyDriverRequest request = new ApplyDriverRequest(
                "Karthik Gowda",
                "+919845012345",
                "Bengaluru",
                "English / Kannada",
                List.of("Indiranagar"),
                true
        );

        assertThrows(ForbiddenException.class, () -> service.applyAsDriver(userId, request));
    }

    @Test
    void getProfileThrowsNotFoundWhenDriverMissing() {
        when(jdbc.query(contains("FROM public.driver_profiles dp"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of());

        assertThrows(ResourceNotFoundException.class, () -> service.getProfile(userId));
    }

    @Test
    void getProfileMapsDriverProfileAndBankDetails() throws Exception {
        stubLoadedProfile("APPROVED", "ONLINE", "PENDING");

        DriverPortalProfileResponse profile = service.getProfile(userId);

        assertEquals(driverId, profile.id());
        assertEquals(userId, profile.profileId());
        assertEquals("Karthik Gowda", profile.fullName());
        assertEquals("+919845012345", profile.phoneE164());
        assertEquals("Bengaluru", profile.operatingCity());
        assertEquals(List.of("Indiranagar", "Koramangala"), profile.serviceAreas());
        assertEquals(8, profile.serviceRadiusKm());
        assertNotNull(profile.bankDetails());
        assertEquals("XXXXXXXX7412", profile.bankDetails().accountNumberMasked());
        assertEquals("PENDING", profile.bankDetails().verificationStatus());
    }

    @Test
    void getProfileNormalizesOnlinePendingDriverToOffline() throws Exception {
        stubLoadedProfile("PENDING", "ONLINE", "PENDING");

        DriverPortalProfileResponse profile = service.getProfile(userId);

        assertEquals("PENDING", profile.kycStatus());
        assertEquals("OFFLINE", profile.availabilityStatus());
        verify(jdbc).update(
                contains("SET availability_status = 'OFFLINE'::public.driver_availability"),
                eq(driverId)
        );
    }

    @Test
    void updateProfileRejectsDuplicatePhoneWith409() {
        stubDriverIdLookup();
        when(jdbc.update(contains("UPDATE public.profiles SET full_name"), eq("Karthik Gowda"), eq("+919845012345"), eq(userId)))
                .thenThrow(new DataIntegrityViolationException("duplicate key value"));

        UpdateDriverPortalProfileRequest request = new UpdateDriverPortalProfileRequest(
                "Karthik Gowda",
                "+919845012345",
                "+919845099887",
                "Bengaluru",
                "English / Kannada"
        );

        ApiException ex = assertThrows(ApiException.class, () -> service.updateProfile(userId, request));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("PHONE_ALREADY_IN_USE", ex.getErrorCode());
    }

    @Test
    void updateAvailabilityRejectsOnlineWhenKycNotApproved() {
        stubAvailabilityLock("PENDING", "OFFLINE");
        when(jdbc.queryForObject(contains("FROM public.bookings WHERE driver_id"), eq(Long.class), eq(driverId)))
                .thenReturn(0L);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.updateAvailability(userId, new UpdateDriverPortalAvailabilityRequest("ONLINE"))
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("KYC_NOT_APPROVED", ex.getErrorCode());
    }

    @Test
    void updateAvailabilityRejectsOfflineDuringActiveTrip() {
        stubAvailabilityLock("APPROVED", "ON_TRIP");
        when(jdbc.queryForObject(contains("FROM public.bookings WHERE driver_id"), eq(Long.class), eq(driverId)))
                .thenReturn(1L);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.updateAvailability(userId, new UpdateDriverPortalAvailabilityRequest("OFFLINE"))
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("ACTIVE_TRIP_IN_PROGRESS", ex.getErrorCode());
    }

    @Test
    void updateAvailabilityRejectsForcingOnTripWithoutActiveBooking() {
        stubAvailabilityLock("APPROVED", "ONLINE");
        when(jdbc.queryForObject(contains("FROM public.bookings WHERE driver_id"), eq(Long.class), eq(driverId)))
                .thenReturn(0L);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.updateAvailability(userId, new UpdateDriverPortalAvailabilityRequest("ON_TRIP"))
        );

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("INVALID_AVAILABILITY_TRANSITION", ex.getErrorCode());
    }

    @Test
    void updateAvailabilityAllowsOnlineWhenKycApprovedAndNoActiveTrip() throws Exception {
        stubAvailabilityLock("APPROVED", "OFFLINE");
        when(jdbc.queryForObject(contains("FROM public.bookings WHERE driver_id"), eq(Long.class), eq(driverId)))
                .thenReturn(0L);
        stubLoadedProfile("APPROVED", "ONLINE", "APPROVED");

        DriverPortalProfileResponse updated = service.updateAvailability(userId, new UpdateDriverPortalAvailabilityRequest("ONLINE"));

        assertEquals("ONLINE", updated.availabilityStatus());
        verify(jdbc).update(
                contains("UPDATE public.driver_profiles SET availability_status"),
                eq("ONLINE"),
                eq(driverId)
        );
    }

    @Test
    void updateServiceAreasRejectsUnsupportedZone() {
        stubDriverIdLookup();

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.updateServiceAreas(userId, new UpdateServiceAreasRequest(List.of("Andheri West"), 5))
        );

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("INVALID_SERVICE_AREA", ex.getErrorCode());
    }

    @Test
    void updateBankDetailsMasksAccountAndAlwaysPersistsPendingStatus() throws Exception {
        stubDriverIdLookup();
        stubLoadedProfile("APPROVED", "OFFLINE", "PENDING");

        UpdateBankDetailsRequest request = new UpdateBankDetailsRequest(
                "Karthik Gowda",
                "HDFC Bank",
                "12345678907412",
                "HDFC0001234",
                "karthik@okhdfcbank"
        );

        DriverPortalProfileResponse response = service.updateBankDetails(userId, request);

        verify(jdbc).update(
                contains("INSERT INTO public.driver_bank_accounts"),
                eq(driverId),
                eq("Karthik Gowda"),
                eq("HDFC Bank"),
                eq("XXXXXXXXXX7412"),
                eq("HDFC0001234"),
                eq("karthik@okhdfcbank")
        );
        assertEquals("PENDING", response.bankDetails().verificationStatus());
    }

    @Test
    void getReviewsReturnsJoinedBookingReviews() throws Exception {
        stubDriverIdLookup();
        UUID reviewId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-23T14:30:00Z");

        when(jdbc.query(contains("FROM public.reviews r"), anyRowMapper(), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(reviewId);
                    when(rs.getString("booking_number")).thenReturn("PM-20261223-8790");
                    when(rs.getInt("rating")).thenReturn(5);
                    when(rs.getString("comment")).thenReturn("Fast delivery");
                    when(rs.getTimestamp("created_at")).thenReturn(Timestamp.from(createdAt));
                    return List.of(mapper.mapRow(rs, 0));
                });

        List<DriverReviewDto> reviews = service.getReviews(userId);

        assertEquals(1, reviews.size());
        assertEquals("PM-20261223-8790", reviews.getFirst().bookingNumber());
        assertEquals(5, reviews.getFirst().rating());
    }

    private void stubDriverIdLookup() {
        when(jdbc.query(contains("SELECT id FROM public.driver_profiles WHERE user_id = ?"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(driverId));
    }

    private void stubAvailabilityLock(String kycStatus, String availabilityStatus) {
        when(jdbc.query(contains("FOR UPDATE"), anyRowMapper(), eq(userId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(driverId);
                    when(rs.getString("kyc_status")).thenReturn(kycStatus);
                    when(rs.getString("availability_status")).thenReturn(availabilityStatus);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubLoadedProfile(String kycStatus, String availabilityStatus, String bankVerificationStatus) throws Exception {
        Array zonesArray = mock(Array.class);
        when(zonesArray.getArray()).thenReturn(new String[]{"Indiranagar", "Koramangala"});

        when(jdbc.query(contains("FROM public.driver_profiles dp"), anyRowMapper(), eq(userId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(driverId);
                    when(rs.getObject("profile_id", UUID.class)).thenReturn(userId);
                    when(rs.getString("full_name")).thenReturn("Karthik Gowda");
                    when(rs.getString("email")).thenReturn("karthik@parcelmithra.example");
                    when(rs.getString("phone_e164")).thenReturn("+919845012345");
                    when(rs.getString("emergency_contact")).thenReturn("+919845099887");
                    when(rs.getString("operating_city")).thenReturn("Bengaluru");
                    when(rs.getString("preferred_language")).thenReturn("English / Kannada");
                    when(rs.getString("role")).thenReturn("DRIVER");
                    when(rs.getString("account_status")).thenReturn("ACTIVE");
                    when(rs.getString("kyc_status")).thenReturn(kycStatus);
                    when(rs.getString("license_number")).thenReturn("KA0320210045812");
                    when(rs.getDate("license_expiry_date")).thenReturn(Date.valueOf(LocalDate.of(2031, 8, 14)));
                    when(rs.getString("availability_status")).thenReturn(availabilityStatus);
                    when(rs.getBigDecimal("rating_avg")).thenReturn(new BigDecimal("4.86"));
                    when(rs.getObject("completed_trips_count")).thenReturn(148);
                    when(rs.getArray("service_areas")).thenReturn(zonesArray);
                    when(rs.getObject("service_radius_km")).thenReturn(8);
                    when(rs.getBigDecimal("cash_due_inr")).thenReturn(new BigDecimal("185.00"));
                    when(rs.getBigDecimal("cash_due_limit_inr")).thenReturn(new BigDecimal("1500.00"));
                    when(rs.getObject("cash_jobs_blocked")).thenReturn(false);
                    when(rs.getString("bank_account_holder_name")).thenReturn("Karthik Gowda");
                    when(rs.getString("bank_name")).thenReturn("HDFC Bank");
                    when(rs.getString("bank_account_number_masked")).thenReturn("XXXXXXXX7412");
                    when(rs.getString("bank_ifsc_code")).thenReturn("HDFC0001234");
                    when(rs.getString("bank_upi_id")).thenReturn("karthik@okhdfcbank");
                    when(rs.getString("bank_verification_status")).thenReturn(bankVerificationStatus);
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    @SuppressWarnings("unchecked")
    private <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }
}
