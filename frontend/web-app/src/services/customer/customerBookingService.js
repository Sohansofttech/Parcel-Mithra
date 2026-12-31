import apiClient from '@/services/api/apiClient';
import { BOOKING_STATUS, LOCAL_CUSTOMER_DEMO_MODE } from '@/constants/appConstants';
import { isLocalCustomerPreviewSession } from '@/utils/customerPreview';

const STORAGE_BOOKINGS_KEY = 'pm_demo_customer_bookings_v1';

const DEMO_RATE_CARD = {
  MOTORCYCLE: { baseFare: 35, baseKm: 2, perKm: 10, minFare: 40, taxPct: 5 },
  SCOOTER: { baseFare: 40, baseKm: 2, perKm: 11, minFare: 45, taxPct: 5 },
  ELECTRIC_TWO_WHEELER: { baseFare: 38, baseKm: 2, perKm: 9, minFare: 40, taxPct: 5 },
};

const SEED_DEMO_BOOKINGS = [
  {
    bookingId: 'demo-bk-1001',
    bookingNumber: 'PM-2026-1001',
    status: BOOKING_STATUS.IN_TRANSIT,
    vehicleCategory: 'SCOOTER',
    goodsDescription: 'Electronics spare parts box',
    estimatedWeightKg: 4.5,
    estimatedDistanceKm: 7.4,
    estimatedDurationMin: 24,
    quotedAmountInr: 104.37,
    currency: 'INR',
    paymentStatus: 'PAID',
    createdAt: new Date(Date.now() - 45 * 60 * 1000).toISOString(),
    stops: [
      {
        stopId: 'stop-1',
        stopType: 'PICKUP',
        sequenceOrder: 1,
        addressLine: '42, 100 Feet Road, Indiranagar, Bengaluru',
        landmark: 'Near CMH Road Metro Station',
        contactName: 'Ananya Rao',
        contactPhone: '+919845012345',
        latitude: 12.978369,
        longitude: 77.640836,
      },
      {
        stopId: 'stop-2',
        stopType: 'DROP',
        sequenceOrder: 2,
        addressLine: '80 Feet Road, Koramangala 4th Block, Bengaluru',
        landmark: 'Opposite Sony World Signal',
        contactName: 'Vikram Nair',
        contactPhone: '+919880112233',
        latitude: 12.935192,
        longitude: 77.62448,
      },
    ],
    fareBreakdown: {
      baseFareInr: 40,
      distanceFareInr: 59.4,
      waitingChargeInr: 0,
      surgeChargeInr: 0,
      minimumFareAdjustmentInr: 0,
      discountInr: 0,
      taxInr: 4.97,
      totalInr: 104.37,
      currency: 'INR',
    },
  },
  {
    bookingId: 'demo-bk-1000',
    bookingNumber: 'PM-2026-1000',
    status: BOOKING_STATUS.COMPLETED,
    vehicleCategory: 'ELECTRIC_TWO_WHEELER',
    goodsDescription: 'Signed legal documents',
    estimatedWeightKg: 0.8,
    estimatedDistanceKm: 5.2,
    estimatedDurationMin: 18,
    quotedAmountInr: 70.14,
    currency: 'INR',
    paymentStatus: 'PAID',
    createdAt: new Date(Date.now() - 26 * 60 * 60 * 1000).toISOString(),
    stops: [
      {
        stopId: 'stop-3',
        stopType: 'PICKUP',
        sequenceOrder: 1,
        addressLine: 'MG Road Metro Station, Bengaluru',
        landmark: 'Gate 2',
        contactName: 'Ananya Rao',
        contactPhone: '+919845012345',
        latitude: 12.9756,
        longitude: 77.6066,
      },
      {
        stopId: 'stop-4',
        stopType: 'DROP',
        sequenceOrder: 2,
        addressLine: 'Jayanagar 4th Block Shopping Complex, Bengaluru',
        landmark: 'Main Entrance',
        contactName: 'Meera Iyer',
        contactPhone: '+919845099887',
        latitude: 12.9299,
        longitude: 77.5848,
      },
    ],
    fareBreakdown: {
      baseFareInr: 38,
      distanceFareInr: 28.8,
      waitingChargeInr: 0,
      surgeChargeInr: 0,
      minimumFareAdjustmentInr: 0,
      discountInr: 0,
      taxInr: 3.34,
      totalInr: 70.14,
      currency: 'INR',
    },
  },
];

