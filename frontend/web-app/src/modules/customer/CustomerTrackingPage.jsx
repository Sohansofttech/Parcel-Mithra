import { useCallback, useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { AlertTriangle, Clock, Info, KeyRound, MapPin, Navigation, PackagePlus, RefreshCw, User } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { GoogleDeliveryMap } from '@/components/maps/GoogleDeliveryMap';
import { ShipmentProgress } from '@/modules/customer/components/ShipmentProgress';
import {
  ACTIVE_BOOKING_STATUSES,
  getBookingStatusTone,
  getStopAddress,
} from '@/modules/customer/utils/bookingHelpers';
import { useAuth } from '@/hooks/useAuth';
import { customerService } from '@/services/api/customerService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';

const POLL_INTERVAL_MS = 15000;

export function CustomerTrackingPage() {
  const { isCustomerPreview } = useAuth();
  const [searchParams] = useSearchParams();
  const requestedId = searchParams.get('bookingId');

  const [bookings, setBookings] = useState([]);
  const [selectedBooking, setSelectedBooking] = useState(null);
  const [tracking, setTracking] = useState(null);
  const [trackingError, setTrackingError] = useState('');
  const [deliveryOtp, setDeliveryOtp] = useState(null);
  const [otpBusy, setOtpBusy] = useState(false);
  const [otpError, setOtpError] = useState('');
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState('');

  const loadLiveSnapshot = useCallback(async (bookingId, signal) => {
    if (!bookingId || isCustomerPreview) {
      setTracking(null);
      return;
    }
    try {
      const res = await customerService.getBookingTracking(bookingId, signal);
      setTracking(res.data || null);
      setTrackingError('');
    } catch (err) {
      if (err?.name === 'CanceledError' || err?.code === 'ERR_CANCELED') return;
      setTrackingError(formatErrorMessage(err));
    }
  }, [isCustomerPreview]);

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
      if (target?.bookingId) {
        await loadLiveSnapshot(target.bookingId);
      } else {
        setTracking(null);
      }
    } catch (err) {
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [requestedId, isCustomerPreview, loadLiveSnapshot]);

  useEffect(() => {
    loadTracking(false);
  }, [loadTracking]);

  useEffect(() => {
    const activeId = selectedBooking?.bookingId;
    const status = tracking?.status || selectedBooking?.status;
    if (!activeId || isCustomerPreview || !ACTIVE_BOOKING_STATUSES.has(status)) {
      return undefined;
    }
    const controller = new AbortController();
    const timer = setInterval(() => loadLiveSnapshot(activeId, controller.signal), POLL_INTERVAL_MS);
    return () => {
      controller.abort();
      clearInterval(timer);
    };
  }, [selectedBooking?.bookingId, selectedBooking?.status, tracking?.status, isCustomerPreview, loadLiveSnapshot]);

  const handleRequestDeliveryOtp = async () => {
    const id = selectedBooking?.bookingId;
    if (!id || isCustomerPreview) return;
    setOtpBusy(true);
    setOtpError('');
    try {
      const res = await customerService.requestDeliveryOtp(id);
      setDeliveryOtp(res.data || null);
    } catch (err) {
      setOtpError(formatErrorMessage(err));
    } finally {
      setOtpBusy(false);
    }
  };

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
          Displays verified booking status, masked assigned agent details, and latest recorded GPS telemetry from{' '}
          <code className="font-mono">GET /api/v1/customers/bookings/&#123;id&#125;/tracking</code> via secure{' '}
          <strong>HTTP polling every 15 seconds</strong> while a delivery is active.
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
                  if (found) {
                    setSelectedBooking(found);
                    loadLiveSnapshot(found.bookingId);
                  }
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

            <ShipmentProgress status={tracking?.status || selectedBooking.status} />

            {trackingError && (
              <div className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900">
                Live telemetry refresh notice: {trackingError}
              </div>
            )}

            <GoogleDeliveryMap
              title="Live Delivery Route Map"
              pickup={
                tracking?.pickupLatitude != null
                  ? { latitude: tracking.pickupLatitude, longitude: tracking.pickupLongitude, label: tracking.pickupAddress || 'Pickup' }
                  : null
              }
              drop={
                tracking?.dropLatitude != null
                  ? { latitude: tracking.dropLatitude, longitude: tracking.dropLongitude, label: tracking.dropAddress || 'Drop-off' }
                  : null
              }
              agent={
                tracking?.currentLatitude != null
                  ? { latitude: tracking.currentLatitude, longitude: tracking.currentLongitude, label: tracking.agentName || 'Delivery Partner' }
                  : null
              }
              stale={Boolean(tracking?.staleLocation)}
              heightClass="h-[280px]"
            />

            {!isCustomerPreview && ACTIVE_BOOKING_STATUSES.has(tracking?.status || selectedBooking.status) && (
              <div className="rounded-lg border border-blue-200 bg-blue-50/60 p-4 text-xs text-slate-800">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <p className="flex items-center gap-1.5 font-semibold text-[#0B1F4B]">
                      <KeyRound className="h-3.5 w-3.5 text-[#1E6BFF]" />
                      Drop-off Delivery Completion OTP
                    </p>
                    <p className="mt-0.5 text-slate-600">
                      Separate from Login OTP and Pickup OTP. Share only at parcel handover.
                    </p>
                  </div>
                  <Button size="sm" variant="outline" onClick={handleRequestDeliveryOtp} disabled={otpBusy}>
                    {otpBusy ? 'Generating…' : deliveryOtp?.bookingId === selectedBooking.bookingId ? 'Regenerate OTP' : 'Generate Delivery OTP'}
                  </Button>
                </div>
                {otpError && <p role="alert" className="mt-2 font-medium text-rose-700">{otpError}</p>}
                {deliveryOtp?.bookingId === selectedBooking.bookingId && deliveryOtp?.otp && (
                  <div className="mt-3 flex flex-wrap items-center gap-3 rounded-lg border border-blue-200 bg-white px-3 py-2">
                    <span className="font-mono text-lg font-bold tracking-[0.25em] text-[#0B1F4B]">{deliveryOtp.otp}</span>
                    <span className="text-[11px] text-slate-500">
                      Expires {formatDateTime(deliveryOtp.expiresAt)} · Channel: {deliveryOtp.channel}
                    </span>
                  </div>
                )}
              </div>
            )}

            {tracking && (tracking.agentName || tracking.currentLatitude != null) && (
              <div className="grid gap-4 text-sm sm:grid-cols-2">
                <div className="rounded-lg border border-slate-200 bg-slate-50 p-4">
                  <p className="flex items-center gap-1.5 text-xs font-semibold uppercase text-slate-500">
                    <User className="h-3.5 w-3.5" /> Assigned Partner
                  </p>
                  <p className="mt-1 font-semibold text-slate-900">{tracking.agentName || 'Assigning soon'}</p>
                  <p className="text-xs text-slate-600">
                    {tracking.agentPhoneMasked ? `Phone: ${tracking.agentPhoneMasked}` : 'Contact masked'}
                    {tracking.vehicleRegistrationMasked ? ` · Vehicle: ${tracking.vehicleRegistrationMasked}` : ''}
                  </p>
                </div>
                <div className="rounded-lg border border-slate-200 bg-slate-50 p-4">
                  <div className="flex items-center justify-between gap-2">
                    <p className="flex items-center gap-1.5 text-xs font-semibold uppercase text-slate-500">
                      <Navigation className="h-3.5 w-3.5" /> Latest GPS
                    </p>
                    <StatusBadge tone={tracking.staleLocation ? 'warning' : 'success'}>
                      {tracking.staleLocation ? 'STALE' : 'POLLING 15s'}
                    </StatusBadge>
                  </div>
                  <p className="mt-1 font-mono text-xs text-slate-900">
                    {tracking.currentLatitude != null && tracking.currentLongitude != null
                      ? `${Number(tracking.currentLatitude).toFixed(5)}, ${Number(tracking.currentLongitude).toFixed(5)}`
                      : 'Awaiting first GPS ping'}
                  </p>
                  <p className="mt-1 flex items-center gap-1 text-xs text-slate-500">
                    <Clock className="h-3 w-3" />
                    {tracking.lastLocationUpdatedAt
                      ? formatDateTime(tracking.lastLocationUpdatedAt)
                      : 'No telemetry received yet'}
                    {tracking.estimatedDurationMin != null ? ` · ETA ~${tracking.estimatedDurationMin} min` : ''}
                  </p>
                  {tracking.staleLocation && (
                    <p className="mt-1 flex items-center gap-1 text-[11px] font-medium text-amber-800">
                      <AlertTriangle className="h-3 w-3" />
                      Partner location has not updated in over 10 minutes.
                    </p>
                  )}
                </div>
              </div>
            )}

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
