import { useCallback, useEffect, useState } from 'react';
import { Layers, RefreshCw } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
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
        title="Vehicle Categories"
        description="Standardized payload classes and cargo dimensions used across booking quotes."
        actions={<Button variant="outline" size="sm" onClick={() => load()} disabled={loading}><RefreshCw className="h-3.5 w-3.5" />Refresh</Button>}
      />
      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading vehicle categories…" />}
      {!loading && !error && categories.length === 0 && (
        <EmptyState icon={Layers} title="No vehicle categories configured" description="Seed approved Bengaluru vehicle classes after database migration." />
      )}
      {!loading && categories.length > 0 && (
        <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
          {categories.map((cat) => (
            <div key={cat.id} className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="flex items-start justify-between">
                <div>
                  <h3 className="font-display text-base font-bold text-[#0B1F4B]">{cat.displayName}</h3>
                  <p className="font-mono text-xs text-slate-500">{cat.code}</p>
                </div>
                <StatusBadge tone={cat.active ? 'success' : 'neutral'}>{cat.active ? 'ACTIVE' : 'INACTIVE'}</StatusBadge>
              </div>
              {cat.description && <p className="mt-2 text-xs text-slate-600">{cat.description}</p>}
              <p className="mt-3 text-xs font-semibold text-slate-800">Max payload: {cat.maxPayloadKg} kg</p>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
