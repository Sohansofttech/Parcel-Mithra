import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowRight,
  CheckCircle2,
  ClipboardList,
  ExternalLink,
  KeyRound,
  LifeBuoy,
  Map,
  MapPin,
  Navigation,
  Package,
  Phone,
  Radio,
  RefreshCw,
  XCircle,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { BOOKING_STATUS, DRIVER_ROUTES } from '@/constants/appConstants';
import { integrationsConfig } from '@/services/integrations/integrationsConfig';
import { useDriverPortal } from '@/modules/driver/context/DriverPortalContext';
import { TripProgressStepper } from '@/modules/driver/components/TripProgressStepper';
import { ProofOfDeliveryForm } from '@/modules/driver/components/ProofOfDeliveryForm';
import {
  DriverApiErrorBanner,
  DriverLoadingState,
} from '@/modules/driver/components/DriverStateFeedback';
import {
  canCancelTrip,
  getPrimaryNextTransition,
} from '@/modules/driver/utils/tripStateMachine';
import * as driverJobService from '@/services/driver/driverJobService';
import { formatErrorMessage } from '@/utils/formatters';

const inrFormatter = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 2,
});

function formatStopQuery(stop) {
  if (stop?.latitude !== undefined && stop?.latitude !== null && stop?.longitude !== undefined && stop?.longitude !== null) {
    return `${stop.latitude},${stop.longitude}`;
  }
  return stop?.addressLine || 'Bengaluru, Karnataka';
}

function buildGoogleMapsUrl(stop) {
  const destination = formatStopQuery(stop);
  return `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(destination)}&travelmode=two-wheeler`;
}

function buildFullRouteGoogleMapsUrl(pickupStop, dropStop) {
  const origin = formatStopQuery(pickupStop);
  const destination = formatStopQuery(dropStop);
  return `https://www.google.com/maps/dir/?api=1&origin=${encodeURIComponent(origin)}&destination=${encodeURIComponent(destination)}&travelmode=two-wheeler`;
}

function buildEmbedRouteUrl(pickupStop, dropStop) {
  if (
    !integrationsConfig.isGoogleMapsConfigured ||
    pickupStop?.latitude == null ||
    pickupStop?.longitude == null ||
    dropStop?.latitude == null ||
    dropStop?.longitude == null
  ) {
    return null;
  }
  const params = new URLSearchParams({
    key: integrationsConfig.googleMapsApiKey,
    origin: `${pickupStop.latitude},${pickupStop.longitude}`,
    destination: `${dropStop.latitude},${dropStop.longitude}`,
    mode: 'driving',
  });
  return `https://www.google.com/maps/embed/v1/directions?${params.toString()}`;
}

