import apiClient from './apiClient';

/**
 * Super Admin REST API client.
 * All requests go strictly to the Java Spring Boot backend (/api/v1/admin/**).
 * Never queries privileged tables directly from the browser.
 */
function cleanParams(params = {}) {
  return Object.fromEntries(
    Object.entries(params).filter(([, value]) => value !== undefined && value !== null && value !== '')
  );
}

export const adminApi = {
  getDashboard: (signal) =>
    apiClient.get('/admin/dashboard', { signal }).then((res) => res.data),

  getCustomers: (params, signal) =>
    apiClient.get('/admin/customers', { params: cleanParams(params), signal }).then((res) => res.data),

  getCustomerById: (id, signal) =>
    apiClient.get(`/admin/customers/${id}`, { signal }).then((res) => res.data),

  updateCustomerStatus: (id, payload) =>
    apiClient.patch(`/admin/customers/${id}/status`, payload).then((res) => res.data),

  getDrivers: (params, signal) =>
    apiClient.get('/admin/drivers', { params: cleanParams(params), signal }).then((res) => res.data),

  getDriverById: (id, signal) =>
    apiClient.get(`/admin/drivers/${id}`, { signal }).then((res) => res.data),

  getVehicles: (params, signal) =>
    apiClient.get('/admin/vehicles', { params: cleanParams(params), signal }).then((res) => res.data),

  getBookings: (params, signal) =>
    apiClient.get('/admin/bookings', { params: cleanParams(params), signal }).then((res) => res.data),

  getBookingById: (id, signal) =>
    apiClient.get(`/admin/bookings/${id}`, { signal }).then((res) => res.data),

  getKycQueue: (params, signal) =>
    apiClient.get('/admin/kyc', { params: cleanParams(params), signal }).then((res) => res.data),

  approveKyc: (id, payload = {}) =>
    apiClient.post(`/admin/kyc/${id}/approve`, payload).then((res) => res.data),

  rejectKyc: (id, payload) =>
    apiClient.post(`/admin/kyc/${id}/reject`, payload).then((res) => res.data),

  getServiceZones: (params, signal) =>
    apiClient.get('/admin/service-zones', { params: cleanParams(params), signal }).then((res) => res.data),

  getVehicleCategories: (params, signal) =>
    apiClient.get('/admin/vehicle-categories', { params: cleanParams(params), signal }).then((res) => res.data),

  getSupportTickets: (params, signal) =>
    apiClient.get('/admin/support', { params: cleanParams(params), signal }).then((res) => res.data),

  getDisputes: (params, signal) =>
    apiClient.get('/admin/disputes', { params: cleanParams(params), signal }).then((res) => res.data),

  getNotifications: (params, signal) =>
    apiClient.get('/admin/notifications', { params: cleanParams(params), signal }).then((res) => res.data),

  markNotificationRead: (id) =>
    apiClient.patch(`/admin/notifications/${id}/read`).then((res) => res.data),

  getAuditLogs: (params, signal) =>
    apiClient.get('/admin/audit-logs', { params: cleanParams(params), signal }).then((res) => res.data),

  getSettings: (signal) =>
    apiClient.get('/admin/settings', { signal }).then((res) => res.data),
};
