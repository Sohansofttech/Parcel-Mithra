import apiClient from '@/services/api/apiClient';

export const customerTrackingService = {
  async getTrackingState(bookingId) {
    const { data } = await apiClient.get(`/tracking/bookings/${bookingId}`);
    return data?.data ?? data;
  },

  async assignDriver(bookingId) {
    const { data } = await apiClient.post(`/tracking/bookings/${bookingId}/assign-driver`);
    return data?.data ?? data;
  },

  async generatePickupOtp(bookingId) {
    const { data } = await apiClient.post(`/tracking/bookings/${bookingId}/pickup-otp/generate`);
    return data?.data ?? data;
  },

  async generateDeliveryOtp(bookingId) {
    const { data } = await apiClient.post(`/tracking/bookings/${bookingId}/delivery-otp/generate`);
    return data?.data ?? data;
  },
};
