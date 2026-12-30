package com.logistics.platform.dispatch.service;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.dispatch.dto.AdminAssignDriverRequest;
import com.logistics.platform.dispatch.dto.DispatchResultResponse;
import com.logistics.platform.dispatch.dto.DriverOfferResponse;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

/**
 * Fallback used when no {@link javax.sql.DataSource} bean exists (e.g. default {@code dev} profile).
 */
public class UnconfiguredDispatchService implements DispatchService {

    private ApiException notConfigured() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DATABASE_NOT_CONFIGURED",
                "Supabase PostgreSQL is not configured on this server. Activate profile dev-db or prod with SUPABASE_DB_* variables."
        );
    }

    @Override
    public DispatchResultResponse dispatchBooking(UUID bookingId, UUID adminUserId) {
        throw notConfigured();
    }

    @Override
    public List<DriverOfferResponse> listDriverOffers(UUID authenticatedUserId, String statusFilter) {
        throw notConfigured();
    }

    @Override
    public DriverOfferResponse getDriverOffer(UUID assignmentId, UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public DispatchResultResponse acceptOffer(UUID assignmentId, UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public DispatchResultResponse declineOffer(UUID assignmentId, String reason, UUID authenticatedUserId) {
        throw notConfigured();
    }

    @Override
    public int expireStaleOffers() {
        return 0;
    }

    @Override
    public DispatchResultResponse adminAssignOrReassign(UUID bookingId, AdminAssignDriverRequest request, UUID adminUserId) {
        throw notConfigured();
    }

    @Override
    public List<DispatchResultResponse> listBookingAssignments(UUID bookingId) {
        throw notConfigured();
    }
}
