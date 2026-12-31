import apiClient from './apiClient';
import { IS_DEV_DIRECT_PORTAL_MODE, LOCAL_ADMIN_DASHBOARD_PREVIEW } from '@/constants/appConstants';

/**
 * Super Admin REST API client.
 * Requests go to the Java Spring Boot API; local preview requests use dedicated
 * read-only /api/v1/dev/** endpoints and never query database tables in the browser.
 */
function cleanParams(params = {}) {
  return Object.fromEntries(
    Object.entries(params).filter(([, value]) => value !== undefined && value !== null && value !== '')
  );
}

export const adminApi = {
  getDashboard: (signal) =>
    apiClient.get('/admin/dashboard', { signal }).then((res) => res.data),

  /**
   * Local development-only read-only preview endpoints. Backend requires the dev-db profile,
   * an explicit local preview flag, and a loopback request; production admin routes stay protected.
   */
  ...(IS_DEV_DIRECT_PORTAL_MODE || LOCAL_ADMIN_DASHBOARD_PREVIEW
    ? {
        getDevDashboard: (signal) =>
          apiClient.get('/dev/dashboard', { signal, skipAuth: true }).then((res) => res.data),
        getDevCustomers: (signal) =>
          apiClient.get('/dev/customers', { signal, skipAuth: true }).then((res) => res.data),
      }
    : {}),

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

  getPendingDriverProfiles: (signal) =>
    apiClient.get('/admin/drivers/pending', { signal }).then((res) => res.data),

  getDriverKycDocuments: (driverId, signal) =>
    apiClient.get(`/admin/drivers/${driverId}/documents`, { signal }).then((res) => res.data),

  getDriverDocumentPreview: (driverId, documentId) =>
    apiClient.get(`/admin/drivers/${driverId}/documents/${documentId}/download`).then((res) => res.data),

  getDriverDocumentFile: (driverId, documentId, download = false, signal) =>
    apiClient
      .get(`/admin/drivers/${driverId}/documents/${documentId}/file`, {
        params: download ? { download: true } : undefined,
        responseType: 'blob',
        signal,
      })
      .then((res) => res),

  finalizeDriverKyc: (driverId, payload) =>
    apiClient.put(`/admin/drivers/${driverId}/kyc`, payload).then((res) => res.data),

  getVehicleDocuments: (vehicleId, signal) =>
    apiClient.get(`/admin/vehicles/${vehicleId}/documents`, { signal }).then((res) => res.data),

  getVehicleDocumentPreview: (vehicleId, documentId) =>
    apiClient.get(`/admin/vehicles/${vehicleId}/documents/${documentId}/download`).then((res) => res.data),

  getVehicleDocumentFile: (vehicleId, documentId, download = false, signal) =>
    apiClient
      .get(`/admin/vehicles/${vehicleId}/documents/${documentId}/file`, {
        params: download ? { download: true } : undefined,
        responseType: 'blob',
        signal,
      })
      .then((res) => res),

  reviewVehicle: (vehicleId, payload) =>
    apiClient.put(`/admin/vehicles/${vehicleId}/compliance`, payload).then((res) => res.data),

  reviewVehicleDocument: (vehicleId, documentId, payload) =>
    apiClient.put(`/admin/vehicles/${vehicleId}/documents/${documentId}/review`, payload).then((res) => res.data),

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

  getUnreadNotificationCount: (signal) =>
    apiClient.get('/admin/notifications/unread-count', { signal }).then((res) => res.data),

  markNotificationRead: (id) =>
    apiClient.patch(`/admin/notifications/${id}/read`).then((res) => res.data),

  markAllNotificationsRead: () =>
    apiClient.patch('/admin/notifications/read-all').then((res) => res.data),

  getNotificationsStreamUrl: () => {
    const base = apiClient.defaults.baseURL || '';
    return base ? `${base.replace(/\/+$/, '')}/admin/notifications/stream` : '';
  },

  getAuditLogs: (params, signal) =>
    apiClient.get('/admin/audit-logs', { params: cleanParams(params), signal }).then((res) => res.data),

  getSettings: (signal) =>
    apiClient.get('/admin/settings', { signal }).then((res) => res.data),

  updateSetting: (key, payload) =>
    apiClient.put(`/admin/settings/${encodeURIComponent(key)}`, payload).then((res) => res.data),

  getSystemHealth: (signal) =>
    apiClient.get('/admin/system/health', { signal }).then((res) => res.data),

  // A. Extended Dashboard Overview
  getDashboardOverview: (params = {}, signal) =>
    apiClient.get('/admin/dashboard/overview', { params: cleanParams(params), signal }).then((res) => res.data),

  // B. User Management
  getUsers: (params, signal) =>
    apiClient.get('/admin/users', { params: cleanParams(params), signal }).then((res) => res.data),

  getUserById: (userId, signal) =>
    apiClient.get(`/admin/users/${userId}`, { signal }).then((res) => res.data),

  updateUserStatus: (userId, payload) =>
    apiClient.patch(`/admin/users/${userId}/status`, payload).then((res) => res.data),

  updateUserRole: (userId, payload) =>
    apiClient.put(`/admin/users/${userId}/role`, payload).then((res) => res.data),

  // C. Agent Management
  getAgents: (params, signal) =>
    apiClient.get('/admin/agents', { params: cleanParams(params), signal }).then((res) => res.data),

  getAgentById: (driverId, signal) =>
    apiClient.get(`/admin/agents/${driverId}`, { signal }).then((res) => res.data),

  updateAgentAvailability: (driverId, payload) =>
    apiClient.patch(`/admin/agents/${driverId}/availability`, payload).then((res) => res.data),

  // D. Live Tracking
  getLiveTracking: (params, signal) =>
    apiClient.get('/admin/live-tracking', { params: cleanParams(params), signal }).then((res) => res.data),

  // E. Booking Operations
  assignAgentToBooking: (bookingId, payload) =>
    apiClient.post(`/admin/bookings/${bookingId}/assign-agent`, payload).then((res) => res.data),

  cancelBooking: (bookingId, payload) =>
    apiClient.post(`/admin/bookings/${bookingId}/cancel`, payload).then((res) => res.data),

  getDeliveryVerification: (bookingId, signal) =>
    apiClient.get(`/admin/bookings/${bookingId}/verification`, { signal }).then((res) => res.data),

  // F. Payments & Refunds
  getPayments: (params, signal) =>
    apiClient.get('/admin/payments', { params: cleanParams(params), signal }).then((res) => res.data),

  getPaymentById: (paymentId, signal) =>
    apiClient.get(`/admin/payments/${paymentId}`, { signal }).then((res) => res.data),

  initiateRefund: (paymentId, payload) =>
    apiClient.post(`/admin/payments/${paymentId}/refund`, payload).then((res) => res.data),

  getRefunds: (params, signal) =>
    apiClient.get('/admin/refunds', { params: cleanParams(params), signal }).then((res) => res.data),

  exportPaymentsCsv: (params) =>
    apiClient.get('/admin/payments/export', { params: cleanParams(params), responseType: 'blob' }).then((res) => res.data),

  // G. Pricing & Fare Management
  getPricingRules: (params, signal) =>
    apiClient.get('/admin/pricing-rules', { params: cleanParams(params), signal }).then((res) => res.data),

  createPricingRule: (payload) =>
    apiClient.post('/admin/pricing-rules', payload).then((res) => res.data),

  updatePricingRule: (id, payload) =>
    apiClient.put(`/admin/pricing-rules/${id}`, payload).then((res) => res.data),

  togglePricingRuleStatus: (id, payload) =>
    apiClient.patch(`/admin/pricing-rules/${id}/status`, payload).then((res) => res.data),

  // H. Agent Earnings & Payouts
  getPayoutSummary: (signal) =>
    apiClient.get('/admin/payouts/summary', { signal }).then((res) => res.data),

  getAgentEarnings: (params, signal) =>
    apiClient.get('/admin/payouts/agents', { params: cleanParams(params), signal }).then((res) => res.data),

  getPayouts: (params, signal) =>
    apiClient.get('/admin/payouts', { params: cleanParams(params), signal }).then((res) => res.data),

  getCodDues: (params, signal) =>
    apiClient.get('/admin/finance/cod', { params: cleanParams(params), signal }).then((res) => res.data),
  getCodSettlements: (driverId, signal) =>
    apiClient.get(`/admin/finance/cod/${driverId}/settlements`, { signal }).then((res) => res.data),
  recordCodSettlement: (driverId, payload) =>
    apiClient.post(`/admin/finance/cod/${driverId}/settlements`, payload).then((res) => res.data),
  setCodAccess: (driverId, payload) =>
    apiClient.patch(`/admin/finance/cod/${driverId}/access`, payload).then((res) => res.data),
  getBankAccounts: (params, signal) =>
    apiClient.get('/admin/finance/bank-accounts', { params: cleanParams(params), signal }).then((res) => res.data),
  reviewBankAccount: (driverId, payload) =>
    apiClient.patch(`/admin/finance/bank-accounts/${driverId}`, payload).then((res) => res.data),
  createPayout: (payload) =>
    apiClient.post('/admin/finance/payouts', payload).then((res) => res.data),
  getManagedPayouts: (params, signal) =>
    apiClient.get('/admin/finance/payouts', { params: cleanParams(params), signal }).then((res) => res.data),
  updateManagedPayout: (id, payload) =>
    apiClient.patch(`/admin/finance/payouts/${id}`, payload).then((res) => res.data),

  // I. Support & Disputes
  getSupportTicketById: (ticketId, signal) =>
    apiClient.get(`/admin/support/${ticketId}`, { signal }).then((res) => res.data),

  updateSupportTicket: (ticketId, payload) =>
    apiClient.patch(`/admin/support/${ticketId}`, payload).then((res) => res.data),

  addSupportMessage: (ticketId, payload) =>
    apiClient.post(`/admin/support/${ticketId}/messages`, payload).then((res) => res.data),

  getDisputeById: (disputeId, signal) =>
    apiClient.get(`/admin/disputes/${disputeId}`, { signal }).then((res) => res.data),

  updateDispute: (disputeId, payload) =>
    apiClient.patch(`/admin/disputes/${disputeId}`, payload).then((res) => res.data),

  // J. Notifications & Announcements
  getAnnouncements: (params, signal) =>
    apiClient.get('/admin/announcements', { params: cleanParams(params), signal }).then((res) => res.data),

  createAnnouncement: (payload) =>
    apiClient.post('/admin/announcements', payload).then((res) => res.data),

  toggleAnnouncement: (id, active) =>
    apiClient.patch(`/admin/announcements/${id}/toggle`, null, { params: { active } }).then((res) => res.data),

  broadcastNotification: (payload) =>
    apiClient.post('/admin/notifications/broadcast', payload).then((res) => res.data),

  // K. Reports & Analytics
  getReports: (params, signal) =>
    apiClient.get('/admin/reports', { params: cleanParams(params), signal }).then((res) => res.data),

  exportReportCsv: (params) =>
    apiClient.get('/admin/reports/export', { params: cleanParams(params), responseType: 'blob' }).then((res) => res.data),

  // L. Enhanced Immutable Audit Logs
  searchAuditLogs: (params, signal) =>
    apiClient.get('/admin/audit-logs/search', { params: cleanParams(params), signal }).then((res) => res.data),
};
