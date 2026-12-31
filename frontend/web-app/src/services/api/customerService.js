import apiClient from '@/services/api/apiClient';
import { BOOKING_STATUS, TWO_WHEELER_CATEGORIES } from '@/constants/appConstants';
import {
  assertWritableInPreview,
  buildPreviewTracking,
  DEMO_CUSTOMER_ADDRESSES,
  DEMO_CUSTOMER_PROFILE,
  isCustomerPreviewEnabled,
  isLocalCustomerPreviewSession,
  readPreviewAddresses,
  readPreviewBookings,
  readPreviewProfile,
  writePreviewAddresses,
  writePreviewBookings,
  writePreviewProfile,
} from '@/utils/customerPreview';

function toUpdateProfilePayload(payload) {
  return {
    customerType: payload.customerType || undefined,
    companyName: payload.companyName ?? '',
    gstNumber: payload.gstNumber ?? '',
    billingAddress: payload.billingAddress ?? '',
    defaultCity: payload.defaultCity,
  };
}

function toAddressPayload(payload) {
  return {
    label: payload.label,
    addressLine: payload.addressLine,
    landmark: payload.landmark || null,
    city: payload.city,
    state: payload.state || 'Karnataka',
    postalCode: payload.postalCode || null,
    contactName: payload.contactName || null,
    contactPhone: payload.contactPhone || null,
    latitude: Number(payload.latitude),
    longitude: Number(payload.longitude),
    googlePlaceId: payload.googlePlaceId || null,
    isDefault: Boolean(payload.isDefault),
  };
}

const EMPTY_BOOKINGS_PAGE = {
  items: [],
  page: 0,
  size: 20,
  totalElements: 0,
  totalPages: 0,
  hasNext: false,
  hasPrevious: false,
};

