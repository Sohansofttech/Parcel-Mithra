import apiClient from '@/services/api/apiClient';
import { runDriverService } from './driverServiceHelper';

export const SUPPORT_TICKET_CATEGORIES = Object.freeze([
  { code: 'CUSTOMER_UNREACHABLE', label: 'Customer Unreachable / Return Parcel' },
  { code: 'DAMAGED_OR_LOST_PARCEL', label: 'Damaged or Lost Parcel' },
  { code: 'PAYOUT_OR_CASH', label: 'Bank Payout or Cash Ledger Dispute' },
  { code: 'KYC_OR_DOCUMENT', label: 'KYC / Vehicle Document Review' },
  { code: 'APP_OR_GPS', label: 'App or GPS Tracking Issue' },
]);

export async function listSupportTickets() {
  return runDriverService({
    liveRequest: () => apiClient.get('/driver/support/tickets'),
  });
}

export async function createSupportTicket(payload) {
  const category = payload?.category?.trim();
  const subject = payload?.subject?.trim();
  const description = payload?.description?.trim();
  const bookingNumber = payload?.bookingNumber?.trim() || null;

  if (!category) {
    throw new Error('Select a support issue category.');
  }
  if (!subject || subject.length < 4) {
    throw new Error('Enter a concise issue subject (at least 4 characters).');
  }
  if (!description || description.length < 10) {
    throw new Error('Describe the issue in at least 10 characters.');
  }

  return runDriverService({
    liveRequest: () =>
      apiClient.post('/driver/support/tickets', {
        category,
        bookingNumber,
        subject,
        description,
      }),
  });
}

export async function getSupportConversation(ticketId) {
  return runDriverService({ liveRequest: () => apiClient.get(`/driver/support/tickets/${ticketId}`) });
}

export async function replyToSupportTicket(ticketId, messageBody) {
  return runDriverService({
    liveRequest: () => apiClient.post(`/driver/support/tickets/${ticketId}/messages`, { messageBody }),
  });
}
