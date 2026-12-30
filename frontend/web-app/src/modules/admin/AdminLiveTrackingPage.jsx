import { useCallback, useEffect, useState } from 'react';
import { AlertTriangle, Clock, MapPin, Navigation, RefreshCw } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { GoogleDeliveryMap } from '@/components/maps/GoogleDeliveryMap';
import { adminApi } from '@/services/api/adminService';
import { integrationsConfig } from '@/services/integrations/integrationsConfig';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader } from './components/AdminUi';

export function AdminLiveTrackingPage() {
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [items, setItems] = useState([]);
  const [selected, setSelected] = useState(null);
  const [autoRefresh, setAutoRefresh] = useState(true);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const mapsConfigured = Boolean(integrationsConfig?.googleMapsApiKey);

  const load = useCallback(async (signal) => {
    setError(null);
    try {
      const res = await adminApi.getLiveTracking({ search, status: statusFilter }, signal);
      const list = res.data || [];
      setItems(list);
      setSelected((prev) => (prev ? list.find((i) => i.bookingId === prev.bookingId) || list[0] || null : list[0] || null));
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [search, statusFilter]);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  useEffect(() => {
    if (!autoRefresh) return undefined;
    const id = setInterval(() => load(), 15000);
    return () => clearInterval(id);
  }, [autoRefresh, load]);

  const staleCount = items.filter((i) => i.staleLocation).length;

  return (
    <div className="space-y-6">
      <PageHeader
        title="Live Tracking Operations"
        description="Monitor active two-wheeler deliveries, agent locations, ETAs, and stale-location warnings."
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <label className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700">
              <input type="checkbox" checked={autoRefresh} onChange={(e) => setAutoRefresh(e.target.checked)} />
              Auto-refresh (15s)
            </label>
            <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </Button>
          </div>
        }
      />

      <LocalDemoBanner moduleName="Live Tracking" />

      {!mapsConfigured && (
        <div className="flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs text-amber-900">
          <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" />
          <p>
            <strong>Google Maps key not configured on frontend.</strong> Set{' '}
            <code className="rounded bg-white px-1 py-0.5 font-mono">VITE_GOOGLE_MAPS_API_KEY</code> to render interactive route maps.
            Live coordinates, ETAs, and stale-location alerts still load directly from authenticated backend APIs below.
          </p>
        </div>
      )}

      <div className="flex flex-wrap items-center gap-3">
        <input
          type="search"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          placeholder="Search booking #, agent, or customer…"
          className="w-full max-w-sm rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:border-[#1E6BFF] focus:outline-none focus:ring-2 focus:ring-[#1E6BFF]/20"
        />
        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
        >
          <option value="">All Active Statuses</option>
          <option value="DRIVER_ASSIGNED">DRIVER_ASSIGNED</option>
          <option value="DRIVER_ARRIVED_PICKUP">DRIVER_ARRIVED_PICKUP</option>
          <option value="LOADING">LOADING</option>
          <option value="IN_TRANSIT">IN_TRANSIT</option>
          <option value="ARRIVED_DROP">ARRIVED_DROP</option>
        </select>
        {staleCount > 0 && (
          <StatusBadge tone="warning">
            <AlertTriangle className="mr-1 inline h-3 w-3" />
            {staleCount} stale location{staleCount > 1 ? 's' : ''}
          </StatusBadge>
        )}
      </div>

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading active deliveries…" />}
      {!loading && !error && items.length === 0 && (
        <EmptyState icon={Navigation} title="No active deliveries right now" description="Assigned or in-transit two-wheeler trips will appear here automatically." />
      )}

      {!loading && items.length > 0 && (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-5">
          <div className="space-y-3 xl:col-span-2">
            {items.map((item) => {
              const isSelected = selected?.bookingId === item.bookingId;
              return (
                <button
                  key={item.bookingId}
                  type="button"
                  onClick={() => setSelected(item)}
                  className={`w-full rounded-xl border p-4 text-left transition ${
                    isSelected ? 'border-[#1E6BFF] bg-blue-50/50 shadow-sm' : 'border-slate-200 bg-white hover:border-slate-300'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="font-semibold text-[#0B1F4B]">{item.bookingNumber}</p>
                      <p className="text-xs text-slate-600">Agent: {item.agentName || 'Unassigned'} {item.agentPhoneMasked ? `(${item.agentPhoneMasked})` : ''}</p>
                    </div>
                    <StatusBadge tone={item.staleLocation ? 'warning' : 'success'}>
                      {item.staleLocation ? 'STALE' : 'LIVE'}
                    </StatusBadge>
                  </div>
                  <div className="mt-2 flex flex-wrap items-center gap-2 text-[11px] text-slate-500">
                    <StatusBadge tone="info">{item.bookingStatus}</StatusBadge>
                    {item.estimatedDurationMin != null && <span>ETA ~{item.estimatedDurationMin} min</span>}
                    {item.estimatedDistanceKm != null && <span>· {item.estimatedDistanceKm} km</span>}
                  </div>
                </button>
              );
            })}
          </div>

          <div className="xl:col-span-3">
            {selected && (
              <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
                <div className="border-b border-slate-200 bg-slate-900 px-5 py-4 text-white">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div>
                      <p className="text-xs text-slate-300">Active Trip Telemetry</p>
                      <h3 className="font-display text-lg font-bold">{selected.bookingNumber}</h3>
                    </div>
                    <StatusBadge tone={selected.staleLocation ? 'warning' : 'success'}>
                      {selected.staleLocation ? 'Stale Location (>10m)' : 'Live Signal'}
                    </StatusBadge>
                  </div>
                </div>
                <div className="space-y-4 p-5 text-sm">
                  <GoogleDeliveryMap
                    title="Active Fleet Route View"
                    trips={items}
                    selectedBookingId={selected.bookingId}
                    onSelectTrip={(trip) => setSelected(trip)}
                    pickup={
                      selected.pickupLatitude != null
                        ? { latitude: selected.pickupLatitude, longitude: selected.pickupLongitude, label: selected.pickupAddress || 'Pickup' }
                        : null
                    }
                    drop={
                      selected.dropLatitude != null
                        ? { latitude: selected.dropLatitude, longitude: selected.dropLongitude, label: selected.dropAddress || 'Drop-off' }
                        : null
                    }
                    agent={
                      selected.currentLatitude != null
                        ? { latitude: selected.currentLatitude, longitude: selected.currentLongitude, label: selected.agentName || 'Agent' }
                        : null
                    }
                    stale={Boolean(selected.staleLocation)}
                    heightClass="h-[280px]"
                  />

                  <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                    <div className="rounded-lg border border-slate-200 p-3">
                      <p className="text-[11px] font-semibold uppercase text-slate-500">Pickup</p>
                      <p className="mt-1 text-xs text-slate-800">{selected.pickupAddress || '—'}</p>
                    </div>
                    <div className="rounded-lg border border-slate-200 p-3">
                      <p className="text-[11px] font-semibold uppercase text-slate-500">Drop-off</p>
                      <p className="mt-1 text-xs text-slate-800">{selected.dropAddress || '—'}</p>
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-slate-50 px-4 py-3 text-xs text-slate-600">
                    <span>Customer: <strong className="text-slate-800">{selected.customerName}</strong></span>
                    <span className="inline-flex items-center gap-1">
                      <Clock className="h-3.5 w-3.5" />
                      Last ping: {selected.lastLocationUpdatedAt ? formatDateTime(selected.lastLocationUpdatedAt) : 'Never'}
                    </span>
                  </div>
                </div>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
