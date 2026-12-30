import apiClient from '@/services/api/apiClient';
import {
  BOOKING_STATUS,
  DRIVER_AVAILABILITY,
  EARNING_ENTRY_TYPE,
} from '@/constants/appConstants';
import { runDriverService } from './driverServiceHelper';

const SAMPLE_TRANSITIONS = Object.freeze({
  [BOOKING_STATUS.DRIVER_ASSIGNED]: [
    'HEADING_TO_PICKUP',
    BOOKING_STATUS.DRIVER_ARRIVED_PICKUP,
    BOOKING_STATUS.CANCELLED_BY_DRIVER,
  ],
  HEADING_TO_PICKUP: [
    BOOKING_STATUS.DRIVER_ARRIVED_PICKUP,
    BOOKING_STATUS.CANCELLED_BY_DRIVER,
  ],
  [BOOKING_STATUS.DRIVER_ARRIVED_PICKUP]: [
    BOOKING_STATUS.LOADING,
    BOOKING_STATUS.CANCELLED_BY_DRIVER,
  ],
  [BOOKING_STATUS.LOADING]: [BOOKING_STATUS.IN_TRANSIT],
  [BOOKING_STATUS.IN_TRANSIT]: [BOOKING_STATUS.COMPLETED],
  [BOOKING_STATUS.ARRIVED_DROP]: [BOOKING_STATUS.COMPLETED],
});

function refreshSampleOfferExpiries(offers) {
  const now = Date.now();
  return offers.map((offer) => {
    if (
      offer.offerStatus === 'AVAILABLE' &&
      offer.expiresAt &&
      new Date(offer.expiresAt).getTime() <= now
    ) {
      return {
        ...offer,
        offerStatus: 'EXPIRED',
        status: BOOKING_STATUS.EXPIRED,
      };
    }
    return offer;
  });
}

export async function listJobOffers(params = {}, options = {}) {
  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.get('/driver/offers', { params }),
    sampleResolver: (store) => {
      store.jobOffers = refreshSampleOfferExpiries(store.jobOffers);
      if (params.status) {
        return store.jobOffers.filter(
          (offer) => offer.offerStatus === params.status
        );
      }
      return store.jobOffers;
    },
  });
}

export async function getJobDetails(jobId, options = {}) {
  if (!jobId) {
    throw new Error('Job ID is required.');
  }

  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.get(`/driver/offers/${jobId}`),
    sampleResolver: (store) => {
      store.jobOffers = refreshSampleOfferExpiries(store.jobOffers);
      const offer = store.jobOffers.find(
        (item) => item.id === jobId || item.bookingId === jobId
      );
      if (!offer) {
        throw new Error(`Job offer not found: ${jobId}`);
      }
      return offer;
    },
  });
}

export async function acceptJob(jobId, options = {}) {
  if (!jobId) {
    throw new Error('Job ID is required.');
  }

  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.post(`/driver/offers/${jobId}/accept`),
    sampleResolver: (store) => {
      store.jobOffers = refreshSampleOfferExpiries(store.jobOffers);
      if (store.profile.availabilityStatus === DRIVER_AVAILABILITY.OFFLINE) {
        throw new Error('Go ONLINE before accepting delivery offers.');
      }
      if (store.activeTrip) {
        throw new Error('Complete or cancel your active trip before accepting another job.');
      }

      const offer = store.jobOffers.find((item) => item.id === jobId);
      if (!offer) {
        throw new Error(`Job offer not found: ${jobId}`);
      }
      if (offer.offerStatus !== 'AVAILABLE') {
        throw new Error(`Offer is no longer available (${offer.offerStatus}).`);
      }
      if (
        offer.paymentMethod === 'CASH_ON_DELIVERY' &&
        store.profile.cashJobsBlocked
      ) {
        throw new Error(
          'Cash-on-delivery orders are paused until unpaid cash commission is settled.'
        );
      }

      const nowIso = new Date().toISOString();
      offer.offerStatus = 'ACCEPTED';
      offer.status = BOOKING_STATUS.DRIVER_ASSIGNED;

      const trip = {
        id: offer.bookingId,
        bookingNumber: offer.bookingNumber,
        status: BOOKING_STATUS.DRIVER_ASSIGNED,
        allowedTransitions: SAMPLE_TRANSITIONS[BOOKING_STATUS.DRIVER_ASSIGNED],
        vehicleCategory: offer.vehicleCategory,
        city: offer.city,
        goodsDescription: offer.goodsDescription,
        estimatedWeightKg: offer.estimatedWeightKg,
        estimatedDistanceKm: offer.estimatedDistanceKm,
        estimatedDurationMin: offer.estimatedDurationMin,
        estimatedFareInr: offer.estimatedFareInr,
        driverPayoutInr: offer.estimatedPayoutInr,
        paymentMethod: offer.paymentMethod || 'RAZORPAY_UPI',
        collectCashInr: Number(offer.collectCashInr) || 0,
        pickupOtpHint: offer.pickupOtpHint || '4821',
        deliveryOtpHint: offer.deliveryOtpHint || '9012',
        currency: offer.currency,
        startedAt: nowIso,
        stageTimestamps: {
          acceptedAt: nowIso,
        },
        stops: [
          { id: `${offer.bookingId}-pickup`, ...offer.pickupStop, arrivedAt: null },
          { id: `${offer.bookingId}-drop`, ...offer.dropStop, arrivedAt: null },
        ],
      };

      store.activeTrip = trip;
      store.profile.availabilityStatus = DRIVER_AVAILABILITY.ON_TRIP;
      return trip;
    },
  });
}

