import { useCallback, useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Bike, Eye, KeyRound, MapPin, PackagePlus, Search, X, XCircle } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { ShipmentProgress } from '@/modules/customer/components/ShipmentProgress';
import {
  ACTIVE_BOOKING_STATUSES,
  CANCELLABLE_BOOKING_STATUSES,
  getBookingStatusTone,
  getStopAddress,
} from '@/modules/customer/utils/bookingHelpers';
import { BOOKING_STATUS } from '@/constants/appConstants';
import { useAuth } from '@/hooks/useAuth';
import { customerService } from '@/services/api/customerService';
import { formatCurrencyINR, formatDateTime, formatErrorMessage } from '@/utils/formatters';

const STATUS_FILTERS = [
  { value: 'ALL', label: 'All Bookings' },
  { value: 'ACTIVE', label: 'Active Shipments' },
  { value: 'COMPLETED', label: 'Delivered' },
  { value: 'CANCELLED', label: 'Cancelled / Expired' },
];

export function CustomerBookingsPage() {
  const { isCustomerPreview } = useAuth();
  const [searchParams, setSearchParams] = useSearchParams();
  const initialStatus = searchParams.get('status')?.toUpperCase() || 'ALL';

  const [page, setPage] = useState(0);
  const [bookingsPage, setBookingsPage] = useState({
    items: [],
    totalElements: 0,
    totalPages: 0,
    hasNext: false,
    hasPrevious: false,
  });
  const [statusFilter, setStatusFilter] = useState(
    STATUS_FILTERS.some((f) => f.value === initialStatus) ? initialStatus : 'ALL'
  );
  const [searchQuery, setSearchQuery] = useState('');
  const [loading, setLoading] = useState(true);
  const [isDemo, setIsDemo] = useState(false);
  const [error, setError] = useState('');

  const [selectedBooking, setSelectedBooking] = useState(null);
  const [loadingDetail, setLoadingDetail] = useState(false);

  const [cancelTarget, setCancelTarget] = useState(null);
  const [cancelReason, setCancelReason] = useState('');
  const [cancelling, setCancelling] = useState(false);

  const [otpMap, setOtpMap] = useState({});
  const [otpLoadingId, setOtpLoadingId] = useState(null);
  const [otpErrorMap, setOtpErrorMap] = useState({});

  const handleGeneratePickupOtp = async (bookingId) => {
    if (!bookingId) return;
    setOtpLoadingId(bookingId);
    setOtpErrorMap((prev) => ({ ...prev, [bookingId]: '' }));
    try {
      const res = await customerService.generatePickupOtp(bookingId);
      setOtpMap((prev) => ({ ...prev, [bookingId]: { ...res.data, isDemo: Boolean(res.isDemo) } }));
    } catch (err) {
      setOtpErrorMap((prev) => ({ ...prev, [bookingId]: formatErrorMessage(err) }));
    } finally {
      setOtpLoadingId(null);
    }
  };

  const loadBookings = useCallback(async (targetPage) => {
    setLoading(true);
    setError('');
    try {
      const res = await customerService.getBookings({ page: targetPage, size: 10 });
      setIsDemo(Boolean(res.isDemo));
      setBookingsPage(
        res.data || { items: [], totalElements: 0, totalPages: 0, hasNext: false, hasPrevious: false }
      );
    } catch (err) {
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadBookings(page);
  }, [page, loadBookings]);

  const handleFilterChange = (nextStatus) => {
    setStatusFilter(nextStatus);
    if (nextStatus === 'ALL') {
      searchParams.delete('status');
    } else {
      searchParams.set('status', nextStatus);
    }
    setSearchParams(searchParams, { replace: true });
  };

  const handleViewDetails = async (booking) => {
    setSelectedBooking(booking);
    if (isCustomerPreview || !booking?.bookingId) return;
    setLoadingDetail(true);
    try {
      const res = await customerService.getBookingById(booking.bookingId);
      if (res.data) setSelectedBooking(res.data);
    } catch {
      // Keep summary row data if detail refresh fails
    } finally {
      setLoadingDetail(false);
    }
  };

  const handleConfirmCancel = async (event) => {
    event.preventDefault();
    if (!cancelTarget) return;
    setCancelling(true);
    setError('');
    try {
      await customerService.cancelBooking(cancelTarget.bookingId, cancelReason);
      setCancelTarget(null);
      setCancelReason('');
      setSelectedBooking(null);
      await loadBookings(page);
    } catch (err) {
      setError(formatErrorMessage(err));
    } finally {
      setCancelling(false);
    }
  };

  if (loading) {
    return <LoadingState label="Loading your bookings…" />;
  }

  const allItems = Array.isArray(bookingsPage.items) ? bookingsPage.items : [];
  const filteredItems = allItems.filter((b) => {
    if (statusFilter === 'ACTIVE' && !ACTIVE_BOOKING_STATUSES.has(b.status)) return false;
    if (statusFilter === 'COMPLETED' && b.status !== BOOKING_STATUS.COMPLETED) return false;
    if (
      statusFilter === 'CANCELLED' &&
      b.status !== BOOKING_STATUS.EXPIRED &&
      !String(b.status || '').startsWith('CANCELLED_')
    ) {
      return false;
    }
    if (!searchQuery.trim()) return true;
    const q = searchQuery.trim().toLowerCase();
    const idStr = String(b.bookingNumber || b.bookingId || '').toLowerCase();
    const pickupStr = getStopAddress(b.stops, 'PICKUP').toLowerCase();
    const dropStr = getStopAddress(b.stops, 'DROP').toLowerCase();
    return idStr.includes(q) || pickupStr.includes(q) || dropStr.includes(q);
  });

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-display text-xl font-bold text-slate-900">My Bookings</h2>
          <p className="mt-1 text-sm text-slate-500">
            View booking history, inspect fare breakdowns, and cancel eligible deliveries.
          </p>
        </div>
        <Link to="/customer/book">
          <Button size="sm">
            <PackagePlus className="h-4 w-4" />
            Book a Two-Wheeler
          </Button>
        </Link>
      </div>

      {error && (
        <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          <span>{error}</span>
          <Button size="sm" variant="outline" onClick={() => loadBookings(page)}>
            Retry
          </Button>
        </div>
      )}

      {/* Search & Status Filters */}
      {isDemo && (
        <div className="flex flex-wrap items-center gap-2 rounded-xl border border-brand-200 bg-brand-50/60 px-4 py-2.5 text-xs text-brand-900">
          <StatusBadge tone="info">DEMO DATA</StatusBadge>
          <span>Showing sample local preview bookings. Changes stay in your browser preview.</span>
        </div>
      )}
      <div className="flex flex-col gap-3 rounded-xl border border-slate-200 bg-white p-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex flex-wrap gap-1.5">
          {STATUS_FILTERS.map((f) => (
            <button
              key={f.value}
              type="button"
              onClick={() => handleFilterChange(f.value)}
              className={
                statusFilter === f.value
                  ? 'rounded-lg bg-brand-600 px-3 py-1.5 text-xs font-semibold text-white'
                  : 'rounded-lg bg-slate-100 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-200'
              }
            >
              {f.label}
            </button>
          ))}
        </div>
        <div className="relative w-full sm:w-64">
          <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input
            type="search"
            aria-label="Search bookings"
            placeholder="Search booking ID or address…"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            className="w-full rounded-lg border border-slate-300 bg-white py-2 pl-9 pr-3 text-xs text-slate-900 placeholder:text-slate-400 focus:border-brand-500 focus:outline-none"
          />
        </div>
      </div>

      {filteredItems.length === 0 ? (
        <EmptyState
          icon={Bike}
          title="No bookings yet"
          description={
            allItems.length === 0
              ? 'You have not placed any two-wheeler delivery bookings yet.'
              : 'No bookings match the selected status filter or search query.'
          }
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
        <div className="space-y-3">
          {filteredItems.map((booking) => {
            const id = booking.bookingNumber || booking.bookingId;
            const canCancel = CANCELLABLE_BOOKING_STATUSES.has(booking.status);
            const canShowPickupOtp = [
              BOOKING_STATUS.DRIVER_ASSIGNED,
              BOOKING_STATUS.DRIVER_ARRIVED_PICKUP,
              'HEADING_TO_PICKUP',
            ].includes(booking.status);
            const otpEntry = otpMap[booking.bookingId];
            const otpExpired =
              otpEntry?.expiresAt && new Date(otpEntry.expiresAt).getTime() <= Date.now();
            const otpErr = otpErrorMap[booking.bookingId];
            return (
              <article
                key={booking.bookingId || id}
                className="flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-brand-200 hover:shadow-md sm:flex-row sm:items-center sm:justify-between"
              >
                <div className="min-w-0 space-y-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="rounded-md bg-slate-100 px-2 py-0.5 font-mono text-sm font-bold text-slate-900">
                      {id}
                    </span>
                    <StatusBadge tone={getBookingStatusTone(booking.status)}>
                      {booking.status}
                    </StatusBadge>
                    <span className="font-display text-sm font-bold text-slate-900 tabular-nums">
                      {formatCurrencyINR(booking.quotedAmountInr)}
                    </span>
                  </div>
                  <div className="space-y-1 text-xs text-slate-600">
                    <p className="flex items-center gap-2">
                      <span className="flex h-4 w-4 shrink-0 items-center justify-center rounded-full bg-rose-600 text-[9px] font-bold text-white">
                        P
                      </span>
                      <span className="truncate">
                        <span className="font-medium text-slate-800">Pickup:</span>{' '}
                        {getStopAddress(booking.stops, 'PICKUP')}
                      </span>
                    </p>
                    <p className="flex items-center gap-2">
                      <span className="flex h-4 w-4 shrink-0 items-center justify-center rounded-full bg-rose-600 text-[9px] font-bold text-white">
                        D
                      </span>
                      <span className="truncate">
                        <span className="font-medium text-slate-800">Drop:</span>{' '}
                        {getStopAddress(booking.stops, 'DROP')}
                      </span>
                    </p>
                  </div>
                  <p className="text-xs text-slate-500">
                    Booked: {formatDateTime(booking.createdAt)} · {booking.vehicleCategory}
                  </p>
                  {otpEntry && (
                    <div className="mt-2 inline-flex flex-wrap items-center gap-2 rounded-lg border border-brand-200 bg-brand-50 px-3 py-1.5 text-xs text-brand-900">
                      <span className="font-semibold">
                        Pickup Code{otpEntry.isDemo ? ' (Demo)' : ''}:
                      </span>
                      <span className="font-mono text-sm font-bold tracking-widest">
                        {otpEntry.otp}
                      </span>
                      {otpEntry.expiresAt && (
                        <span className={otpExpired ? 'text-rose-700 font-semibold' : 'text-brand-700'}>
                          {otpExpired ? 'Expired — regenerate' : `Valid until ${formatDateTime(otpEntry.expiresAt)}`}
                        </span>
                      )}
                    </div>
                  )}
                  {otpErr && (
                    <p role="alert" className="text-xs text-rose-700">
                      {otpErr}
                    </p>
                  )}
                </div>

                <div className="flex shrink-0 flex-wrap gap-2">
                  {canShowPickupOtp && (
                    <Button
                      variant="outline"
                      size="sm"
                      disabled={isCustomerPreview || otpLoadingId === booking.bookingId}
                      onClick={() => handleGeneratePickupOtp(booking.bookingId)}
                    >
                      <KeyRound className="h-3.5 w-3.5" />
                      {otpLoadingId === booking.bookingId
                        ? 'Generating…'
                        : otpEntry
                        ? 'Regenerate Code'
                        : 'View Pickup Code'}
                    </Button>
                  )}
                  <Button variant="outline" size="sm" onClick={() => handleViewDetails(booking)}>
                    <Eye className="h-3.5 w-3.5" />
                    View Details
                  </Button>
                  <Link to={`/customer/tracking?bookingId=${booking.bookingId}`}>
                    <Button size="sm">
                      <MapPin className="h-3.5 w-3.5" />
                      Track
                    </Button>
                  </Link>
                  {canCancel && (
                    <Button
                      variant="ghost"
                      size="sm"
                      disabled={isCustomerPreview}
                      title={isCustomerPreview ? 'Disabled in Development Preview Mode' : 'Cancel booking'}
                      onClick={() => setCancelTarget(booking)}
                      className="text-rose-600 hover:bg-rose-50 hover:text-rose-700"
                    >
                      <XCircle className="h-3.5 w-3.5" />
                      Cancel
                    </Button>
                  )}
                </div>
              </article>
            );
          })}

          {/* Pagination */}
          {bookingsPage.totalPages > 1 && (
            <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-4 py-3 text-xs text-slate-600">
              <span>
                Page {page + 1} of {bookingsPage.totalPages} ({bookingsPage.totalElements} total)
              </span>
              <div className="flex gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  disabled={!bookingsPage.hasPrevious}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  Previous
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  disabled={!bookingsPage.hasNext}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                </Button>
              </div>
            </div>
          )}
        </div>
      )}

      {/* Booking Details Modal */}
      {selectedBooking && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
        >
          <div className="max-h-[90vh] w-full max-w-2xl overflow-y-auto rounded-2xl bg-white p-6 shadow-xl">
            <div className="flex items-center justify-between border-b border-slate-100 pb-4">
              <div>
                <h3 className="font-display text-lg font-bold text-slate-900">
                  Booking {selectedBooking.bookingNumber || selectedBooking.bookingId}
                </h3>
                <p className="text-xs text-slate-500">
                  Created {formatDateTime(selectedBooking.createdAt)}
                </p>
              </div>
              <button
                type="button"
                aria-label="Close booking details"
                onClick={() => setSelectedBooking(null)}
                className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="mt-4 space-y-5">
              {loadingDetail && <p className="text-xs text-slate-500">Refreshing latest status…</p>}
              <ShipmentProgress status={selectedBooking.status} />

              <div className="grid gap-4 text-sm sm:grid-cols-2">
                <div className="rounded-lg border border-slate-200 p-3">
                  <p className="text-xs font-semibold uppercase text-slate-500">Pickup Stop</p>
                  <p className="mt-1 text-slate-900">{getStopAddress(selectedBooking.stops, 'PICKUP')}</p>
                </div>
                <div className="rounded-lg border border-slate-200 p-3">
                  <p className="text-xs font-semibold uppercase text-slate-500">Delivery Stop</p>
                  <p className="mt-1 text-slate-900">{getStopAddress(selectedBooking.stops, 'DROP')}</p>
                </div>
              </div>

              {selectedBooking.fareBreakdown && (
                <div className="rounded-lg border border-slate-200 bg-slate-50 p-4 text-sm">
                  <p className="font-semibold text-slate-900">Fare Breakdown</p>
                  <dl className="mt-2 grid grid-cols-2 gap-2 text-xs sm:grid-cols-3">
                    <div>
                      <dt className="text-slate-500">Base Fare</dt>
                      <dd className="font-medium text-slate-900">
                        {formatCurrencyINR(selectedBooking.fareBreakdown.baseFareInr)}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Distance Fare</dt>
                      <dd className="font-medium text-slate-900">
                        {formatCurrencyINR(selectedBooking.fareBreakdown.distanceFareInr)}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Tax</dt>
                      <dd className="font-medium text-slate-900">
                        {formatCurrencyINR(selectedBooking.fareBreakdown.taxInr)}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Total</dt>
                      <dd className="font-bold text-slate-900">
                        {formatCurrencyINR(selectedBooking.fareBreakdown.totalInr)}
                      </dd>
                    </div>
                  </dl>
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Cancel Booking Modal */}
      {cancelTarget && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
        >
          <form
            onSubmit={handleConfirmCancel}
            className="w-full max-w-md rounded-2xl bg-white p-6 shadow-xl"
          >
            <h3 className="font-display text-lg font-bold text-slate-900">
              Cancel Booking {cancelTarget.bookingNumber}
            </h3>
            <p className="mt-1 text-xs text-slate-600">
              Provide an optional cancellation reason. Only bookings prior to driver pickup can be cancelled.
            </p>
            <textarea
              rows={3}
              maxLength={300}
              placeholder="Reason for cancellation (optional)"
              value={cancelReason}
              onChange={(e) => setCancelReason(e.target.value)}
              className="mt-4 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none"
            />
            <div className="mt-5 flex justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => { setCancelTarget(null); setCancelReason(''); }}
                disabled={cancelling}
              >
                Keep Booking
              </Button>
              <Button type="submit" variant="danger" size="sm" disabled={cancelling}>
                {cancelling ? 'Cancelling…' : 'Confirm Cancellation'}
              </Button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
