package com.logistics.platform.dispatch.service;

import com.logistics.platform.dispatch.dto.AdminAssignDriverRequest;
import com.logistics.platform.dispatch.dto.DispatchResultResponse;
import com.logistics.platform.dispatch.dto.DriverOfferResponse;

import java.util.List;
import java.util.UUID;

/**
 * Dispatch and driver-assignment service for Parcel Mithra two-wheeler deliveries.
 */
public interface DispatchService {

    DispatchResultResponse dispatchBooking(UUID bookingId, UUID adminUserId);

    List<DriverOfferResponse> listDriverOffers(UUID authenticatedUserId, String statusFilter);

    DriverOfferResponse getDriverOffer(UUID assignmentId, UUID authenticatedUserId);

    DispatchResultResponse acceptOffer(UUID assignmentId, UUID authenticatedUserId);

    DispatchResultResponse declineOffer(UUID assignmentId, String reason, UUID authenticatedUserId);

    int expireStaleOffers();

    DispatchResultResponse adminAssignOrReassign(UUID bookingId, AdminAssignDriverRequest request, UUID adminUserId);

    List<DispatchResultResponse> listBookingAssignments(UUID bookingId);
}