export const customerService = {
  async getProfile() {
    if (isCustomerPreviewEnabled()) {
      return { data: DEMO_CUSTOMER_PROFILE, isDemo: true, isPreview: true };
    }
    if (await isLocalCustomerPreviewSession()) {
      return { data: readPreviewProfile(), isDemo: true, isPreview: true };
    }
    const { data } = await apiClient.get('/customers/me');
    return { data: data?.data ?? data, isDemo: false };
  },

  async updateProfile(payload) {
    assertWritableInPreview();
    const requestBody = toUpdateProfilePayload(payload);
    if (await isLocalCustomerPreviewSession()) {
      const updated = { ...readPreviewProfile(), ...requestBody };
      writePreviewProfile(updated);
      return { data: updated, isDemo: true, isPreview: true };
    }
    const { data } = await apiClient.put('/customers/me', requestBody);
    return { data: data?.data ?? data, isDemo: false };
  },

  async getSavedAddresses() {
    if (isCustomerPreviewEnabled()) {
      return { data: DEMO_CUSTOMER_ADDRESSES, isDemo: true, isPreview: true };
    }
    if (await isLocalCustomerPreviewSession()) {
      return { data: readPreviewAddresses(), isDemo: true, isPreview: true };
    }
    const { data } = await apiClient.get('/customers/me/addresses');
    return { data: data?.data ?? data, isDemo: false };
  },

  async createAddress(payload) {
    assertWritableInPreview();
    const requestBody = toAddressPayload(payload);
    if (await isLocalCustomerPreviewSession()) {
      const existing = readPreviewAddresses();
      const newItem = { ...requestBody, id: `demo-addr-${Date.now()}` };
      const next = requestBody.isDefault
        ? [...existing.map((a) => ({ ...a, isDefault: false })), newItem]
        : [...existing, newItem];
      writePreviewAddresses(next);
      return { data: newItem, isDemo: true, isPreview: true };
    }
    const { data } = await apiClient.post('/customers/me/addresses', requestBody);
    return { data: data?.data ?? data, isDemo: false };
  },

  async updateAddress(id, payload) {
    assertWritableInPreview();
    const requestBody = toAddressPayload(payload);
    if (await isLocalCustomerPreviewSession()) {
      const existing = readPreviewAddresses();
      const next = existing.map((addr) => {
        if (addr.id === id) return { ...addr, ...requestBody };
        return requestBody.isDefault ? { ...addr, isDefault: false } : addr;
      });
      writePreviewAddresses(next);
      return { data: next.find((a) => a.id === id), isDemo: true, isPreview: true };
    }
    const { data } = await apiClient.put(`/customers/me/addresses/${id}`, requestBody);
    return { data: data?.data ?? data, isDemo: false };
  },

  async getVehicleCategories() {
    if (isCustomerPreviewEnabled() || (await isLocalCustomerPreviewSession())) {
      return { data: TWO_WHEELER_CATEGORIES, isDemo: true, isPreview: true };
    }
    const { data } = await apiClient.get('/vehicles/categories');
    return { data: data?.data ?? data ?? TWO_WHEELER_CATEGORIES, isDemo: false };
  },

  async createQuote(payload) {
    assertWritableInPreview();
    const { data } = await apiClient.post('/customers/quotes', {
      pickupLatitude: Number(payload.pickupLatitude),
      pickupLongitude: Number(payload.pickupLongitude),
      dropLatitude: Number(payload.dropLatitude),
      dropLongitude: Number(payload.dropLongitude),
      vehicleCategory: payload.vehicleCategory,
    });
    return { data: data?.data ?? data, isDemo: false };
  },

  async createBooking(payload) {
    assertWritableInPreview();
    const { data } = await apiClient.post('/customers/bookings', payload);
    return { data: data?.data ?? data, isDemo: false };
  },

  async getBookings({ page = 0, size = 20 } = {}) {
    if (isCustomerPreviewEnabled()) {
      return { data: { ...EMPTY_BOOKINGS_PAGE, page, size }, isDemo: true, isPreview: true };
    }
    if (await isLocalCustomerPreviewSession()) {
      const all = readPreviewBookings();
      const start = page * size;
      const items = all.slice(start, start + size);
      const totalElements = all.length;
      const totalPages = Math.max(1, Math.ceil(totalElements / size));
      return {
        data: {
          items,
          page,
          size,
          totalElements,
          totalPages,
          hasNext: start + size < totalElements,
          hasPrevious: page > 0,
        },
        isDemo: true,
        isPreview: true,
      };
    }
    const { data } = await apiClient.get('/customers/bookings', { params: { page, size } });
    return { data: data?.data ?? data ?? { ...EMPTY_BOOKINGS_PAGE, page, size }, isDemo: false };
  },

  async getBookingById(id) {
    if (isCustomerPreviewEnabled()) {
      throw new Error('Booking details lookup is unavailable in Development Preview Mode.');
    }
    if (await isLocalCustomerPreviewSession()) {
      const found = readPreviewBookings().find((b) => b.bookingId === id) || null;
      return { data: found, isDemo: true, isPreview: true };
    }
    const { data } = await apiClient.get(`/customers/bookings/${id}`);
    return { data: data?.data ?? data, isDemo: false };
  },

  async getBookingTracking(bookingId) {
    if (!bookingId) {
      throw new Error('Booking ID is required.');
    }
    if (isCustomerPreviewEnabled()) {
      return { data: null, isDemo: true, isPreview: true };
    }
    if (await isLocalCustomerPreviewSession()) {
      const found = readPreviewBookings().find((b) => b.bookingId === bookingId) || readPreviewBookings()[0];
      return { data: buildPreviewTracking(found), isDemo: true, isPreview: true };
    }
    const { data } = await apiClient.get(`/customers/bookings/${bookingId}/tracking`);
    return { data: data?.data ?? data, isDemo: false };
  },

  async requestDeliveryOtp(bookingId) {
    assertWritableInPreview();
    if (!bookingId) {
      throw new Error('Booking ID is required to request a delivery OTP.');
    }
    const { data } = await apiClient.post(`/customers/bookings/${bookingId}/delivery-otp`);
    return { data: data?.data ?? data, isDemo: false };
  },

  async cancelBooking(id, reason) {
    assertWritableInPreview();
    if (await isLocalCustomerPreviewSession()) {
      const next = readPreviewBookings().map((b) =>
        b.bookingId === id
          ? { ...b, status: BOOKING_STATUS.CANCELLED_BY_CUSTOMER, cancellationReason: reason?.trim() || null }
          : b
      );
      writePreviewBookings(next);
      return { data: next.find((b) => b.bookingId === id) || null, isDemo: true, isPreview: true };
    }
    const { data } = await apiClient.post(`/customers/bookings/${id}/cancel`, {
      reason: reason?.trim() || null,
    });
    return { data: data?.data ?? data, isDemo: false };
  },

  async generatePickupOtp(bookingId) {
    if (!bookingId) {
      throw new Error('Booking ID is required.');
    }
    if (isCustomerPreviewEnabled()) {
      throw new Error('Pickup OTP generation is unavailable in Development Preview Mode.');
    }
    if (await isLocalCustomerPreviewSession()) {
      return {
        data: {
          bookingId,
          otpType: 'PICKUP',
          otp: '4829',
          expiresAt: new Date(Date.now() + 10 * 60 * 1000).toISOString(),
        },
        isDemo: true,
        isPreview: true,
      };
    }
    const { data } = await apiClient.post(`/customers/bookings/${bookingId}/pickup-otp`);
    return { data: data?.data ?? data, isDemo: false };
  },

  async listSupportTickets(signal) {
    if (shouldUseLocalCustomerDemo()) {
      return { data: [], isDemo: true };
    }
    const { data } = await apiClient.get('/customers/support/tickets', { signal });
    const list = data?.data ?? data;
    return { data: Array.isArray(list) ? list : [], isDemo: false };
  },

  async createSupportTicket({ category, bookingNumber, subject, description }) {
    assertWritableInPreview();
    if (shouldUseLocalCustomerDemo()) {
      const err = new Error('Support tickets require live backend');
      err.code = 'DEMO_UNSUPPORTED';
      throw err;
    }
    const { data } = await apiClient.post('/customers/support/tickets', {
      category: category || 'BOOKING',
      bookingNumber: bookingNumber?.trim() || null,
      subject: subject?.trim() || null,
      description: description?.trim(),
    });
    return { data: data?.data ?? data, isDemo: false };
  },

  async submitReview({ bookingId, rating, comment }) {
    assertWritableInPreview();
    if (!bookingId) {
      throw new Error('Booking ID is required.');
    }
    if (await isLocalCustomerPreviewSession()) {
      return {
        data: {
          id: `demo-rev-${Date.now()}`,
          bookingId,
          rating: Number(rating),
          comment: comment?.trim() || '',
          createdAt: new Date().toISOString(),
        },
        isDemo: true,
        isPreview: true,
      };
    }
    const { data } = await apiClient.post('/reviews', {
      bookingId,
      rating: Number(rating),
      comment: comment?.trim() || null,
    });
    return { data: data?.data ?? data, isDemo: false };
  },

  async deleteAddress(id) {
    assertWritableInPreview();
    if (await isLocalCustomerPreviewSession()) {
      const existing = readPreviewAddresses();
      writePreviewAddresses(existing.filter((addr) => addr.id !== id));
      return { isDemo: true, isPreview: true };
    }
    await apiClient.delete(`/customers/me/addresses/${id}`);
    return { isDemo: false };
  },
};
