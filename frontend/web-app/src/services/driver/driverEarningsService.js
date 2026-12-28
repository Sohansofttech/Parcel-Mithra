import apiClient from '@/services/api/apiClient';
import { EARNING_ENTRY_TYPE } from '@/constants/appConstants';
import { runDriverService } from './driverServiceHelper';

function filterLedgerEntries(entries, params = {}) {
  const { period = 'all', entryType = 'ALL' } = params;
  const now = Date.now();

  return entries.filter((entry) => {
    if (entryType && entryType !== 'ALL' && entry.entryType !== entryType) {
      return false;
    }

    if (!period || period === 'all') {
      return true;
    }

    const createdMs = new Date(entry.createdAt).getTime();
    if (Number.isNaN(createdMs)) {
      return true;
    }

    const diffMs = now - createdMs;
    if (period === 'today') {
      return diffMs <= 24 * 60 * 60 * 1000;
    }
    if (period === 'week') {
      return diffMs <= 7 * 24 * 60 * 60 * 1000;
    }
    if (period === 'month') {
      return diffMs <= 30 * 24 * 60 * 60 * 1000;
    }
    return true;
  });
}

function summarizeLedger(entries) {
  let grossTripPayoutsInr = 0;
  let platformCommissionInr = 0;
  let bonusesAndAdjustmentsInr = 0;
  let penaltiesInr = 0;
  let withdrawalsInr = 0;
  let settledInr = 0;
  let pendingSettlementInr = 0;

  for (const entry of entries) {
    const amount = Number(entry.amountInr) || 0;
    if (entry.entryType === EARNING_ENTRY_TYPE.TRIP_PAYOUT) {
      grossTripPayoutsInr += amount;
    } else if (entry.entryType === EARNING_ENTRY_TYPE.PLATFORM_COMMISSION) {
      platformCommissionInr += amount;
    } else if (
      entry.entryType === EARNING_ENTRY_TYPE.BONUS ||
      entry.entryType === EARNING_ENTRY_TYPE.ADJUSTMENT
    ) {
      bonusesAndAdjustmentsInr += amount;
    } else if (entry.entryType === EARNING_ENTRY_TYPE.PENALTY) {
      penaltiesInr += amount;
    } else if (entry.entryType === EARNING_ENTRY_TYPE.WITHDRAWAL) {
      withdrawalsInr += amount;
    }

    if (entry.entryType !== EARNING_ENTRY_TYPE.WITHDRAWAL) {
      if (entry.settledAt) {
        settledInr += amount;
      } else {
        pendingSettlementInr += amount;
      }
    }
  }

  const netEarningsInr =
    grossTripPayoutsInr +
    platformCommissionInr +
    bonusesAndAdjustmentsInr +
    penaltiesInr;

  return {
    currency: 'INR',
    grossTripPayoutsInr: Number(grossTripPayoutsInr.toFixed(2)),
    platformCommissionInr: Number(platformCommissionInr.toFixed(2)),
    bonusesAndAdjustmentsInr: Number(bonusesAndAdjustmentsInr.toFixed(2)),
    penaltiesInr: Number(penaltiesInr.toFixed(2)),
    withdrawalsInr: Number(withdrawalsInr.toFixed(2)),
    netEarningsInr: Number(netEarningsInr.toFixed(2)),
    settledInr: Number(settledInr.toFixed(2)),
    pendingSettlementInr: Number(pendingSettlementInr.toFixed(2)),
    entryCount: entries.length,
  };
}

export async function getEarningsSummary(params = {}, options = {}) {
  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.get('/driver/earnings/summary', { params }),
    sampleResolver: (store) => {
      const filtered = filterLedgerEntries(store.earningsLedger, params);
      return {
        ...summarizeLedger(filtered),
        cashDueInr: Number(store.profile?.cashDueInr || 0),
        cashDueLimitInr: Number(store.profile?.cashDueLimitInr || 1500),
        cashJobsBlocked: Boolean(store.profile?.cashJobsBlocked),
      };
    },
  });
}

export async function listEarningsLedger(params = {}, options = {}) {
  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.get('/driver/earnings', { params }),
    sampleResolver: (store) => filterLedgerEntries(store.earningsLedger, params),
  });
}

export async function listPayouts(params = {}, options = {}) {
  return runDriverService({
    env: options.env,
    liveRequest: () => apiClient.get('/driver/payouts', { params }),
    sampleResolver: (store) => store.payouts || [],
  });
}
