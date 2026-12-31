import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  Check,
  CheckCircle2,
  IndianRupee,
  MapPin,
  Package,
  Phone,
  ShieldAlert,
  X,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import {
  BOOKING_STATUS,
  DRIVER_AVAILABILITY,
  DRIVER_ROUTES,
} from '@/constants/appConstants';
import { useDriverPortal } from '@/modules/driver/context/DriverPortalContext';
import { OfferCountdownBadge } from '@/modules/driver/components/OfferCountdownBadge';
import { getOfferAcceptBlockReason } from '@/modules/driver/components/JobOfferCard';
import { DeclineOfferModal } from '@/modules/driver/components/DeclineOfferModal';
import {
  DriverApiErrorBanner,
  DriverLoadingState,
} from '@/modules/driver/components/DriverStateFeedback';
import * as driverJobService from '@/services/driver/driverJobService';
import { formatErrorMessage } from '@/utils/formatters';

const inrFormatter = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 2,
});

export function DriverJobDetailPage() {
  const { jobId } = useParams();
  const {
    profile,
    availabilityStatus,
    kycStatus,
    isOffline,
    refreshProfile,
    refreshAvailableOffers,
  } = useDriverPortal();

  const [offer, setOffer] = useState(null);
  const [hasActiveTrip, setHasActiveTrip] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [accepting, setAccepting] = useState(false);
  const [showDeclineModal, setShowDeclineModal] = useState(false);
  const [declining, setDeclining] = useState(false);
  const [actionError, setActionError] = useState(null);
  const [acceptedSuccess, setAcceptedSuccess] = useState(false);

  const loadJob = useCallback(async ({ silent = false } = {}) => {
    if (!silent) {
      setLoading(true);
      setError(null);
    }
    try {
      const [detailRes, activeRes] = await Promise.all([
        driverJobService.getJobDetails(jobId),
        driverJobService.getActiveTrip(),
      ]);
      setOffer(detailRes.data);
      setHasActiveTrip(Boolean(activeRes.data));
    } catch (err) {
      if (!silent) {
        setError(err);
      }
    } finally {
      if (!silent) {
        setLoading(false);
      }
    }
  }, [jobId]);

  useEffect(() => {
    loadJob();
  }, [loadJob]);

  const handleExpire = useCallback(() => {
    setOffer((prev) =>
      prev && prev.offerStatus === 'AVAILABLE'
        ? { ...prev, offerStatus: 'EXPIRED', status: BOOKING_STATUS.EXPIRED }
        : prev
    );
  }, []);

  const handleAccept = async () => {
    if (!offer) return;
    setAccepting(true);
    setActionError(null);
    try {
      await driverJobService.acceptJob(offer.id);
      setOffer((prev) => ({
        ...prev,
        offerStatus: 'ACCEPTED',
        status: BOOKING_STATUS.DRIVER_ASSIGNED,
      }));
      setHasActiveTrip(true);
      setAcceptedSuccess(true);
      await Promise.all([refreshProfile(), refreshAvailableOffers?.()]);
    } catch (err) {
      setActionError(formatErrorMessage(err));
      await Promise.all([
        loadJob({ silent: true }),
        refreshProfile(),
        refreshAvailableOffers?.(),
      ]);
    } finally {
      setAccepting(false);
    }
  };

  const handleConfirmDecline = async (offerId, reason) => {
    setDeclining(true);
    setActionError(null);
    try {
      const res = await driverJobService.declineJob(offerId, reason);
      setOffer((prev) => ({
        ...prev,
        offerStatus: 'DECLINED',
        declineReason: res.data?.declineReason || reason,
      }));
      setShowDeclineModal(false);
    } catch (err) {
      setActionError(formatErrorMessage(err));
    } finally {
      setDeclining(false);
    }
  };

  if (loading && !offer) {
    return <DriverLoadingState label="Loading job offer details…" />;
  }

  if (error || !offer) {
    return (
      <div className="space-y-4">
        <Link
          to={DRIVER_ROUTES.requests}
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-brand-700 hover:underline"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          Back to Job Offers
        </Link>
        <DriverApiErrorBanner
          error={error || new Error('Job offer unavailable.')}
          title="Unable to load job details"
          onRetry={loadJob}
        />
      </div>
    );
  }

  const isAvailable = offer.offerStatus === 'AVAILABLE';
  const isCod = offer.paymentMethod === 'CASH_ON_DELIVERY';
  const blockReason = getOfferAcceptBlockReason({
    offerStatus: offer.offerStatus,
    paymentMethod: offer.paymentMethod,
    availabilityStatus,
    kycStatus,
    isOffline,
    hasActiveTrip:
      hasActiveTrip || availabilityStatus === DRIVER_AVAILABILITY.ON_TRIP,
    cashJobsBlocked: Boolean(profile?.cashJobsBlocked),
  });

  const acceptDisabled = Boolean(blockReason) || accepting || declining;
  const declineDisabled = !isAvailable || isOffline || accepting || declining;
  const platformFeeInr = Math.max(
    0,
    Number(offer.estimatedFareInr || 0) - Number(offer.estimatedPayoutInr || 0)
  );

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Link
          to={DRIVER_ROUTES.requests}
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-brand-700 hover:underline"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          Back to Job Offers
        </Link>
      </div>

      {/* Header Card */}
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="font-mono text-xs font-semibold text-slate-500">
                {offer.bookingNumber}
              </span>
              <StatusBadge tone="info">{offer.offerStatus}</StatusBadge>
              <StatusBadge tone="neutral">TWO_WHEELER</StatusBadge>
              <StatusBadge tone={isCod ? 'warning' : 'success'}>
                {isCod
                  ? `Cash on Delivery · Collect ${inrFormatter.format(offer.collectCashInr || offer.estimatedFareInr || 0)}`
                  : 'Paid Online'}
              </StatusBadge>
            </div>
            <h2 className="mt-2 font-display text-2xl font-bold text-slate-900">
              {offer.pickupArea} → {offer.dropArea}
            </h2>
            <p className="mt-1 text-xs text-slate-500">
              {offer.estimatedDistanceKm} km · Est. {offer.estimatedDurationMin} mins · {offer.city}
            </p>
          </div>

          <OfferCountdownBadge
            expiresAt={offer.expiresAt}
            offerStatus={offer.offerStatus}
            onExpire={handleExpire}
          />
        </div>

        {acceptedSuccess && (
          <div
            role="status"
            className="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-emerald-200 bg-emerald-50 px-4 py-3 text-xs text-emerald-900"
          >
            <div className="flex items-center gap-2">
              <CheckCircle2 className="h-4 w-4 text-emerald-600" />
              <span className="font-medium">
                Job accepted! Navigate to Active Trip to begin pickup.
              </span>
            </div>
            <Link to={DRIVER_ROUTES.active}>
              <Button size="sm">Open Active Trip</Button>
            </Link>
          </div>
        )}

        {actionError && (
          <div
            role="alert"
            className="mt-4 rounded-lg border border-rose-200 bg-rose-50 px-4 py-2.5 text-xs text-rose-700"
          >
            {actionError}
          </div>
        )}

        {blockReason && !acceptedSuccess && (
          <div className="mt-4 flex items-center gap-2 rounded-lg border border-amber-200 bg-signal-50 px-4 py-2.5 text-xs text-amber-950">
            <ShieldAlert className="h-4 w-4 shrink-0 text-signal-600" />
            <span>{blockReason}</span>
          </div>
        )}

        <div className="mt-5 flex flex-wrap justify-end gap-2 border-t border-slate-100 pt-4">
          <Button
            type="button"
            variant="outline"
            disabled={declineDisabled}
            onClick={() => setShowDeclineModal(true)}
          >
            <X className="h-4 w-4" />
            Decline Offer
          </Button>
          <Button
            type="button"
            variant="primary"
            disabled={acceptDisabled}
            onClick={handleAccept}
          >
            <Check className="h-4 w-4" />
            {accepting ? 'Accepting…' : 'Accept Job'}
          </Button>
        </div>
      </section>

      {/* Pickup & Drop Stops (No fake live tracking) */}
      <div className="grid gap-4 md:grid-cols-2">
        {[
          { label: 'Pickup Stop', stop: offer.pickupStop, accent: 'text-emerald-600' },
          { label: 'Drop Stop', stop: offer.dropStop, accent: 'text-brand-600' },
        ].map(({ label, stop, accent }) => (
          <section
            key={label}
            className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm"
          >
            <div className="flex items-center gap-2">
              <MapPin className={`h-4 w-4 ${accent}`} />
              <h3 className="font-display text-sm font-bold text-slate-900">
                {label}
              </h3>
            </div>
            <p className="mt-3 text-sm font-medium text-slate-900">
              {stop?.addressLine || 'Address provided upon assignment'}
            </p>
            {stop?.landmark && (
              <p className="mt-1 text-xs text-slate-500">
                Landmark: {stop.landmark}
              </p>
            )}
            <div className="mt-3 flex flex-wrap items-center gap-3 border-t border-slate-100 pt-3 text-xs text-slate-600">
              <span>Contact: {stop?.contactName || 'Customer'}</span>
              {stop?.contactPhone && (
                <span className="inline-flex items-center gap-1 font-mono">
                  <Phone className="h-3 w-3" />
                  {stop.contactPhone}
                </span>
              )}
            </div>
          </section>
        ))}
      </div>

      {/* Parcel Info & Payout Breakdown */}
      <div className="grid gap-4 md:grid-cols-2">
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center gap-2">
            <Package className="h-4 w-4 text-brand-600" />
            <h3 className="font-display text-sm font-bold text-slate-900">
              Parcel &amp; Handling
            </h3>
          </div>
          <dl className="mt-3 space-y-2 text-xs">
            <div className="flex justify-between gap-2">
              <dt className="text-slate-500">Goods Type</dt>
              <dd className="font-medium text-slate-900">
                {offer.goodsDescription}
              </dd>
            </div>
            <div className="flex justify-between gap-2">
              <dt className="text-slate-500">Declared Weight</dt>
              <dd className="font-semibold text-slate-900 tabular-nums">
                {offer.estimatedWeightKg} kg
              </dd>
            </div>
            <div className="flex justify-between gap-2">
              <dt className="text-slate-500">Handling Instructions</dt>
              <dd className="text-right text-slate-700">
                {offer.specialInstructions || 'Standard parcel care'}
              </dd>
            </div>
          </dl>
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center gap-2">
            <IndianRupee className="h-4 w-4 text-brand-600" />
            <h3 className="font-display text-sm font-bold text-slate-900">
              Estimated Payout Breakdown
            </h3>
          </div>
          <dl className="mt-3 space-y-2 text-xs">
            <div className="flex justify-between gap-2">
              <dt className="text-slate-500">Gross Customer Fare</dt>
              <dd className="font-medium text-slate-900 tabular-nums">
                {inrFormatter.format(offer.estimatedFareInr || 0)}
              </dd>
            </div>
            <div className="flex justify-between gap-2">
              <dt className="text-slate-500">Platform Commission</dt>
              <dd className="font-medium text-rose-700 tabular-nums">
                -{inrFormatter.format(platformFeeInr)}
              </dd>
            </div>
            <div className="flex justify-between gap-2 border-t border-slate-100 pt-2 text-sm">
              <dt className="font-semibold text-slate-900">Estimated Driver Payout</dt>
              <dd className="font-display font-bold text-emerald-700 tabular-nums">
                {inrFormatter.format(offer.estimatedPayoutInr || 0)}
              </dd>
            </div>
          </dl>
        </section>
      </div>

      <DeclineOfferModal
        offer={showDeclineModal ? offer : null}
        submitting={declining}
        onCancel={() => setShowDeclineModal(false)}
        onConfirm={handleConfirmDecline}
      />
    </div>
  );
}
