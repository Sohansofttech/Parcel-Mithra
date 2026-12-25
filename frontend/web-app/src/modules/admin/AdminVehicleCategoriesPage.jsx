import { useCallback, useEffect, useState } from 'react';
import { Bike, RefreshCw, Zap } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { MAX_TWO_WHEELER_PAYLOAD_KG } from '@/constants/appConstants';
import { formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, PageHeader } from './components/AdminUi';

export function AdminVehicleCategoriesPage() {
  const [categories, setCategories] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getVehicleCategories(undefined, signal);
      setCategories(res.data || []);
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  return (
    <div className="space-y-6">
      <PageHeader
        title="Two-Wheeler Categories"
        description={`Approved Parcel Mithra delivery classes only — motorcycles, scooters, and electric two-wheelers (up to ${MAX_TWO_WHEELER_PAYLOAD_KG} kg payload).`}
        actions={<Button variant="outline" size="sm" onClick={() => load()} disabled={loading}><RefreshCw className="h-3.5 w-3.5" />Refresh</Button>}
      />
      <div className="flex items-center gap-2 rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-xs font-medium text-[#0B1F4B]">
        <Bike className="h-4 w-4 shrink-0 text-[#1E6BFF]" />
        <span>
          Two-wheeler-only platform: non-two-wheeler categories (three-wheelers, tempos, mini-trucks, pickups, and trucks) are blocked at both database and API levels.
        </span>
      </div>
      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading two-wheeler categories…" />}
      {!loading && !error && categories.length === 0 && (
        <EmptyState
          icon={Bike}
          title="No two-wheeler categories configured"
          description="Seed approved MOTORCYCLE, SCOOTER, and ELECTRIC_TWO_WHEELER categories after database migration."
        />
      )}
      {!loading && categories.length > 0 && (
        <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
          {categories.map((cat) => {
            const Icon = cat.code === 'ELECTRIC_TWO_WHEELER' ? Zap : Bike;
            return (
              <div key={cat.id} className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
                <div className="flex items-start justify-between gap-3">
                  <div className="flex items-start gap-3">
                    <span className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-[#EFF5FF] text-[#1E6BFF]">
                      <Icon className="h-4 w-4" />
                    </span>
                    <div>
                      <h3 className="font-display text-base font-bold text-[#0B1F4B]">{cat.displayName}</h3>
                      <p className="font-mono text-xs text-slate-500">{cat.code}</p>
                    </div>
                  </div>
                  <StatusBadge tone={cat.active ? 'success' : 'neutral'}>{cat.active ? 'ACTIVE' : 'INACTIVE'}</StatusBadge>
                </div>
                {cat.description && <p className="mt-3 text-xs text-slate-600">{cat.description}</p>}
                <p className="mt-3 text-xs font-semibold text-slate-800">
                  Max payload: {cat.maxPayloadKg} kg (limit {MAX_TWO_WHEELER_PAYLOAD_KG} kg)
                </p>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
