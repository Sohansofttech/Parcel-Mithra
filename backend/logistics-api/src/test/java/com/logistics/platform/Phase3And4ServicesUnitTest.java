package com.logistics.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.booking.service.BookingService.PickupOtpIssuedResponse;
import com.logistics.platform.booking.service.PostgresBookingService;
import com.logistics.platform.common.constants.BookingStatus;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.config.AppIntegrationProperties;
import com.logistics.platform.customer.service.CustomerSupportService;
import com.logistics.platform.customer.service.CustomerSupportService.CreateCustomerTicketRequest;
import com.logistics.platform.customer.service.CustomerSupportService.CustomerSupportTicketDto;
import com.logistics.platform.dispatch.service.DispatchService;
import com.logistics.platform.driver.dto.DriverPortalProfileResponse;
import com.logistics.platform.driver.dto.UpdateDriverPortalAvailabilityRequest;
import com.logistics.platform.driver.service.PostgresDriverProfileService;
import com.logistics.platform.payment.service.PaymentService;
import com.logistics.platform.payment.service.PaymentService.PaymentView;
import com.logistics.platform.payment.service.RazorpayClient;
import com.logistics.platform.pricing.config.GoogleMapsProperties;
import com.logistics.platform.pricing.service.GoogleMapsRouteDistanceService;
import com.logistics.platform.pricing.service.RouteDistanceService.RouteMetrics;
import com.logistics.platform.review.service.ReviewService;
import com.logistics.platform.review.service.ReviewService.CreateReviewRequest;
import com.logistics.platform.review.service.ReviewService.ReviewResponse;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse.AssignedDriverSummary;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse.CustomerReviewSummary;
import com.logistics.platform.tracking.dto.CustomerTrackingResponse.ProofOfDeliverySummary;
import com.logistics.platform.tracking.service.PostgresTrackingService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class Phase3And4ServicesUnitTest {

    @SuppressWarnings("unchecked")
    private static <T> RowMapper<T> anyRowMapper() {
        return any(RowMapper.class);
    }

    @Test
    void recordCodPaymentTransitionsBookingToSearchingDriverAndDispatches() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DispatchService dispatchService = mock(DispatchService.class);
        RazorpayClient razorpayClient = new RazorpayClient(new AppIntegrationProperties(), new ObjectMapper());
        PaymentService paymentService = new PaymentService(jdbc, razorpayClient, new ObjectMapper(), dispatchService);

        UUID userId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        when(jdbc.queryForList(contains("FROM public.bookings b JOIN public.customer_profiles cp"), eq(bookingId)))
                .thenReturn(List.of(Map.of(
                        "id", bookingId,
                        "booking_number", "PM-COD-2026-01",
                        "customer_id", customerId,
                        "status", "REQUESTED",
                        "amount_inr", new BigDecimal("115.00"),
                        "owner_user_id", userId
                )));
        when(jdbc.queryForObject(contains("status = 'CAPTURED'::public.payment_status"), eq(Long.class), eq(bookingId)))
                .thenReturn(0L);
        when(jdbc.query(contains("payment_method = 'CASH_ON_DELIVERY'::public.payment_method"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.queryForObject(contains("FROM public.payments p JOIN public.bookings b"), anyRowMapper(), any(UUID.class)))
                .thenReturn(new PaymentView(
                        UUID.randomUUID(),
                        bookingId,
                        "PM-COD-2026-01",
                        new BigDecimal("115.00"),
                        "INR",
                        "CASH_ON_DELIVERY",
                        "PENDING",
                        null,
                        null,
                        false,
                        null,
                        null,
                        Instant.now()
                ));

        PaymentView view = paymentService.recordCodPayment(bookingId, userId);

        assertEquals("CASH_ON_DELIVERY", view.paymentMethod());
        assertEquals("PENDING", view.status());
        verify(jdbc).update(contains("INSERT INTO public.payments"), any(UUID.class), eq(bookingId), eq(customerId), eq(new BigDecimal("115.00")));
        verify(jdbc).update(contains("SET status = 'SEARCHING_DRIVER'::public.booking_status"), eq(bookingId));
        verify(dispatchService).dispatchBooking(bookingId, null);
    }

    @Test
    void recordCodPaymentRejectsWhenBookingAlreadyPaid() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RazorpayClient razorpayClient = new RazorpayClient(new AppIntegrationProperties(), new ObjectMapper());
        PaymentService paymentService = new PaymentService(jdbc, razorpayClient, new ObjectMapper(), null);

        UUID userId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        when(jdbc.queryForList(contains("FROM public.bookings b JOIN public.customer_profiles cp"), eq(bookingId)))
                .thenReturn(List.of(Map.of(
                        "id", bookingId,
                        "booking_number", "PM-PAID-01",
                        "customer_id", UUID.randomUUID(),
                        "status", "SEARCHING_DRIVER",
                        "amount_inr", new BigDecimal("99.00"),
                        "owner_user_id", userId
                )));
        when(jdbc.queryForObject(contains("status = 'CAPTURED'::public.payment_status"), eq(Long.class), eq(bookingId)))
                .thenReturn(1L);

        ApiException ex = assertThrows(ApiException.class, () -> paymentService.recordCodPayment(bookingId, userId));
        assertEquals("PAYMENT_ALREADY_COMPLETED", ex.getErrorCode());
    }

    @Test
    void generatePickupOtpIssuesFourDigitCodeAndStoresHash() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PostgresBookingService bookingService = new PostgresBookingService(jdbc, new ObjectMapper());

        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();

        when(jdbc.query(contains("FROM public.customer_profiles"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(customerId));
        when(jdbc.queryForList(contains("FROM public.bookings WHERE id = ? AND customer_id = ? FOR UPDATE"), eq(bookingId), eq(customerId)))
                .thenReturn(List.of(Map.of(
                        "id", bookingId,
                        "booking_number", "PM-OTP-1001",
                        "status", "DRIVER_ASSIGNED",
                        "driver_id", driverId
                )));

        PickupOtpIssuedResponse issued = bookingService.generatePickupOtp(bookingId, userId);

        assertEquals(bookingId, issued.bookingId());
        assertEquals("PM-OTP-1001", issued.bookingNumber());
        assertEquals("PICKUP", issued.otpType());
        assertTrue(issued.otp().matches("^\\d{4}$"));
        assertNotNull(issued.expiresAt());
        verify(jdbc).update(eq("UPDATE public.bookings SET pickup_otp_hash = ? WHERE id = ?"), anyString(), eq(bookingId));
        verify(jdbc).update(contains("INSERT INTO public.notifications"), eq(userId), eq(bookingId), eq("PICKUP_OTP"), contains("PM-OTP-1001"), contains(issued.otp()));
    }

    @Test
    void customerTrackingMasksDriverPhoneAndIncludesPodAndReviewOnCompletedBooking() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PostgresTrackingService trackingService = new PostgresTrackingService(jdbc);

        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID reviewId = UUID.randomUUID();

        when(jdbc.query(contains("FROM public.customer_profiles"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(customerId));
        when(jdbc.query(contains("WHERE b.id = ? AND b.customer_id = ?"), anyRowMapper(), eq(bookingId), eq(customerId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(bookingId);
                    when(rs.getString("booking_number")).thenReturn("PM-DONE-99");
                    when(rs.getString("status")).thenReturn(BookingStatus.COMPLETED.name());
                    when(rs.getObject("driver_id", UUID.class)).thenReturn(driverId);
                    when(rs.getObject("vehicle_id", UUID.class)).thenReturn(vehicleId);
                    when(rs.getString("vehicle_category")).thenReturn("SCOOTER");
                    when(rs.getBigDecimal("estimated_distance_km")).thenReturn(new BigDecimal("4.2"));
                    when(rs.getInt("estimated_duration_min")).thenReturn(15);
                    when(rs.getBigDecimal("quoted_amount_inr")).thenReturn(new BigDecimal("72.00"));
                    when(rs.getTimestamp("started_at")).thenReturn(Timestamp.from(Instant.parse("2026-12-30T09:00:00Z")));
                    when(rs.getTimestamp("completed_at")).thenReturn(Timestamp.from(Instant.parse("2026-12-30T09:20:00Z")));
                    return List.of(mapper.mapRow(rs, 0));
                });
        when(jdbc.query(contains("FROM public.booking_stops"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("FROM public.driver_profiles dp"), anyRowMapper(), eq(vehicleId), eq(driverId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getString("full_name")).thenReturn("Mahesh Gowda");
                    when(rs.getString("phone")).thenReturn("+919876543210");
                    when(rs.getBigDecimal("rating_avg")).thenReturn(new BigDecimal("4.9"));
                    when(rs.getString("registration_number")).thenReturn("KA03XY9999");
                    when(rs.getString("make")).thenReturn("TVS");
                    when(rs.getString("model")).thenReturn("Jupiter");
                    return List.of(mapper.mapRow(rs, 0));
                });
        when(jdbc.query(contains("FROM public.trip_tracking_events"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of());
        when(jdbc.query(contains("FROM public.delivery_proofs"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of(new ProofOfDeliverySummary("Ramesh", "Delivered at reception", true, true, Instant.parse("2026-12-30T09:20:00Z"))));
        when(jdbc.query(contains("FROM public.reviews"), anyRowMapper(), eq(bookingId)))
                .thenReturn(List.of(new CustomerReviewSummary(reviewId, 5, "Smooth delivery", Instant.parse("2026-12-30T09:25:00Z"))));

        CustomerTrackingResponse tracking = trackingService.getCustomerTracking(bookingId, userId, false);

        AssignedDriverSummary driver = tracking.driver();
        assertNotNull(driver);
        assertEquals("******3210", driver.phone());
        assertNotNull(tracking.proofOfDelivery());
        assertEquals("Ramesh", tracking.proofOfDelivery().recipientName());
        assertNotNull(tracking.review());
        assertEquals(5, tracking.review().rating());
        assertEquals("Smooth delivery", tracking.review().comment());
    }

    @Test
    void reviewServiceValidatesSubmissionPreventsDuplicateAndUpdatesDriverRating() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ReviewService reviewService = new ReviewService(jdbc);

        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        when(jdbc.queryForList(contains("FROM public.bookings b JOIN public.customer_profiles cp"), eq(bookingId)))
                .thenReturn(List.of(Map.of(
                        "id", bookingId,
                        "customer_id", customerId,
                        "driver_id", driverId,
                        "status", "COMPLETED",
                        "owner_user_id", userId
                )));
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM public.reviews"), eq(Long.class), eq(bookingId)))
                .thenReturn(0L);
        when(jdbc.queryForObject(contains("INSERT INTO public.reviews"), eq(Timestamp.class),
                any(UUID.class), eq(bookingId), eq(customerId), eq(driverId), eq(5), eq("Great rider")))
                .thenReturn(Timestamp.from(Instant.parse("2026-12-31T10:00:00Z")));

        ReviewResponse created = reviewService.submitReview(userId, new CreateReviewRequest(bookingId, 5, "  Great rider  "));
        assertEquals(5, created.rating());
        assertEquals("Great rider", created.comment());
        verify(jdbc).update(contains("UPDATE public.driver_profiles SET rating_avg"), eq(driverId), eq(driverId));

        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM public.reviews"), eq(Long.class), eq(bookingId)))
                .thenReturn(1L);
        ApiException dupEx = assertThrows(ApiException.class,
                () -> reviewService.submitReview(userId, new CreateReviewRequest(bookingId, 4, "Again")));
        assertEquals("REVIEW_ALREADY_SUBMITTED", dupEx.getErrorCode());
    }

    @Test
    void customerSupportServiceCreatesAndListsCustomerTickets() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        CustomerSupportService supportService = new CustomerSupportService(jdbc);

        UUID userId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-31T08:00:00Z");

        when(jdbc.queryForObject(contains("INSERT INTO public.support_tickets"), anyRowMapper(),
                anyString(), eq(userId), eq(null), eq("PAYMENT"), eq("Payment & Receipt Support"),
                eq("Razorpay charged twice for the same parcel order.")))
                .thenAnswer(inv -> {
                    String ticketNo = inv.getArgument(2);
                    assertTrue(ticketNo.startsWith("PM-TKT-"));
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(ticketId);
                    when(rs.getTimestamp("created_at")).thenReturn(Timestamp.from(createdAt));
                    return mapper.mapRow(rs, 0);
                });

        CustomerSupportTicketDto created = supportService.createTicket(
                userId,
                new CreateCustomerTicketRequest("PAYMENT", null, null, "Razorpay charged twice for the same parcel order.")
        );
        assertEquals(ticketId, created.id());
        assertEquals("PAYMENT", created.category());
        assertEquals("OPEN", created.status());

        when(jdbc.query(contains("FROM public.support_tickets t"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(created));
        assertEquals(1, supportService.listTickets(userId).size());
    }

    @Test
    void driverGoOnlineMarksApprovedActiveVehiclesAvailable() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PostgresDriverProfileService profileService = new PostgresDriverProfileService(jdbc);

        UUID userId = UUID.randomUUID();
        UUID driverId = UUID.randomUUID();

        when(jdbc.query(contains("FROM public.driver_profiles WHERE user_id = ? FOR UPDATE"), anyRowMapper(), eq(userId)))
                .thenAnswer(inv -> {
                    RowMapper<?> mapper = inv.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(driverId);
                    when(rs.getString("kyc_status")).thenReturn("APPROVED");
                    when(rs.getString("availability_status")).thenReturn("OFFLINE");
                    return List.of(mapper.mapRow(rs, 0));
                });
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM public.bookings WHERE driver_id = ?"), eq(Long.class), eq(driverId)))
                .thenReturn(0L);
        when(jdbc.query(contains("FROM public.driver_profiles dp"), anyRowMapper(), eq(userId)))
                .thenReturn(List.of(new DriverPortalProfileResponse(
                        driverId, userId, "Ramesh Rider", null, "+919876543210", null,
                        "Bengaluru", "English / Kannada", "DRIVER", "ACTIVE", "APPROVED",
                        "KA0120260001", null, "ONLINE", new BigDecimal("4.9"), 10,
                        List.of("Indiranagar"), 5, BigDecimal.ZERO, new BigDecimal("1500.00"), false, null
                )));

        DriverPortalProfileResponse updated = profileService.updateAvailability(
                userId,
                new UpdateDriverPortalAvailabilityRequest("ONLINE")
        );

        assertEquals("ONLINE", updated.availabilityStatus());
        verify(jdbc).update(contains("UPDATE public.vehicles SET is_available = TRUE"), eq(driverId));
    }

    @Test
    void googleMapsUnauthorizedThrowsInStrictModeAndFallsBackOnlyInDevWhenEnabled() {
        GoogleMapsProperties strictProps = new GoogleMapsProperties();
        strictProps.setServerApiKey("bad-key");
        strictProps.setAllowDevHaversineFallback(false);

        RestClient.Builder strictBuilder = RestClient.builder();
        MockRestServiceServer strictServer = MockRestServiceServer.bindTo(strictBuilder).build();
        strictServer.expect(requestTo(strictProps.getRoutesApiUrl()))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        GoogleMapsRouteDistanceService strictService = new GoogleMapsRouteDistanceService(
                strictBuilder.build(),
                strictProps,
                new MockEnvironment().withProperty("dummy", "1")
        );
        ApiException strictEx = assertThrows(ApiException.class,
                () -> strictService.calculateRoute(12.9784, 77.6408, 12.9352, 77.6245));
        assertEquals("MAPS_AUTH_FAILED", strictEx.getErrorCode());

        // Dev profile + allowDevHaversineFallback=true uses Haversine estimate on 401
        GoogleMapsProperties devProps = new GoogleMapsProperties();
        devProps.setServerApiKey("bad-key");
        devProps.setAllowDevHaversineFallback(true);
        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("dev");

        RestClient.Builder devBuilder = RestClient.builder();
        MockRestServiceServer devServer = MockRestServiceServer.bindTo(devBuilder).build();
        devServer.expect(requestTo(devProps.getRoutesApiUrl()))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        GoogleMapsRouteDistanceService devService = new GoogleMapsRouteDistanceService(devBuilder.build(), devProps, devEnv);
        RouteMetrics fallback = devService.calculateRoute(12.9784, 77.6408, 12.9352, 77.6245);
        assertTrue(fallback.distanceKm().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(fallback.durationMin() > 0);

        // Prod profile blocks fallback even if allowDevHaversineFallback=true
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        RestClient.Builder prodBuilder = RestClient.builder();
        MockRestServiceServer prodServer = MockRestServiceServer.bindTo(prodBuilder).build();
        prodServer.expect(requestTo(devProps.getRoutesApiUrl()))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        GoogleMapsRouteDistanceService prodService = new GoogleMapsRouteDistanceService(prodBuilder.build(), devProps, prodEnv);
        ApiException prodEx = assertThrows(ApiException.class,
                () -> prodService.calculateRoute(12.9784, 77.6408, 12.9352, 77.6245));
        assertEquals("MAPS_AUTH_FAILED", prodEx.getErrorCode());
    }
}