export async function declineJob(jobId, reason = '', options = {}) {
  if (!jobId) {
    throw new Error('Job ID is required.');
  }

  return runDriverService({
    env: options.env,
    liveRequest: () =>
      apiClient.post(`/driver/offers/${jobId}/decline`, { reason }),
    sampleResolver: (store) => {
      const offer = store.jobOffers.find((item) => item.id === jobId);
      if (!offer) {
        throw new Error(`Job offer not found: ${jobId}`);
      }
      offer.offerStatus = 'DECLINED';
      offer.declineReason = reason || 'Declined by driver';
      return offer;
    },
  });
}

export async function getActiveTrip(options = {}) {
  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.get('/driver/trips/active'),
    sampleResolver: (store) => store.activeTrip,
  });
}

export async function transitionTripStatus(
  tripId,
  nextStatus,
  metadata = {},
  options = {}
) {
  if (!tripId || !nextStatus) {
    throw new Error('Trip ID and next status are required.');
  }

  return runDriverService({
    env: options.env,
    liveRequest: () =>
      apiClient.post(`/driver/trips/${tripId}/transition`, {
        nextStatus,
        ...metadata,
      }),
    sampleResolver: (store) => {
      const trip = store.activeTrip;
      if (!trip || trip.id !== tripId) {
        throw new Error(`Active trip not found: ${tripId}`);
      }

      if (!trip.allowedTransitions.includes(nextStatus)) {
        throw new Error(
          `Transition from ${trip.status} to ${nextStatus} is not permitted.`
        );
      }

      if (nextStatus === BOOKING_STATUS.LOADING) {
        const enteredCode = String(metadata?.pickupCode || '').trim();
        if (!/^\d{4,6}$/.test(enteredCode)) {
          throw new Error('Enter the 4 to 6 digit Pickup Code from the sender.');
        }
        if (trip.pickupOtpHint && enteredCode !== trip.pickupOtpHint) {
          throw new Error(
            `Pickup Code does not match sender OTP (sample hint: ${trip.pickupOtpHint}).`
          );
        }
      }

      const nowIso = new Date().toISOString();
      trip.status = nextStatus;
      trip.allowedTransitions = SAMPLE_TRANSITIONS[nextStatus] || [];
      trip.stageTimestamps = {
        ...trip.stageTimestamps,
        [nextStatus]: nowIso,
      };
      if (nextStatus === BOOKING_STATUS.LOADING) {
        trip.pickupCodeVerifiedAt = nowIso;
      }

      if (nextStatus === BOOKING_STATUS.CANCELLED_BY_DRIVER) {
        store.tripHistory.unshift({
          id: trip.id,
          bookingNumber: trip.bookingNumber,
          status: BOOKING_STATUS.CANCELLED_BY_DRIVER,
          vehicleCategory: trip.vehicleCategory,
          city: trip.city,
          pickupArea: trip.stops[0]?.addressLine || 'Pickup',
          dropArea: trip.stops[trip.stops.length - 1]?.addressLine || 'Drop',
          goodsDescription: trip.goodsDescription,
          estimatedWeightKg: trip.estimatedWeightKg,
          estimatedDistanceKm: trip.estimatedDistanceKm,
          finalFareInr: 0,
          driverPayoutInr: 0,
          currency: trip.currency,
          completedAt: nowIso,
          cancellationReason: metadata.reason || 'Cancelled by driver',
          pod: null,
        });
        store.activeTrip = null;
        store.profile.availabilityStatus = DRIVER_AVAILABILITY.ONLINE;
      }

      return trip;
    },
  });
}