export function DriverActiveTripPage() {
  const {
    isOffline,
    refreshProfile,
    setActiveTripId,
    gpsSyncStatus,
    lastGpsSyncedAt,
    gpsSyncError,
    lastKnownCoords,
    retryGpsSync,
  } = useDriverPortal();

  const [trip, setTrip] = useState(null);
  const [completedTrip, setCompletedTrip] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [transitioning, setTransitioning] = useState(false);
  const [actionError, setActionError] = useState(null);
  const [pickupCode, setPickupCode] = useState('');
  const [deliveryOtp, setDeliveryOtp] = useState('');
  const [deliveryOtpBusy, setDeliveryOtpBusy] = useState(false);
  const [deliveryOtpMsg, setDeliveryOtpMsg] = useState(null);
  const [deliveryOtpError, setDeliveryOtpError] = useState(null);
  const [showRoutePreview, setShowRoutePreview] = useState(false);

  const [showCancelForm, setShowCancelForm] = useState(false);
  const [cancelReason, setCancelReason] = useState('');
  const [cancelError, setCancelError] = useState(null);

  const loadActiveTrip = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const response = await driverJobService.getActiveTrip();
      const active = response.data || null;
      setTrip(active);
      setActiveTripId?.(active?.id || null);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, [setActiveTripId]);

  useEffect(() => {
    loadActiveTrip();
  }, [loadActiveTrip]);

  const handleAdvanceStatus = async (nextStatus) => {
    if (!trip) return;
    setActionError(null);

    if (nextStatus === BOOKING_STATUS.LOADING && !/^\d{4,6}$/.test(pickupCode.trim())) {
      setActionError('Enter the 4 to 6 digit Pickup Code from the sender before picking up.');
      return;
    }

    setTransitioning(true);
    try {
      const metadata = {
        ...(nextStatus === BOOKING_STATUS.LOADING ? { pickupCode: pickupCode.trim() } : {}),
        ...(lastKnownCoords
          ? {
              latitude: lastKnownCoords.latitude,
              longitude: lastKnownCoords.longitude,
            }
          : {}),
      };
      const response = await driverJobService.transitionTripStatus(
        trip.id,
        nextStatus,
        metadata
      );
      setTrip(response.data);
      setActiveTripId?.(response.data?.id || null);
      if (nextStatus === BOOKING_STATUS.LOADING) {
        setPickupCode('');
      }
    } catch (err) {
      setActionError(formatErrorMessage(err));
    } finally {
      setTransitioning(false);
    }
  };

  const handleSubmitPod = async (podPayload) => {
    if (!trip) return;
    const response = await driverJobService.submitProofOfDelivery(
      trip.id,
      podPayload
    );
    setCompletedTrip(response.data);
    setTrip(null);
    setActiveTripId?.(null);
    await refreshProfile();
  };

  const handleVerifyDeliveryOtp = async (event) => {
    event?.preventDefault();
    if (!trip) return;
    setDeliveryOtpError(null);
    setDeliveryOtpMsg(null);
    if (!/^\d{6}$/.test(deliveryOtp.trim())) {
      setDeliveryOtpError('Enter the 6-digit Delivery Completion OTP from the customer.');
      return;
    }
    setDeliveryOtpBusy(true);
    try {
      await driverJobService.verifyDeliveryOtp(trip.id, deliveryOtp.trim());
      setDeliveryOtpMsg('Delivery Completion OTP verified. You can now submit Proof of Delivery.');
      setDeliveryOtp('');
    } catch (err) {
      setDeliveryOtpError(formatErrorMessage(err));
    } finally {
      setDeliveryOtpBusy(false);
    }
  };

  const handleCancelSubmit = async (event) => {
    event.preventDefault();
    setCancelError(null);

    if (!cancelReason.trim()) {
      setCancelError('Please enter a reason before cancelling this trip.');
      return;
    }

    setTransitioning(true);
    setActionError(null);
    try {
      await driverJobService.transitionTripStatus(
        trip.id,
        BOOKING_STATUS.CANCELLED_BY_DRIVER,
        { reason: cancelReason.trim() }
      );
      setTrip(null);
      setActiveTripId?.(null);
      setShowCancelForm(false);
      setCancelReason('');
      await refreshProfile();
    } catch (err) {
      setActionError(formatErrorMessage(err));
    } finally {
      setTransitioning(false);
    }
  };

  if (loading) {
    return <DriverLoadingState label="Loading active trip…" />;
  }

  if (error) {
    return (
      <DriverApiErrorBanner
        error={error}
        title="Unable to load active trip"
        onRetry={loadActiveTrip}
      />
    );
  }

  if (!trip && completedTrip) {
    return (
      <div className="space-y-5">
        <div
          role="status"
          className="rounded-xl border border-emerald-200 bg-emerald-50 p-6 text-emerald-950 shadow-sm"
        >
          <div className="flex items-start gap-3">
            <CheckCircle2 className="mt-0.5 h-6 w-6 shrink-0 text-emerald-600" />
            <div className="space-y-2">
              <h2 className="font-display text-xl font-bold">
                Delivery Completed — {completedTrip.bookingNumber}
              </h2>
              <p className="text-sm text-emerald-900">
                Proof of Delivery ({completedTrip.pod?.handoverReference}) recorded and payout{' '}
                <strong>
                  {inrFormatter.format(completedTrip.driverPayoutInr || 0)}
                </strong>{' '}
                added to your ledger.
              </p>
              <div className="flex flex-wrap gap-3 pt-2">
                <Link to={DRIVER_ROUTES.requests}>
                  <Button size="sm">Find Next Job Offer</Button>
                </Link>
                <Link to={DRIVER_ROUTES.earnings}>
                  <Button size="sm" variant="outline">
                    View Earnings &amp; History
                  </Button>
                </Link>
              </div>
            </div>
          </div>
        </div>
      </div>
    );
  }

  if (!trip) {
    return (
      <EmptyState
        icon={Navigation}
        title="No active delivery in progress"
        description="Accept a Bengaluru two-wheeler delivery offer to start pickup, transit, and Proof of Delivery."
        action={
          <Link to={DRIVER_ROUTES.requests}>
            <Button>
              <ClipboardList className="h-4 w-4" />
              Browse Job Offers
            </Button>
          </Link>
        }
      />
    );
  }

  const nextTransition = getPrimaryNextTransition(
    trip.status,
    trip.allowedTransitions
  );
  const cancellable = canCancelTrip(trip.status, trip.allowedTransitions);
  const pickupStop = trip.stops?.find((s) => s.stopType === 'PICKUP') || trip.stops?.[0];
  const dropStop = trip.stops?.find((s) => s.stopType === 'DROP') || trip.stops?.[1];
  const embedRouteUrl = buildEmbedRouteUrl(pickupStop, dropStop);
  const formattedSyncTime = lastGpsSyncedAt
    ? new Date(lastGpsSyncedAt).toLocaleTimeString('en-IN', {
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit',
      })
    : null;

  return (
    <div className="space-y-6">
      {/* Trip Header */}
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="font-mono text-xs font-semibold text-slate-500">
                {trip.bookingNumber}
              </span>
              <StatusBadge tone="info">{trip.status}</StatusBadge>
              <StatusBadge tone="neutral">TWO_WHEELER</StatusBadge>
              <StatusBadge
                tone={
                  trip.paymentMethod === 'CASH_ON_DELIVERY'
                    ? 'warning'
                    : 'success'
                }
              >
                {trip.paymentMethod === 'CASH_ON_DELIVERY'
                  ? `Cash on Delivery · Collect ${inrFormatter.format(trip.collectCashInr || trip.estimatedFareInr || 0)}`
                  : 'Paid Online'}
              </StatusBadge>
            </div>
            <h2 className="mt-2 font-display text-2xl font-bold text-slate-900">
              Active Two-Wheeler Trip
            </h2>
            <p className="mt-1 flex flex-wrap items-center gap-2 text-xs text-slate-600">
              <Package className="h-3.5 w-3.5 text-slate-400" />
              <span>
                {trip.goodsDescription} ({trip.estimatedWeightKg} kg) ·{' '}
                {trip.estimatedDistanceKm} km
              </span>
            </p>
          </div>

          <div className="text-left sm:text-right">
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
              Driver Payout
            </p>
            <p className="font-display text-2xl font-bold text-emerald-700 tabular-nums">
              {inrFormatter.format(trip.driverPayoutInr || 0)}
            </p>
          </div>
        </div>

        {actionError && (
          <div
            role="alert"
            className="mt-4 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-700"
          >
            {actionError}
          </div>
        )}

        {/* Primary Action (only when backend allows non-POD forward step) */}
        {nextTransition && !nextTransition.requiresPod && (
          <div className="mt-5 space-y-3 border-t border-slate-100 pt-4">
            {nextTransition.nextStatus === BOOKING_STATUS.LOADING && (
              <div className="rounded-lg border border-brand-200 bg-brand-50/60 p-3.5">
                <label
                  htmlFor="trip-pickup-code"
                  className="block text-xs font-semibold text-brand-900"
                >
                  Sender Pickup Code (OTP)
                </label>
                <div className="mt-1.5 flex flex-wrap items-center gap-3">
                  <input
                    id="trip-pickup-code"
                    type="text"
                    inputMode="numeric"
                    maxLength={6}
                    value={pickupCode}
                    onChange={(e) => {
                      setPickupCode(e.target.value);
                      setActionError(null);
                    }}
                    placeholder="Enter 4-digit pickup OTP"
                    className="w-48 rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm font-mono tracking-widest text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
                  />
                  <span className="text-xs text-slate-600">
                    Ask the sender for their 4-digit verification OTP (max 5 attempts).
                  </span>
                </div>
              </div>
            )}

            <div className="flex flex-wrap items-center justify-between gap-3">
              <Button
                type="button"
                disabled={transitioning || isOffline}
                onClick={() => handleAdvanceStatus(nextTransition.nextStatus)}
              >
                {transitioning ? 'Updating Stage…' : nextTransition.label}
                <ArrowRight className="h-4 w-4" />
              </Button>

              <div className="flex flex-wrap items-center gap-2">
                <Link
                  to={`${DRIVER_ROUTES.support}?booking=${encodeURIComponent(trip.bookingNumber)}`}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                >
                  <LifeBuoy className="h-3.5 w-3.5 text-brand-600" />
                  Report Issue / Return
                </Link>

                {cancellable && !showCancelForm && (
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={transitioning || isOffline}
                    onClick={() => setShowCancelForm(true)}
                    className="border-rose-200 text-rose-700 hover:bg-rose-50"
                  >
                    <XCircle className="h-4 w-4" />
                    Cancel Trip
                  </Button>
                )}
              </div>
            </div>
          </div>
        )}

        {/* Cancel Trip Form (only if backend allowed CANCELLED_BY_DRIVER) */}
        {cancellable && showCancelForm && (
          <form
            onSubmit={handleCancelSubmit}
            className="mt-4 space-y-3 rounded-lg border border-rose-200 bg-rose-50 p-4"
          >
            <label
              htmlFor="cancel-trip-reason"
              className="block text-xs font-semibold text-rose-900"
            >
              Cancellation Reason (required)
            </label>
            <textarea
              id="cancel-trip-reason"
              rows={2}
              value={cancelReason}
              onChange={(e) => {
                setCancelReason(e.target.value);
                setCancelError(null);
              }}
              placeholder="Explain why this trip must be cancelled…"
              className="block w-full rounded-lg border border-rose-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-rose-500 focus:outline-none"
            />
            {cancelError && (
              <p role="alert" className="text-xs text-rose-700">
                {cancelError}
              </p>
            )}
            <div className="flex justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => {
                  setShowCancelForm(false);
                  setCancelError(null);
                }}
              >
                Keep Trip
              </Button>
              <Button
                type="submit"
                variant="secondary"
                size="sm"
                disabled={transitioning || isOffline}
              >
                Confirm Cancel Trip
              </Button>
            </div>
          </form>
        )}
      </section>

      {/* Two-Wheeler Navigation & Live GPS Sync Bar */}
      <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2 text-xs">
            <Radio
              className={`h-4 w-4 ${
                gpsSyncStatus === 'error' || gpsSyncStatus === 'offline_queued'
                  ? 'text-signal-600'
                  : 'text-emerald-600'
              }`}
            />
            <span className="font-semibold text-slate-900">Trip GPS Telemetry:</span>
            {gpsSyncStatus === 'synced' && formattedSyncTime ? (
              <StatusBadge tone="success">Synced · {formattedSyncTime}</StatusBadge>
            ) : gpsSyncStatus === 'offline_queued' ? (
              <StatusBadge tone="warning">Offline · Queued for retry</StatusBadge>
            ) : gpsSyncStatus === 'error' ? (
              <StatusBadge tone="danger">
                Sync failed{gpsSyncError ? ` (${gpsSyncError})` : ''}
              </StatusBadge>
            ) : gpsSyncStatus === 'syncing' ? (
              <StatusBadge tone="info">Syncing…</StatusBadge>
            ) : (
              <StatusBadge tone="neutral">Waiting for GPS fix</StatusBadge>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {gpsSyncStatus === 'error' && !isOffline && (
              <Button
                type="button"
                size="sm"
                variant="outline"
                onClick={() => retryGpsSync?.()}
              >
                <RefreshCw className="h-3.5 w-3.5" />
                Retry GPS Sync
              </Button>
            )}
            {pickupStop && dropStop && (
              <a
                href={buildFullRouteGoogleMapsUrl(pickupStop, dropStop)}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center gap-1.5 rounded-lg border border-brand-200 bg-brand-50 px-3 py-1.5 text-xs font-semibold text-brand-700 hover:bg-brand-100"
              >
                Two-Wheeler Route (Pickup → Drop)
                <ExternalLink className="h-3.5 w-3.5" />
              </a>
            )}
            {embedRouteUrl && (
              <Button
                type="button"
                size="sm"
                variant="outline"
                onClick={() => setShowRoutePreview((prev) => !prev)}
              >
                <Map className="h-3.5 w-3.5" />
                {showRoutePreview ? 'Hide Map Preview' : 'Show Map Preview'}
              </Button>
            )}
          </div>
        </div>

        {showRoutePreview && embedRouteUrl && (
          <div className="mt-4 space-y-2">
            <div className="overflow-hidden rounded-xl border border-slate-200">
              <iframe
                title="Two-wheeler route map preview"
                src={embedRouteUrl}
                className="h-64 w-full border-0"
                loading="lazy"
                referrerPolicy="no-referrer-when-downgrade"
              />
            </div>
            <p className="text-[11px] text-slate-500">
              Map preview uses Google Maps road routing; use &ldquo;Open in Google Maps&rdquo; for two-wheeler turn-by-turn navigation.
            </p>
          </div>
        )}
      </section>

      {/* Pickup & Drop Stops (Two-wheeler Google Maps directions link) */}
      <div className="grid gap-4 md:grid-cols-2">
        {[
          { title: 'Pickup Stop', stop: pickupStop, tone: 'text-emerald-600' },
          { title: 'Drop Stop', stop: dropStop, tone: 'text-brand-600' },
        ].map(({ title, stop, tone }) => (
          <section
            key={title}
            className="flex flex-col justify-between rounded-xl border border-slate-200 bg-white p-5 shadow-sm"
          >
            <div>
              <div className="flex items-center gap-2">
                <MapPin className={`h-4 w-4 ${tone}`} />
                <h3 className="font-display text-sm font-bold text-slate-900">
                  {title}
                </h3>
              </div>
              <p className="mt-2.5 text-sm font-medium text-slate-900">
                {stop?.addressLine || 'Stop address'}
              </p>
              {stop?.landmark && (
                <p className="mt-1 text-xs text-slate-500">
                  Landmark: {stop.landmark}
                </p>
              )}
              <p className="mt-2 text-xs text-slate-600">
                Contact: {stop?.contactName || 'Customer'}
              </p>
            </div>

            <div className="mt-4 flex flex-wrap items-center gap-2 border-t border-slate-100 pt-3">
              {stop?.contactPhone && (
                <a
                  href={`tel:${stop.contactPhone}`}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100"
                >
                  <Phone className="h-3.5 w-3.5" />
                  {stop.contactPhone}
                </a>
              )}
              <a
                href={buildGoogleMapsUrl(stop)}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center gap-1.5 rounded-lg border border-brand-200 bg-brand-50 px-3 py-1.5 text-xs font-semibold text-brand-700 hover:bg-brand-100"
              >
                Open in Google Maps
                <ExternalLink className="h-3.5 w-3.5" />
              </a>
            </div>
          </section>
        ))}
      </div>

      {nextTransition?.requiresPod && (
        <form
          onSubmit={handleVerifyDeliveryOtp}
          className="space-y-3 rounded-xl border border-blue-200 bg-blue-50/50 p-4 text-xs"
        >
          <div>
            <p className="flex items-center gap-1.5 font-semibold text-[#0B1F4B]">
              <KeyRound className="h-3.5 w-3.5 text-[#1E6BFF]" />
              Delivery Completion OTP (Drop-off Verification)
            </p>
            <p className="mt-0.5 text-slate-600">
              Enter the customer’s six-digit code before handing over the parcel.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <input
              type="text"
              inputMode="numeric"
              maxLength={6}
              aria-label="Delivery Completion OTP"
              placeholder="6-digit drop-off OTP"
              value={deliveryOtp}
              onChange={(event) => setDeliveryOtp(event.target.value.replace(/\D/g, '').slice(0, 6))}
              className="w-44 rounded-lg border border-slate-300 bg-white px-3 py-2 font-mono text-sm tracking-widest text-slate-900 focus:border-[#1E6BFF] focus:outline-none"
            />
            <Button type="submit" size="sm" variant="outline" disabled={deliveryOtpBusy || isOffline}>
              {deliveryOtpBusy ? 'Verifying…' : 'Verify Delivery OTP'}
            </Button>
          </div>
          {deliveryOtpMsg && <p role="status" className="font-medium text-emerald-700">{deliveryOtpMsg}</p>}
          {deliveryOtpError && <p role="alert" className="font-medium text-rose-700">{deliveryOtpError}</p>}
        </form>
      )}

      {/* Proof of Delivery Section when ready to complete */}
      {nextTransition?.requiresPod && (
        <ProofOfDeliveryForm
          defaultRecipientName={dropStop?.contactName || ''}
          paymentMethod={trip.paymentMethod}
          collectCashInr={trip.collectCashInr}
          isOffline={isOffline}
          onSubmitPod={handleSubmitPod}
        />
      )}

      {/* 6-Stage Trip Progress Stepper */}
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <h3 className="mb-4 font-display text-base font-bold text-slate-900">
          Trip Stage Timeline
        </h3>
        <TripProgressStepper
          currentStatus={trip.status}
          stageTimestamps={trip.stageTimestamps}
        />
      </section>
    </div>
  );
}
