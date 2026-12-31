import apiClient from '@/services/api/apiClient';

export const customerNotificationService = {
  async list({ unreadOnly = false, page = 0, size = 20 } = {}, signal) {
    const { data } = await apiClient.get('/customers/notifications', {
      params: { unreadOnly, page, size },
      signal,
    });
    return data?.data ?? data;
  },

  async getUnreadCount(signal) {
    const { data } = await apiClient.get('/customers/notifications/unread-count', { signal });
    const payload = data?.data ?? data;
    return Number(payload?.unreadCount ?? 0);
  },

  async markAsRead(notificationId) {
    const { data } = await apiClient.patch(`/customers/notifications/${notificationId}/read`);
    return data?.data ?? data;
  },

  async markAllAsRead() {
    const { data } = await apiClient.patch('/customers/notifications/read-all');
    return data?.data ?? data;
  },
};
