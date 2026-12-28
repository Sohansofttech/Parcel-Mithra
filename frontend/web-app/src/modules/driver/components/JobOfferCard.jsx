import { Link } from 'react-router-dom';
import {
  ArrowRight,
  Check,
  MapPin,
  Package,
  Timer,
  X,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import {
  DRIVER_AVAILABILITY,
  DRIVER_ROUTES,
  KYC_STATUS,
} from '@/constants/appConstants';
import { OfferCountdownBadge } from './OfferCountdownBadge';

const inrFormatter = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 2,
});

const OFFER_STATUS_TONE = {
  AVAILABLE: 'info',
  ACCEPTED: 'success',
  DECLINED: 'neutral',
  EXPIRED: 'danger',
};

export function getOfferAcceptBlockReason({
  offerStatus,
  paymentMethod,
  availabilityStatus,
  kycStatus,
  isOffline,
  hasActiveTrip,
  cashJobsBlocked = false,
}) {
  if (isOffline) {
    return 'You are offline. Reconnect to respond to job offers.';
  }
  if (offerStatus === 'EXPIRED') {
    return 'This offer has expired and can no longer be accepted.';
  }
  if (offerStatus === 'DECLINED') {
    return 'You declined this offer.';
  }
  if (offerStatus === 'ACCEPTED') {
    return 'This offer has already been accepted.';
  }
  if (kycStatus !== KYC_STATUS.APPROVED) {
    return 'KYC approval is required before accepting delivery offers.';
  }
  if (availabilityStatus === DRIVER_AVAILABILITY.ON_TRIP || hasActiveTrip) {
    return 'Finish or cancel your active trip before accepting a new job.';
  }
  if (availabilityStatus === DRIVER_AVAILABILITY.OFFLINE) {
    return 'Go ONLINE to accept delivery offers.';
  }
  if (paymentMethod === 'CASH_ON_DELIVERY' && cashJobsBlocked) {
    return 'Cash-on-delivery jobs are paused until your unpaid cash commission is settled.';
  }
  return null;
}

export function JobOfferCard({
  offer,
  availabilityStatus,
  kycStatus,
  isOffline = false,
  hasActiveTrip = false,
  cashJobsBlocked = false,
  accepting = false,
  declining = false,
  onAccept,
  onDecline,
  onExpire,
}) {
  const isAvailable = offer.offerStatus === 'AVAILABLE';
  const isCod = offer.paymentMethod === 'CASH_ON_DELIVERY';
  const blockReason = getOfferAcceptBlockReason({
    offerStatus: offer.offerStatus,
    paymentMethod: offer.paymentMethod,
    availabilityStatus,
    kycStatus,
    isOffline,
    hasActiveTrip,
    cashJobsBlocked,
  });

  const acceptDisabled = Boolean(blockReason) || accepting || declining;
  const declineDisabled = !isAvailable || isOffline || accepting || declining;
  const detailPath = DRIVER_ROUTES.jobDetail.replace(':jobId', offer.id);
  const weightOverTwoWheelerLimit = Number(offer.estimatedWeightKg) > 50;

  return (
    <article className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-300">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="space-y-1">
          <div className="flex flex-wrap items-center gap-2">
            <span className="font-mono text-xs font-semibold text-slate-600">
              {offer.bookingNumber}
            </span>
            <StatusBadge tone={OFFER_STATUS_TONE[offer.offerStatus] || 'neutral'}>
              {offer.offerStatus}
            </StatusBadge>
            <StatusBadge tone="neutral">TWO_WHEELER</StatusBadge>
            <StatusBadge tone={isCod ? 'warning' : 'success'}>
              {isCod
                ? `COD · Collect ${inrFormatter.format(offer.collectCashInr || offer.estimatedFareInr || 0)}`
                : 'Paid Online'}
            </StatusBadge>
          </div>
          <p className="font-display text-lg font-bold text-slate-900 tabular-nums">
            {inrFormatter.format(offer.estimatedPayoutInr || 0)}
            <span className="ml-1.5 text-xs font-normal text-slate-500">
              est. driver payout
            </span>
          </p>
        </div>

        <OfferCountdownBadge
          expiresAt={offer.expiresAt}
          offerStatus={offer.offerStatus}
          onExpire={() => onExpire?.(offer.id)}
        />
      </div>

      {/* Route stops (no fake coordinates or fake map) */}
      <div className="mt-4 grid gap-3 rounded-lg border border-slate-100 bg-slate-50 p-3.5 sm:grid-cols-2">
        <div className="flex items-start gap-2">
          <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
          <div className="min-w-0">
            <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">
              Pickup
            </p>
            <p className="truncate text-sm font-medium text-slate-900">
              {offer.pickupArea}
            </p>
          </div>
        </div>
        <div className="flex items-start gap-2">
          <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-brand-600" />
          <div className="min-w-0">
            <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">
              Drop
            </p>
            <p className="truncate text-sm font-medium text-slate-900">
              {offer.dropArea}
            </p>
          </div>
        </div>
      </div>

      {/* Metrics & Goods */}
      <div className="mt-4 flex flex-wrap items-center gap-x-5 gap-y-2 text-xs text-slate-600">
        <span className="inline-flex items-center gap-1.5 tabular-nums">
          <Timer className="h-3.5 w-3.5 text-slate-400" />
          {offer.estimatedDistanceKm} km · ~{offer.estimatedDurationMin} min
        </span>
        <span className="inline-flex items-center gap-1.5">
          <Package className="h-3.5 w-3.5 text-slate-400" />
          {offer.goodsDescription} ({offer.estimatedWeightKg} kg)
        </span>
      </div>

      {weightOverTwoWheelerLimit && (
        <p className="mt-2 text-xs font-medium text-rose-600">
          Warning: Declared parcel weight exceeds 50 kg two-wheeler capacity.
        </p>
      )}

      {blockReason && (
        <p className="mt-3 rounded-lg bg-slate-100 px-3 py-2 text-xs text-slate-600">
          {blockReason}
        </p>
      )}

      <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-3.5">
        <Link
          to={detailPath}
          className="inline-flex items-center gap-1 text-xs font-semibold text-brand-700 hover:underline"
        >
          View Job Details
          <ArrowRight className="h-3.5 w-3.5" />
        </Link>

        <div className="flex flex-wrap items-center gap-2">
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={declineDisabled}
            onClick={() => onDecline?.(offer)}
          >
            <X className="h-3.5 w-3.5" />
            Decline
          </Button>
          <Button
            type="button"
            variant="primary"
            size="sm"
            disabled={acceptDisabled}
            onClick={() => onAccept?.(offer.id)}
          >
            <Check className="h-3.5 w-3.5" />
            {accepting ? 'Accepting…' : 'Accept Job'}
          </Button>
        </div>
      </div>
    </article>
  );
}