function isEndpointUnavailable(error) {
  if (import.meta.env.PROD) {
    return false;
  }
  const status = error?.response?.status;
  if (LOCAL_CUSTOMER_DEMO_MODE && status === 401 && !error?.config?.headers?.Authorization) {
    return true;
  }
  return !error?.response || [404, 405, 501, 503].includes(status);
}

function readDemoBookings() {
  try {
    const raw = localStorage.getItem(STORAGE_BOOKINGS_KEY);
    if (!raw) {
      localStorage.setItem(STORAGE_BOOKINGS_KEY, JSON.stringify(SEED_DEMO_BOOKINGS));
      return SEED_DEMO_BOOKINGS;
    }
    return JSON.parse(raw);
  } catch {
    return SEED_DEMO_BOOKINGS;
  }
}

function writeDemoBookings(bookings) {
  try {
    localStorage.setItem(STORAGE_BOOKINGS_KEY, JSON.stringify(bookings));
  } catch {
    // Ignore storage quota errors
  }
}

export function haversineKm(lat1, lon1, lat2, lon2) {
  const toRad = (deg) => (deg * Math.PI) / 180;
  const R = 6371;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return Number((R * c * 1.25).toFixed(2));
}

function buildDemoQuote(payload) {
  const rate = DEMO_RATE_CARD[payload.vehicleCategory] || DEMO_RATE_CARD.SCOOTER;
  const distanceKm = Math.max(
    1,
    Number(payload.distanceKmOverride) ||
      haversineKm(
        Number(payload.pickupLatitude),
        Number(payload.pickupLongitude),
        Number(payload.dropLatitude),
        Number(payload.dropLongitude)
      )
  );
  const durationMin = Math.max(8, Math.round(distanceKm * 3.4));
  const extraKm = Math.max(0, distanceKm - rate.baseKm);
  const distanceFareInr = Number((extraKm * rate.perKm).toFixed(2));
  const subtotal = Math.max(rate.minFare, Number((rate.baseFare + distanceFareInr).toFixed(2)));
  const taxInr = Number(((subtotal * rate.taxPct) / 100).toFixed(2));
  const estimatedTotalInr = Number((subtotal + taxInr).toFixed(2));

  return {
    quoteId: `demo-quote-${Date.now()}`,
    vehicleCategory: payload.vehicleCategory,
    distanceKm,
    durationMin,
    baseFareInr: rate.baseFare,
    distanceFareInr,
    surgeMultiplier: 1,
    surgeChargeInr: 0,
    taxInr,
    estimatedTotalInr,
    currency: 'INR',
    expiresAt: new Date(Date.now() + 15 * 60 * 1000).toISOString(),
  };
}