export async function submitProofOfDelivery(
  tripId,
  podPayload,
  options = {}
) {
  if (!tripId) {
    throw new Error('Trip ID is required.');
  }

  const handoverReference = podPayload?.handoverReference?.trim();
  const recipientName = podPayload?.recipientName?.trim();
  const hasPhoto = Boolean(podPayload?.photoFile || podPayload?.photoName);
  const hasSignature = Boolean(podPayload?.signatureDataUrl);

  if (!handoverReference && !recipientName) {
    throw new Error('Recipient name or handover reference is required for Proof of Delivery.');
  }

  if (!hasPhoto && !hasSignature) {
    throw new Error('Provide at least a delivery photo or recipient signature.');
  }

  return runDriverService({
    env: options.env,
    liveRequest: () =>
      apiClient.post(`/driver/trips/${tripId}/pod`, podPayload),
    sampleResolver: (store) => {
      const trip = store.activeTrip;
      if (!trip || trip.id !== tripId) {
        throw new Error(`Active trip not found: ${tripId}`);
      }

      if (
        trip.paymentMethod === 'CASH_ON_DELIVERY' &&
        !podPayload?.cashCollectedConfirmed
      ) {
        throw new Error(
          `Confirm collecting ₹${trip.collectCashInr} cash before completing this Cash-on-Delivery order.`
        );
      }

      const nowIso = new Date().toISOString();
      const podRecord = {
        recipientName: recipientName || 'Recipient',
        handoverReference: handoverReference || `POD-${Date.now()}`,
        photoName: podPayload?.photoFile?.name || podPayload?.photoName || null,
        photoPath: hasPhoto
          ? `pod/${store.profile.id}/${trip.id}/photo.jpg`
          : null,
        signaturePath: hasSignature
          ? `pod/${store.profile.id}/${trip.id}/signature.png`
          : null,
        cashCollectedConfirmed: Boolean(podPayload?.cashCollectedConfirmed),
        cashCollectedInr:
          trip.paymentMethod === 'CASH_ON_DELIVERY'
            ? Number(trip.collectCashInr) || 0
            : 0,
        deliveredAt: nowIso,
      };

      const completedTrip = {
        id: trip.id,
        bookingNumber: trip.bookingNumber,
        status: BOOKING_STATUS.COMPLETED,
        vehicleCategory: trip.vehicleCategory,
        city: trip.city,
        pickupArea: trip.stops[0]?.addressLine || 'Pickup',
        dropArea: trip.stops[trip.stops.length - 1]?.addressLine || 'Drop',
        goodsDescription: trip.goodsDescription,
        estimatedWeightKg: trip.estimatedWeightKg,
        estimatedDistanceKm: trip.estimatedDistanceKm,
        finalFareInr: trip.estimatedFareInr,
        driverPayoutInr: trip.driverPayoutInr,
        paymentMethod: trip.paymentMethod || 'RAZORPAY_UPI',
        collectCashInr: Number(trip.collectCashInr) || 0,
        currency: trip.currency,
        completedAt: nowIso,
        pod: podRecord,
      };

      store.tripHistory.unshift(completedTrip);
      const commissionAmount = Number(
        (trip.estimatedFareInr - trip.driverPayoutInr).toFixed(2)
      );

      if (trip.paymentMethod === 'CASH_ON_DELIVERY') {
        store.earningsLedger.unshift({
          id: `earn-cod-comm-${Date.now()}`,
          driverId: store.profile.id,
          bookingId: trip.id,
          bookingNumber: trip.bookingNumber,
          entryType: EARNING_ENTRY_TYPE.PLATFORM_COMMISSION,
          amountInr: -commissionAmount,
          currency: 'INR',
          description: `COD commission owed (cash collected ₹${trip.collectCashInr}) — ${trip.bookingNumber}`,
          settledAt: null,
          createdAt: nowIso,
        });
        const nextDue = Number(
          ((store.profile.cashDueInr || 0) + commissionAmount).toFixed(2)
        );
        store.profile.cashDueInr = nextDue;
        store.profile.cashJobsBlocked =
          nextDue >= (store.profile.cashDueLimitInr || 1500);
      } else {
        store.earningsLedger.unshift(
          {
            id: `earn-payout-${Date.now()}`,
            driverId: store.profile.id,
            bookingId: trip.id,
            bookingNumber: trip.bookingNumber,
            entryType: EARNING_ENTRY_TYPE.TRIP_PAYOUT,
            amountInr: trip.estimatedFareInr,
            currency: 'INR',
            description: `Trip fare credit — ${trip.bookingNumber}`,
            settledAt: null,
            createdAt: nowIso,
          },
          {
            id: `earn-comm-${Date.now() + 1}`,
            driverId: store.profile.id,
            bookingId: trip.id,
            bookingNumber: trip.bookingNumber,
            entryType: EARNING_ENTRY_TYPE.PLATFORM_COMMISSION,
            amountInr: -commissionAmount,
            currency: 'INR',
            description: `Platform commission — ${trip.bookingNumber}`,
            settledAt: null,
            createdAt: nowIso,
          }
        );
      }

      store.activeTrip = null;
      store.profile.availabilityStatus = DRIVER_AVAILABILITY.ONLINE;
      store.profile.completedTripsCount += 1;

      return completedTrip;
    },
  });
}

export async function verifyDeliveryOtp(tripId, otp, options = {}) {
  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.post(`/driver/trips/${tripId}/verify-delivery-otp`, { otp }),
    sampleResolver: () => ({ bookingId: tripId, verified: true, verifiedAt: new Date().toISOString() }),
  });
}

export async function getTripHistory(params = {}, options = {}) {
  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.get('/driver/trips/history', { params }),
    sampleResolver: (store) => {
      let items = [...store.tripHistory];
      if (params.status && params.status !== 'ALL') {
        items = items.filter((trip) => trip.status === params.status);
      }
      if (params.query) {
        const q = params.query.trim().toLowerCase();
        items = items.filter(
          (trip) =>
            trip.bookingNumber.toLowerCase().includes(q) ||
            trip.pickupArea.toLowerCase().includes(q) ||
            trip.dropArea.toLowerCase().includes(q)
        );
      }
      return items;
    },
  });
}
