import { useCallback, useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Info, MapPin, PackagePlus, RefreshCw } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { ShipmentProgress } from '@/modules/customer/components/ShipmentProgress';
import {
  ACTIVE_BOOKING_STATUSES,
  getBookingStatusTone,
  getStopAddress,
} from '@/modules/customer/utils/bookingHelpers';
import { useAuth } from '@/hooks/useAuth';
import { customerService } from '@/services/api/customerService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';

export function CustomerTrackingPage() {
  const { isCustomerPreview } = useAuth();
  const [searchParams] = useSearchParams();
  const requestedId = searchParams.get('bookingId');

  const [bookings, setBookings] = useState([]);
  const [selectedBooking, setSelectedBooking] = useState(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState('');

  const loadTracking = useCallback(async (isRefresh = false) => {
    if (isRefresh) setRefreshing(true);
    else setLoading(true);
    setError('');

    try {
      const listRes = await customerService.getBookings({ page: 0, size: 20 });
      const items = Array.isArray(listRes.data?.items) ? listRes.data.items : [];
      setBookings(items);

      let target = null;
      if (requestedId) {
        target = items.find((b) => b.bookingId === requestedId) || null;
        if (!target && !isCustomerPreview) {
          const detailRes = await customerService.getBookingById(requestedId);
          target = detailRes.data || null;
        }
      }
      if (!target) {
        target = items.find((b) => ACTIVE_BOOKING_STATUSES.has(b.status)) || items[0] || null;
      }
      setSelectedBooking(target);
    } catch (err) {
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [requestedId, isCustomerPreview]);

  useEffect(() => {
    loadTracking(false);
  }, [loadTracking]);

  if (loading) {
    return <LoadingState label="Loading shipment tracking…" />;
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-display text-xl font-bold text-slate-900">Live Tracking</h2>
          <p className="mt-1 text-sm text-slate-500">
            Track real-time booking status and delivery milestones from your Parcel Mithra orders.
          </p>
        </div>
        <Button
          variant="outline"
          size="sm"
          onClick={() => loadTracking(true)}
          disabled={refreshing || isCustomerPreview}
        >
          <RefreshCw className={`h-4 w-4 ${refreshing ? 'animate-spin' : ''}`} />
          Refresh Status
        </Button>
      </div>

      <div className="flex items-start gap-2.5 rounded-xl border border-slate-200 bg-slate-50 px-4 py-3 text-xs text-slate-700">
        <Info className="mt-0.5 h-4 w-4 shrink-0 text-brand-600" />
        <span>
          Displays verified booking status and stop details from <code className="font-mono">GET /api/v1/customers/bookings</code>.
          Live driver GPS coordinates and driver contact telemetry will appear automatically once the backend tracking endpoint is enabled.
        </span>
      </div>

      {error && (
        <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          <span>{error}</span>
          <Button size="sm" variant="outline" onClick={() => loadTracking(false)}>
            Retry
          </Button>
        </div>
      )}

      {!selectedBooking ? (
        <EmptyState
          icon={MapPin}
          title="No shipments to track yet"
          description="Create a two-wheeler delivery booking to track its pickup, transit, and completion stages."
          action={
            <Link to="/customer/book">
              <Button size="sm">
                <PackagePlus className="h-4 w-4" />
                Book a Two-Wheeler
              </Button>
            </Link>
          }
        />
      ) : (
        <div className="space-y-6">
          {bookings.length > 1 && (
            <div className="rounded-xl border border-slate-200 bg-white p-4">
              <label htmlFor="tracking-select" className="block text-xs font-medium text-slate-600">
                Select Booking to Track
              </label>
              <select
                id="tracking-select"
                value={selectedBooking.bookingId}
                onChange={(e) => {
                  const found = bookings.find((b) => b.bookingId === e.target.value);
                  if (found) setSelectedBooking(found);
                }}
                className="mt-1.5 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900"
              >
                {bookings.map((b) => (
                  <option key={b.bookingId} value={b.bookingId}>
                    {b.bookingNumber || b.bookingId} — {b.status}
                  </option>
                ))}
              </select>
            </div>
          )}

          <section className="space-y-5 rounded-xl border border-slate-200 bg-white p-6">
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-4">
              <div>
                <h3 className="font-display text-lg font-bold text-slate-900">
                  {selectedBooking.bookingNumber || selectedBooking.bookingId}
                </h3>
                <p className="text-xs text-slate-500">
                  Booked {formatDateTime(selectedBooking.createdAt)} · {selectedBooking.vehicleCategory}
                </p>
              </div>
              <StatusBadge tone={getBookingStatusTone(selectedBooking.status)}>
                {selectedBooking.status}
              </StatusBadge>
            </div>

            <ShipmentProgress status={selectedBooking.status} />

            <div className="grid gap-4 text-sm sm:grid-cols-2">
              <div className="rounded-lg border border-slate-200 p-4">
                <p className="text-xs font-semibold uppercase text-slate-500">Pickup Location</p>
                <p className="mt-1 text-slate-900">{getStopAddress(selectedBooking.stops, 'PICKUP')}</p>
              </div>
              <div className="rounded-lg border border-slate-200 p-4">
                <p className="text-xs font-semibold uppercase text-slate-500">Delivery Location</p>
                <p className="mt-1 text-slate-900">{getStopAddress(selectedBooking.stops, 'DROP')}</p>
              </div>
            </div>
          </section>
        </div>
      )}
    </div>
  );
}
