import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  Bike,
  CheckCircle2,
  Clock,
  Info,
  KeyRound,
  MapPin,
  PackagePlus,
  Phone,
  RefreshCw,
  Star,
  UserCheck,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { LiveTrackingMap } from '@/modules/customer/components/LiveTrackingMap';
import { ShipmentProgress } from '@/modules/customer/components/ShipmentProgress';
import {
  ACTIVE_BOOKING_STATUSES,
  getBookingStatusTone,
} from '@/modules/customer/utils/bookingHelpers';
import { BOOKING_STATUS } from '@/constants/appConstants';
import { useAuth } from '@/hooks/useAuth';
import { customerService } from '@/services/api/customerService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';

const TRACKING_POLL_INTERVAL_MS = 8000;

function formatStopTypeLabel(stopType, index) {
  if (stopType === 'PICKUP') return 'Pickup Location';
  if (stopType === 'DROP') return 'Delivery Location';
  return `Waypoint ${index}`;
}

export function CustomerTrackingPage() {
  const { isCustomerPreview } = useAuth();
  const [searchParams] = useSearchParams();
  const requestedId = searchParams.get('bookingId');

  const [bookings, setBookings] = useState([]);
  const [selectedBooking, setSelectedBooking] = useState(null);
  const [tracking, setTracking] = useState(null);
  const [deliveryOtp, setDeliveryOtp] = useState(null);
  const [otpBusy, setOtpBusy] = useState(false);
  const [otpError, setOtpError] = useState('');
  const [loading, setLoading] = useState(true);
  const [isDemo, setIsDemo] = useState(false);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState('');
  const [trackingError, setTrackingError] = useState('');
  const [authBlocked, setAuthBlocked] = useState(false);

  const [pickupOtp, setPickupOtp] = useState(null);
  const [otpLoading, setOtpLoading] = useState(false);

  const [rating, setRating] = useState(5);
  const [reviewComment, setReviewComment] = useState('');
  const [reviewSubmitting, setReviewSubmitting] = useState(false);
  const [reviewError, setReviewError] = useState('');
  const [submittedReviews, setSubmittedReviews] = useState({});
  const [isPageVisible, setIsPageVisible] = useState(() =>
    typeof document === 'undefined' ? true : document.visibilityState !== 'hidden'
  );

  const trackingInFlightRef = useRef(false);
  const activeBookingIdRef = useRef(null);
  const isMountedRef = useRef(true);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  useEffect(() => {
    if (typeof document === 'undefined') return undefined;
    const handleVisibilityChange = () => {
      setIsPageVisible(document.visibilityState !== 'hidden');
    };
    document.addEventListener('visibilitychange', handleVisibilityChange);
    return () => document.removeEventListener('visibilitychange', handleVisibilityChange);
  }, []);

  const fetchTrackingDetails = useCallback(
    async (bookingId, { isRefresh = false } = {}) => {
      if (!bookingId || isCustomerPreview || trackingInFlightRef.current) {
        return;
      }

      trackingInFlightRef.current = true;
      if (isRefresh) setRefreshing(true);
      setTrackingError('');

      try {
        const res = await customerService.getBookingTracking(bookingId);
        if (!isMountedRef.current || activeBookingIdRef.current !== bookingId) {
          return;
        }
        setTracking(res?.data || null);
        if (res?.isDemo) setIsDemo(true);
        setAuthBlocked(false);
      } catch (err) {
        if (!isMountedRef.current || activeBookingIdRef.current !== bookingId) {
          return;
        }
        const status = err?.response?.status;
        if (status === 401 || status === 403) {
          setAuthBlocked(true);
        }
        setTrackingError(formatErrorMessage(err));
      } finally {
        trackingInFlightRef.current = false;
        if (isMountedRef.current && isRefresh) {
          setRefreshing(false);
        }
      }
    },
    [isCustomerPreview]
  );

  const loadBookings = useCallback(
    async (isRefresh = false) => {
      if (isRefresh) setRefreshing(true);
      else setLoading(true);
      setError('');

      try {
        const listRes = await customerService.getBookings({ page: 0, size: 20 });
        if (!isMountedRef.current) return;
        setIsDemo(Boolean(listRes.isDemo));
        const items = Array.isArray(listRes.data?.items) ? listRes.data.items : [];
        setBookings(items);

        let target = null;
        if (requestedId) {
          target = items.find((b) => b.bookingId === requestedId) || null;
          if (!target && !isCustomerPreview) {
            const detailRes = await customerService.getBookingById(requestedId);
            if (!isMountedRef.current) return;
            target = detailRes.data || null;
          }
        }
        if (!target) {
          target = items.find((b) => ACTIVE_BOOKING_STATUSES.has(b.status)) || items[0] || null;
        }

        activeBookingIdRef.current = target?.bookingId || null;
        setSelectedBooking(target);
        setTracking(null);
        setAuthBlocked(false);

        if (target?.bookingId && !isCustomerPreview) {
          await fetchTrackingDetails(target.bookingId, { isRefresh: false });
        }
      } catch (err) {
        if (isMountedRef.current) {
          setError(formatErrorMessage(err));
        }
      } finally {
        if (isMountedRef.current) {
          setLoading(false);
          setRefreshing(false);
        }
      }
    },
    [requestedId, isCustomerPreview, fetchTrackingDetails]
  );

  useEffect(() => {
    loadBookings(false);
  }, [loadBookings]);

  const effectiveStatus = tracking?.status || selectedBooking?.status;
  const isActiveTrip = Boolean(effectiveStatus && ACTIVE_BOOKING_STATUSES.has(effectiveStatus));

  useEffect(() => {
    const bookingId = selectedBooking?.bookingId;
    if (
      isCustomerPreview ||
      isDemo ||
      !bookingId ||
      !isActiveTrip ||
      !isPageVisible ||
      authBlocked
    ) {
      return undefined;
    }

    const intervalId = window.setInterval(() => {
      fetchTrackingDetails(bookingId, { isRefresh: false });
    }, TRACKING_POLL_INTERVAL_MS);

    return () => {
      window.clearInterval(intervalId);
    };
  }, [
    selectedBooking?.bookingId,
    isCustomerPreview,
    isDemo,
    isActiveTrip,
    isPageVisible,
    authBlocked,
    fetchTrackingDetails,
  ]);

  const handleSelectBooking = (bookingId) => {
    const found = bookings.find((b) => b.bookingId === bookingId);
    if (!found) return;
    activeBookingIdRef.current = found.bookingId;
    setSelectedBooking(found);
    setTracking(null);
    setDeliveryOtp(null);
    setOtpError('');
    setTrackingError('');
    setAuthBlocked(false);
    if (!isCustomerPreview) {
      fetchTrackingDetails(found.bookingId, { isRefresh: false });
    }
  };

  const handleRequestDeliveryOtp = async () => {
    const bookingId = selectedBooking?.bookingId;
    if (!bookingId || isCustomerPreview) return;
    setOtpBusy(true);
    setOtpError('');
    try {
      const response = await customerService.requestDeliveryOtp(bookingId);
      setDeliveryOtp(response.data || null);
    } catch (err) {
      setOtpError(formatErrorMessage(err));
    } finally {
      setOtpBusy(false);
    }
  };

  const handleGeneratePickupOtp = async () => {
    const bookingId = selectedBooking?.bookingId;
    if (!bookingId) return;
    setOtpLoading(true);
    setOtpError('');
    try {
      const res = await customerService.generatePickupOtp(bookingId);
      setPickupOtp({ ...res.data, isDemo: Boolean(res.isDemo) });
    } catch (err) {
      setOtpError(formatErrorMessage(err));
    } finally {
      setOtpLoading(false);
    }
  };

  const handleSubmitReview = async (e) => {
    e.preventDefault();
    const bookingId = selectedBooking?.bookingId;
    if (!bookingId || submittedReviews[bookingId]) return;
    setReviewSubmitting(true);
    setReviewError('');
    try {
      const res = await customerService.submitReview({
        bookingId,
        rating,
        comment: reviewComment,
      });
      setSubmittedReviews((prev) => ({ ...prev, [bookingId]: res.data }));
    } catch (err) {
      setReviewError(formatErrorMessage(err));
    } finally {
      setReviewSubmitting(false);
    }
  };

  if (loading) {
    return <LoadingState label="Loading shipment tracking…" />;
  }

  const displayStops = Array.isArray(tracking?.stops) && tracking.stops.length > 0
    ? [...tracking.stops].sort((a, b) => (a.sequenceOrder ?? 0) - (b.sequenceOrder ?? 0))
    : Array.isArray(selectedBooking?.stops)
      ? selectedBooking.stops
      : [];

  const displayEvents = Array.isArray(tracking?.events) ? tracking.events : [];
  const driverInfo = tracking?.driver || null;
  const driverPhone = driverInfo?.phone || driverInfo?.driverPhone || null;
  const canGeneratePickupOtp = [
    BOOKING_STATUS.DRIVER_ASSIGNED,
    BOOKING_STATUS.DRIVER_ARRIVED_PICKUP,
    'HEADING_TO_PICKUP',
  ].includes(effectiveStatus);
  const isCompletedTrip = effectiveStatus === BOOKING_STATUS.COMPLETED;
  const podSummary = tracking?.proofOfDelivery || null;
  const submittedReview = selectedBooking?.bookingId
    ? submittedReviews[selectedBooking.bookingId] || tracking?.review || null
    : tracking?.review || null;

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-display text-xl font-bold text-slate-900">Live Tracking</h2>
          <p className="mt-1 text-sm text-slate-500">
            Track real-time booking status, driver location, and delivery milestones for your Parcel Mithra orders.
          </p>
        </div>
        <Button
          variant="outline"
          size="sm"
          onClick={() =>
            selectedBooking?.bookingId
              ? fetchTrackingDetails(selectedBooking.bookingId, { isRefresh: true })
              : loadBookings(true)
          }
          disabled={refreshing || isCustomerPreview}
        >
          <RefreshCw className={`h-4 w-4 ${refreshing ? 'animate-spin' : ''}`} />
          Refresh Status
        </Button>
      </div>

      {isCustomerPreview && (
        <div className="flex items-start gap-2.5 rounded-xl border border-slate-200 bg-slate-50 px-4 py-3 text-xs text-slate-700">
          <Info className="mt-0.5 h-4 w-4 shrink-0 text-brand-600" />
          <span>
            Development Preview Mode: live tracking polling is disabled. Sign in with a customer account to view live driver GPS updates.
          </span>
        </div>
      )}

      {error && (
        <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          <span>{error}</span>
          <Button size="sm" variant="outline" onClick={() => loadBookings(false)}>
            Retry
          </Button>
        </div>
      )}

      {trackingError && selectedBooking && (
        <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs text-amber-900">
          <span>Live tracking update unavailable: {trackingError}</span>
          <Button
            size="sm"
            variant="outline"
            onClick={() => fetchTrackingDetails(selectedBooking.bookingId, { isRefresh: true })}
          >
            Retry Tracking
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
          {isDemo && (
            <div className="flex flex-wrap items-center gap-2 rounded-xl border border-brand-200 bg-brand-50/60 px-4 py-2.5 text-xs text-brand-900">
              <StatusBadge tone="info">DEMO TRACKING</StatusBadge>
              <span>
                Demo tracking preview — simulated driver, stops, and timeline (real-time driver GPS is not simulated).
              </span>
            </div>
          )}
          {bookings.length > 1 && (
            <div className="rounded-xl border border-slate-200 bg-white p-4">
              <label htmlFor="tracking-select" className="block text-xs font-medium text-slate-600">
                Select Booking to Track
              </label>
              <select
                id="tracking-select"
                value={selectedBooking.bookingId}
                onChange={(e) => handleSelectBooking(e.target.value)}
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

          <section className="space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-4">
              <div>
                <h3 className="font-display text-lg font-bold text-slate-900">
                  {tracking?.bookingNumber || selectedBooking.bookingNumber || selectedBooking.bookingId}
                </h3>
                <p className="mt-0.5 text-xs text-slate-500">
                  Booked {formatDateTime(selectedBooking.createdAt)} ·{' '}
                  {tracking?.vehicleCategory || selectedBooking.vehicleCategory}
                  {tracking?.estimatedDistanceKm != null && (
                    <> · {tracking.estimatedDistanceKm} km</>
                  )}
                  {tracking?.estimatedDurationMin != null && (
                    <> · ~{tracking.estimatedDurationMin} min</>
                  )}
                </p>
              </div>
              <StatusBadge tone={getBookingStatusTone(effectiveStatus)}>
                {effectiveStatus}
              </StatusBadge>
            </div>

            <ShipmentProgress status={effectiveStatus} />

            <LiveTrackingMap
              stops={displayStops}
              latestLocation={tracking?.latestLocation || null}
              isActiveTrip={isActiveTrip}
              isDemo={isDemo}
            />

            {!isCustomerPreview && isActiveTrip && (
              <div className="rounded-lg border border-blue-200 bg-blue-50/60 p-4 text-xs text-slate-800">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <p className="flex items-center gap-1.5 font-semibold text-[#0B1F4B]">
                      <KeyRound className="h-3.5 w-3.5 text-[#1E6BFF]" />
                      Drop-off Delivery Completion OTP
                    </p>
                    <p className="mt-0.5 text-slate-600">
                      Share this one-time code with your assigned partner at parcel handover.
                    </p>
                  </div>
                  <Button size="sm" variant="outline" onClick={handleRequestDeliveryOtp} disabled={otpBusy}>
                    {otpBusy
                      ? 'Generating…'
                      : deliveryOtp?.bookingId === selectedBooking.bookingId
                        ? 'Regenerate OTP'
                        : 'Generate Delivery OTP'}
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

            {driverInfo && (
              <div className="rounded-2xl border border-slate-200 bg-gradient-to-r from-slate-50 to-white p-4 shadow-sm">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div className="flex items-center gap-3.5">
                    <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-brand-600 text-white shadow-sm">
                      <UserCheck className="h-5 w-5" />
                    </div>
                    <div>
                      <p className="font-display text-sm font-bold text-slate-900">
                        {driverInfo.driverName || 'Assigned Driver'}
                      </p>
                      {driverPhone && (
                        <p className="mt-0.5 flex items-center gap-1.5 text-xs text-slate-700">
                          <Phone className="h-3.5 w-3.5 text-brand-600" />
                          <span>{driverPhone}</span>
                        </p>
                      )}
                      <p className="mt-0.5 flex items-center gap-1.5 text-xs text-slate-600">
                        <Bike className="h-3.5 w-3.5 text-brand-600" />
                        <span>
                          {[driverInfo.vehicleMake, driverInfo.vehicleModel]
                            .filter(Boolean)
                            .join(' ') || 'Two-Wheeler'}
                          {driverInfo.vehicleRegistrationNumber
                            ? ` · ${driverInfo.vehicleRegistrationNumber}`
                            : ''}
                        </span>
                      </p>
                    </div>
                  </div>
                  {driverInfo.ratingAvg != null && (
                    <div className="inline-flex items-center gap-1 rounded-full border border-amber-200 bg-amber-50 px-3 py-1 text-xs font-semibold text-amber-800">
                      <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-500" />
                      <span>{Number(driverInfo.ratingAvg).toFixed(1)}</span>
                    </div>
                  )}
                </div>
              </div>
            )}

            {canGeneratePickupOtp && (
              <div className="rounded-xl border border-brand-200 bg-brand-50/60 p-4">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <p className="text-xs font-semibold uppercase tracking-wide text-brand-900">
                      Pickup Verification Code
                    </p>
                    <p className="mt-0.5 text-xs text-brand-800">
                      Share this code with your assigned driver at pickup so they can start the trip.
                    </p>
                  </div>
                  <Button
                    size="sm"
                    variant="outline"
                    disabled={isCustomerPreview || otpLoading}
                    onClick={handleGeneratePickupOtp}
                  >
                    <KeyRound className="h-3.5 w-3.5" />
                    {otpLoading ? 'Generating…' : pickupOtp ? 'Regenerate Code' : 'View Pickup Code'}
                  </Button>
                </div>
                {pickupOtp && pickupOtp.bookingId === selectedBooking.bookingId && (
                  <div className="mt-3 flex flex-wrap items-center gap-3 rounded-lg border border-brand-200 bg-white px-3.5 py-2.5 text-xs">
                    <span className="font-semibold text-slate-700">
                      Code{pickupOtp.isDemo ? ' (Demo)' : ''}:
                    </span>
                    <span className="font-mono text-base font-bold tracking-widest text-brand-900">
                      {pickupOtp.otp}
                    </span>
                    {pickupOtp.expiresAt && (
                      <span
                        className={
                          new Date(pickupOtp.expiresAt).getTime() <= Date.now()
                            ? 'font-semibold text-rose-700'
                            : 'text-slate-500'
                        }
                      >
                        {new Date(pickupOtp.expiresAt).getTime() <= Date.now()
                          ? 'Expired — regenerate'
                          : `Expires ${formatDateTime(pickupOtp.expiresAt)}`}
                      </span>
                    )}
                  </div>
                )}
                {otpError && (
                  <p role="alert" className="mt-2 text-xs text-rose-700">
                    {otpError}
                  </p>
                )}
              </div>
            )}

            <div className="grid gap-4 text-sm sm:grid-cols-2">
              {displayStops.map((stop, index) => (
                <div
                  key={stop.stopId || `${stop.stopType}-${index}`}
                  className="rounded-xl border border-slate-200 bg-slate-50/50 p-4"
                >
                  <div className="flex items-center gap-2">
                    <span className="inline-flex h-5 w-5 items-center justify-center rounded-full bg-red-600 text-[11px] font-bold text-white">
                      {stop.stopType === 'PICKUP' ? 'P' : stop.stopType === 'DROP' ? 'D' : index + 1}
                    </span>
                    <p className="text-xs font-semibold uppercase text-slate-500">
                      {formatStopTypeLabel(stop.stopType, index)}
                    </p>
                  </div>
                  <p className="mt-1.5 font-medium text-slate-900">{stop.addressLine || '—'}</p>
                  {stop.landmark && (
                    <p className="mt-0.5 text-xs text-slate-500">Landmark: {stop.landmark}</p>
                  )}
                  {(stop.arrivedAt || stop.completedAt) && (
                    <p className="mt-2 text-xs text-emerald-700">
                      {stop.completedAt
                        ? `Completed ${formatDateTime(stop.completedAt)}`
                        : `Arrived ${formatDateTime(stop.arrivedAt)}`}
                    </p>
                  )}
                </div>
              ))}
            </div>
          </section>

          {isCompletedTrip && (
            <section className="space-y-5 rounded-2xl border border-emerald-200 bg-white p-6 shadow-sm">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 pb-3">
                <div className="flex items-center gap-2">
                  <CheckCircle2 className="h-5 w-5 text-emerald-600" />
                  <h3 className="font-display text-base font-bold text-slate-900">
                    Delivery Completed &amp; Proof of Delivery
                  </h3>
                </div>
                {tracking?.completedAt && (
                  <span className="text-xs text-slate-500">
                    Delivered {formatDateTime(tracking.completedAt)}
                  </span>
                )}
              </div>

              {podSummary ? (
                <div className="grid gap-3 rounded-lg border border-slate-200 bg-slate-50 p-4 text-xs sm:grid-cols-2">
                  <div>
                    <p className="font-semibold text-slate-700">Recipient / Handover</p>
                    <p className="mt-0.5 text-slate-900">
                      {podSummary.recipientName || podSummary.handoverReference || 'Confirmed'}
                    </p>
                  </div>
                  <div>
                    <p className="font-semibold text-slate-700">POD Artifacts</p>
                    <p className="mt-0.5 text-slate-600">
                      {[
                        podSummary.hasPhoto ? 'Delivery photo' : null,
                        podSummary.hasSignature ? 'Recipient signature' : null,
                      ]
                        .filter(Boolean)
                        .join(' · ') || 'Recorded by driver'}
                    </p>
                  </div>
                </div>
              ) : (
                <p className="text-xs text-slate-600">
                  Trip marked completed by the driver. Proof of Delivery is recorded via the Driver Portal POD workflow.
                </p>
              )}

              <div className="border-t border-slate-100 pt-4">
                <h4 className="font-display text-sm font-bold text-slate-900">
                  Rate Your Delivery
                </h4>
                {submittedReview ? (
                  <div
                    role="status"
                    className="mt-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-xs text-emerald-900"
                  >
                    Thank you! Submitted {submittedReview.rating}/5 star rating
                    {submittedReview.comment ? ` — "${submittedReview.comment}"` : '.'}
                  </div>
                ) : (
                  <form onSubmit={handleSubmitReview} className="mt-3 space-y-3">
                    <div className="flex items-center gap-1.5" role="radiogroup" aria-label="Driver rating">
                      {[1, 2, 3, 4, 5].map((star) => (
                        <button
                          key={star}
                          type="button"
                          onClick={() => setRating(star)}
                          aria-label={`${star} star${star > 1 ? 's' : ''}`}
                          className="rounded p-1 transition hover:bg-amber-50"
                        >
                          <Star
                            className={`h-5 w-5 ${
                              star <= rating
                                ? 'fill-amber-400 text-amber-500'
                                : 'text-slate-300'
                            }`}
                          />
                        </button>
                      ))}
                      <span className="ml-2 text-xs font-semibold text-slate-700">
                        {rating} / 5
                      </span>
                    </div>
                    <textarea
                      rows={2}
                      maxLength={500}
                      value={reviewComment}
                      onChange={(e) => setReviewComment(e.target.value)}
                      placeholder="Optional feedback about your delivery partner…"
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 placeholder:text-slate-400 focus:border-brand-500 focus:outline-none"
                    />
                    {reviewError && (
                      <p role="alert" className="text-xs text-rose-700">
                        {reviewError}
                      </p>
                    )}
                    <Button type="submit" size="sm" disabled={isCustomerPreview || reviewSubmitting}>
                      {reviewSubmitting ? 'Submitting…' : 'Submit Rating'}
                    </Button>
                  </form>
                )}
              </div>
            </section>
          )}

          {displayEvents.length > 0 && (
            <section className="rounded-xl border border-slate-200 bg-white p-6">
              <h3 className="font-display text-base font-bold text-slate-900">
                Tracking Timeline
              </h3>
              <ol className="mt-4 space-y-3">
                {displayEvents.map((event) => (
                  <li
                    key={event.eventId || `${event.eventType}-${event.recordedAt}`}
                    className="flex items-start justify-between gap-3 border-l-2 border-brand-200 pl-3 text-xs"
                  >
                    <div>
                      <p className="font-semibold text-slate-900">
                        {event.description || event.eventType}
                      </p>
                      <p className="text-slate-500">{event.eventType}</p>
                    </div>
                    <span className="inline-flex shrink-0 items-center gap-1 text-slate-500">
                      <Clock className="h-3 w-3" />
                      {formatDateTime(event.recordedAt)}
                    </span>
                  </li>
                ))}
              </ol>
            </section>
          )}
        </div>
      )}
    </div>
  );
}
