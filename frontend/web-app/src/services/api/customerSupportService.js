import apiClient from '@/services/api/apiClient';

export const customerSupportService = {
  list: () => apiClient.get('/customers/support/tickets').then((response) => response.data?.data ?? []),
  create: (payload) => apiClient.post('/customers/support/tickets', payload).then((response) => response.data?.data),
  detail: (id) => apiClient.get(`/customers/support/tickets/${id}`).then((response) => response.data?.data),
  reply: (id, messageBody) => apiClient.post(`/customers/support/tickets/${id}/messages`, { messageBody }).then((response) => response.data?.data),
};
