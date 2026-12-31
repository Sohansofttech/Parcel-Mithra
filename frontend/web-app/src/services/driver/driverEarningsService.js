import apiClient from '@/services/api/apiClient';
import { runDriverService } from './driverServiceHelper';

export async function getEarningsSummary(params = {}) {
  return runDriverService({
    liveRequest: () => apiClient.get('/driver/earnings/summary', { params }),
  });
}

export async function listEarningsLedger(params = {}) {
  return runDriverService({
    liveRequest: () => apiClient.get('/driver/earnings', { params }),
  });
}

export async function listPayouts(params = {}) {
  return runDriverService({
    liveRequest: () => apiClient.get('/driver/payouts', { params }),
  });
}

export async function getCodOverview() {
  return runDriverService({
    liveRequest: () => apiClient.get('/driver/cod'),
  });
}
