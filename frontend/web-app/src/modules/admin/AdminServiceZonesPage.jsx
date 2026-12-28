import { useCallback, useEffect, useState } from 'react';
import { MapPin, RefreshCw } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, PageHeader } from './components/AdminUi';

export function AdminServiceZonesPage() {
  const [zones, setZones] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getServiceZones(undefined, signal);
      setZones(res.data || []);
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
        title="Service Zones"
        description="Operational city boundaries across Bengaluru and future expansion hubs."
        actions={<Button variant="outline" size="sm" onClick={() => load()} disabled={loading}><RefreshCw className="h-3.5 w-3.5" />Refresh</Button>}
      />
      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading service zones…" />}
      {!loading && !error && zones.length === 0 && (
        <EmptyState icon={MapPin} title="No service zones configured" description="Create service zones in Supabase PostgreSQL after migration approval." />
      )}
      {!loading && zones.length > 0 && (
        <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
          {zones.map((z) => (
            <div key={z.id} className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="flex items-start justify-between">
                <div>
                  <h3 className="font-display text-base font-bold text-[#0B1F4B]">{z.name}</h3>
                  <p className="text-xs text-slate-500">{z.code} · {z.city}, {z.state}</p>
                </div>
                <StatusBadge tone={z.active ? 'success' : 'neutral'}>{z.active ? 'ACTIVE' : 'INACTIVE'}</StatusBadge>
              </div>
              <dl className="mt-4 grid grid-cols-2 gap-2 text-xs text-slate-600">
                <div><dt>Center</dt><dd className="font-mono text-slate-900">{z.centerLatitude.toFixed(4)}, {z.centerLongitude.toFixed(4)}</dd></div>
                <div><dt>Radius</dt><dd className="font-semibold text-slate-900">{z.radiusKm ? `${z.radiusKm} km` : 'Polygon'}</dd></div>
              </dl>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
