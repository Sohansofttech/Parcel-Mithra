import { useMemo, useState } from 'react';
import {
  ChevronDown,
  ChevronUp,
  FileCheck2,
  MapPin,
  Search,
  Truck,
} from 'lucide-react';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { BOOKING_STATUS } from '@/constants/appConstants';
import { formatInr } from './EarningsSummaryCards';

const STATUS_FILTERS = [
  { key: 'ALL', label: 'All Trips' },
  { key: BOOKING_STATUS.COMPLETED, label: 'Completed' },
  { key: BOOKING_STATUS.CANCELLED_BY_DRIVER, label: 'Cancelled by Driver' },
  { key: BOOKING_STATUS.EXPIRED, label: 'Expired' },
];

const STATUS_TONE = {
  [BOOKING_STATUS.COMPLETED]: 'success',
  [BOOKING_STATUS.CANCELLED_BY_DRIVER]: 'danger',
  [BOOKING_STATUS.EXPIRED]: 'warning',
};

function formatDateTime(isoString) {
  if (!isoString) return '—';
  const parsed = new Date(isoString);
  if (Number.isNaN(parsed.getTime())) return isoString;
  return parsed.toLocaleString('en-IN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  });
}

export function TripHistoryList({ trips = [] }) {
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [searchQuery, setSearchQuery] = useState('');
  const [dateFilter, setDateFilter] = useState('');
  const [expandedId, setExpandedId] = useState(null);

  const filteredTrips = useMemo(() => {
    const query = searchQuery.trim().toLowerCase();

    return trips.filter((trip) => {
      if (statusFilter !== 'ALL' && trip.status !== statusFilter) {
        return false;
      }

      if (dateFilter) {
        const tripDate = typeof trip.completedAt === 'string'
          ? trip.completedAt.slice(0, 10)
          : '';
        if (tripDate !== dateFilter) {
          return false;
        }
      }

      if (query) {
        const matchesBooking = trip.bookingNumber?.toLowerCase().includes(query);
        const matchesPickup = trip.pickupArea?.toLowerCase().includes(query);
        const matchesDrop = trip.dropArea?.toLowerCase().includes(query);
        if (!matchesBooking && !matchesPickup && !matchesDrop) {
          return false;
        }
      }

      return true;
    });
  }, [trips, statusFilter, searchQuery, dateFilter]);

  return (
    <div className="space-y-4">
      {/* Filters */}
      <div className="grid gap-3 rounded-xl border border-slate-200 bg-white p-4 sm:grid-cols-3">
        <div className="relative">
          <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input
            type="search"
            aria-label="Search trip history"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Search booking # or locality…"
            className="block w-full rounded-lg border border-slate-300 bg-white py-2 pl-9 pr-3 text-xs text-slate-900 placeholder:text-slate-400 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
          />
        </div>

        <select
          aria-label="Filter trip status"
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
        >
          {STATUS_FILTERS.map((opt) => (
            <option key={opt.key} value={opt.key}>
              {opt.label}
            </option>
          ))}
        </select>

        <input
          type="date"
          aria-label="Filter trip date"
          value={dateFilter}
          onChange={(e) => setDateFilter(e.target.value)}
          className="block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
        />
      </div>

      {/* Results */}
      {filteredTrips.length === 0 ? (
        <EmptyState
          icon={Truck}
          title="No matching trips found"
          description="Adjust your status, date, or locality filter to view past two-wheeler deliveries."
        />
      ) : (
        <ul className="space-y-3">
          {filteredTrips.map((trip) => {
            const isExpanded = expandedId === trip.id;
            const hasDetails = Boolean(trip.pod || trip.cancellationReason);

            return (
              <li
                key={trip.id}
                className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm"
              >
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-xs font-semibold text-slate-700">
                        {trip.bookingNumber}
                      </span>
                      <StatusBadge tone={STATUS_TONE[trip.status] || 'neutral'}>
                        {trip.status}
                      </StatusBadge>
                      <StatusBadge tone="neutral">
                        {trip.vehicleCategory || 'TWO_WHEELER'}
                      </StatusBadge>
                      {trip.pod?.handoverReference && (
                        <StatusBadge tone="info">
                          <FileCheck2 className="h-3 w-3" />
                          POD: {trip.pod.handoverReference}
                        </StatusBadge>
                      )}
                    </div>

                    <p className="flex items-center gap-1.5 text-sm font-medium text-slate-900">
                      <MapPin className="h-3.5 w-3.5 shrink-0 text-brand-600" />
                      <span>
                        {trip.pickupArea} → {trip.dropArea}
                      </span>
                    </p>

                    <p className="text-xs text-slate-500">
                      {formatDateTime(trip.completedAt)} · {trip.estimatedDistanceKm} km ·{' '}
                      {trip.goodsDescription}
                    </p>
                  </div>

                  <div className="flex flex-col items-end gap-2">
                    <span className="font-display text-lg font-bold text-slate-900 tabular-nums">
                      {formatInr(trip.driverPayoutInr)}
                    </span>

                    {hasDetails && (
                      <button
                        type="button"
                        onClick={() =>
                          setExpandedId(isExpanded ? null : trip.id)
                        }
                        aria-expanded={isExpanded}
                        className="inline-flex items-center gap-1 text-xs font-semibold text-brand-700 hover:underline"
                      >
                        {isExpanded ? 'Hide Details' : 'View POD / Details'}
                        {isExpanded ? (
                          <ChevronUp className="h-3.5 w-3.5" />
                        ) : (
                          <ChevronDown className="h-3.5 w-3.5" />
                        )}
                      </button>
                    )}
                  </div>
                </div>

                {isExpanded && trip.pod && (
                  <div className="mt-3 grid gap-2 rounded-lg border border-slate-100 bg-slate-50 p-3 text-xs text-slate-700 sm:grid-cols-2">
                    <div>
                      <span className="text-slate-500">Recipient: </span>
                      <strong>{trip.pod.recipientName}</strong>
                    </div>
                    <div>
                      <span className="text-slate-500">POD Reference: </span>
                      <strong className="font-mono">
                        {trip.pod.handoverReference}
                      </strong>
                    </div>
                    <div>
                      <span className="text-slate-500">Delivered At: </span>
                      <span>{formatDateTime(trip.pod.deliveredAt)}</span>
                    </div>
                    <div>
                      <span className="text-slate-500">Evidence: </span>
                      <span>
                        {[
                          trip.pod.photoName && `Photo (${trip.pod.photoName})`,
                          trip.pod.signaturePath && 'Recipient Signature',
                        ]
                          .filter(Boolean)
                          .join(' · ') || 'Reference logged'}
                      </span>
                    </div>
                  </div>
                )}

                {isExpanded && trip.cancellationReason && (
                  <div className="mt-3 rounded-lg border border-rose-100 bg-rose-50 px-3 py-2 text-xs text-rose-800">
                    <strong>Cancellation Reason: </strong>
                    {trip.cancellationReason}
                  </div>
                )}
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