export const customerBookingService = {
  async createQuote(payload) {
    if (await isLocalCustomerPreviewSession()) {
      return { data: buildDemoQuote(payload), isDemo: true };
    }
    try {
      const { data } = await apiClient.post('/customers/quotes', {
        pickupLatitude: Number(payload.pickupLatitude),
        pickupLongitude: Number(payload.pickupLongitude),
        dropLatitude: Number(payload.dropLatitude),
        dropLongitude: Number(payload.dropLongitude),
        vehicleCategory: payload.vehicleCategory,
      });
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        return { data: buildDemoQuote(payload), isDemo: true };
      }
      throw error;
    }
  },

  async createBooking(payload, quoteSummary = null) {
    const requestBody = {
      quoteId: payload.quoteId,
      pickup: payload.pickup,
      drop: payload.drop,
      goodsDescription: payload.goodsDescription || null,
      estimatedWeightKg: payload.estimatedWeightKg ? Number(payload.estimatedWeightKg) : null,
      scheduledAt: payload.scheduledAt || null,
      idempotencyKey: payload.idempotencyKey || `pm-${Date.now()}`,
    };

    if (await isLocalCustomerPreviewSession()) {
      const list = readDemoBookings();
      const seq = 1002 + list.length;
      const created = {
        bookingId: `demo-bk-${Date.now()}`,
        bookingNumber: `PM-2026-${seq}`,
        status: BOOKING_STATUS.REQUESTED,
        priceQuoteId: payload.quoteId,
        vehicleCategory: payload.vehicleCategory || quoteSummary?.vehicleCategory || 'SCOOTER',
        goodsDescription: payload.goodsDescription || 'Parcel',
        estimatedWeightKg: Number(payload.estimatedWeightKg) || 2,
        estimatedDistanceKm: quoteSummary?.distanceKm || 5.5,
        estimatedDurationMin: quoteSummary?.durationMin || 20,
        quotedAmountInr: quoteSummary?.estimatedTotalInr || 85,
        currency: 'INR',
        paymentStatus: 'PENDING',
        createdAt: new Date().toISOString(),
        stops: [
          { stopId: 'stop-1', stopType: 'PICKUP', sequenceOrder: 1, ...payload.pickup },
          { stopId: 'stop-2', stopType: 'DROP', sequenceOrder: 2, ...payload.drop },
        ],
        fareBreakdown: quoteSummary || null,
      };
      writeDemoBookings([created, ...list]);
      return { data: created, isDemo: true };
    }

    try {
      const { data } = await apiClient.post('/customers/bookings', requestBody);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const list = readDemoBookings();
        const seq = 1002 + list.length;
        const created = {
          bookingId: `demo-bk-${Date.now()}`,
          bookingNumber: `PM-2026-${seq}`,
          status: BOOKING_STATUS.REQUESTED,
          priceQuoteId: payload.quoteId,
          vehicleCategory: quoteSummary?.vehicleCategory || payload.vehicleCategory || 'SCOOTER',
          goodsDescription: payload.goodsDescription || 'Standard parcel delivery',
          estimatedWeightKg: Number(payload.estimatedWeightKg || 2),
          estimatedDistanceKm: quoteSummary?.distanceKm || 4.5,
          estimatedDurationMin: quoteSummary?.durationMin || 16,
          quotedAmountInr: quoteSummary?.estimatedTotalInr || 65,
          currency: 'INR',
          paymentStatus: payload.paymentStatus || 'PENDING',
          createdAt: new Date().toISOString(),
          stops: [
            { ...payload.pickup, stopId: `stop-p-${Date.now()}`, stopType: 'PICKUP', sequenceOrder: 1 },
            { ...payload.drop, stopId: `stop-d-${Date.now()}`, stopType: 'DROP', sequenceOrder: 2 },
          ],
          fareBreakdown: quoteSummary
            ? {
                baseFareInr: quoteSummary.baseFareInr,
                distanceFareInr: quoteSummary.distanceFareInr,
                waitingChargeInr: 0,
                surgeChargeInr: quoteSummary.surgeChargeInr || 0,
                minimumFareAdjustmentInr: 0,
                discountInr: 0,
                taxInr: quoteSummary.taxInr,
                totalInr: quoteSummary.estimatedTotalInr,
                currency: 'INR',
              }
            : null,
        };
        writeDemoBookings([created, ...list]);
        return { data: created, isDemo: true };
      }
      throw error;
    }
  },

  async listBookings(page = 0, size = 20) {
    if (await isLocalCustomerPreviewSession()) {
      return { data: readDemoBookings(), isDemo: true };
    }
    try {
      const { data } = await apiClient.get('/customers/bookings', { params: { page, size } });
      const payload = data?.data ?? data;
      const items = payload?.content ?? payload?.items ?? (Array.isArray(payload) ? payload : []);
      return { data: items, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        return { data: readDemoBookings(), isDemo: true };
      }
      throw error;
    }
  },

  async getBooking(id) {
    if (await isLocalCustomerPreviewSession()) {
      const found = readDemoBookings().find((b) => b.bookingId === id) || readDemoBookings()[0] || null;
      return { data: found, isDemo: true };
    }
    try {
      const { data } = await apiClient.get(`/customers/bookings/${id}`);
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const found = readDemoBookings().find((b) => b.bookingId === id);
        if (!found) throw new Error('Booking not found.');
        return { data: found, isDemo: true };
      }
      throw error;
    }
  },

  async cancelBooking(id, reason) {
    try {
      const { data } = await apiClient.post(`/customers/bookings/${id}/cancel`, { reason });
      return { data: data?.data ?? data, isDemo: false };
    } catch (error) {
      if (isEndpointUnavailable(error)) {
        const list = readDemoBookings();
        let updated = null;
        const next = list.map((b) => {
          if (b.bookingId !== id) return b;
          updated = { ...b, status: BOOKING_STATUS.CANCELLED_BY_CUSTOMER, cancelReason: reason };
          return updated;
        });
        writeDemoBookings(next);
        return { data: updated, isDemo: true };
      }
      throw error;
    }
  },

  updateDemoBookingPayment(bookingId, paymentStatus) {
    const list = readDemoBookings();
    const next = list.map((b) => (b.bookingId === bookingId ? { ...b, paymentStatus } : b));
    writeDemoBookings(next);
  },
};
