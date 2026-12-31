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

    /**
     * Computes great-circle distance in kilometres between two WGS-84 coordinates.
     */
    static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        final double earthRadiusKm = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return Math.round(earthRadiusKm * c * 100.0) / 100.0;
    }
}
