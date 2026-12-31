import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  CheckCircle2,
  ClipboardList,
  Navigation,
  Power,
  RefreshCw,
  ShieldAlert,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { EmptyState } from '@/components/feedback/EmptyState';
import {
  BOOKING_STATUS,
  DRIVER_AVAILABILITY,
  DRIVER_ROUTES,
  KYC_STATUS,
} from '@/constants/appConstants';
import { useDriverPortal } from '@/modules/driver/context/DriverPortalContext';
import { JobOfferCard } from '@/modules/driver/components/JobOfferCard';
import { DeclineOfferModal } from '@/modules/driver/components/DeclineOfferModal';
import {
  DriverApiErrorBanner,
  DriverLoadingState,
} from '@/modules/driver/components/DriverStateFeedback';
import * as driverJobService from '@/services/driver/driverJobService';
import { cn, formatErrorMessage } from '@/utils/formatters';

const FILTER_TABS = [
  { key: 'AVAILABLE', label: 'Available Offers' },
  { key: 'ACCEPTED', label: 'Accepted / Assigned' },
  { key: 'HISTORY', label: 'Expired / Declined' },
];

export function DriverRequestsPage() {
  const {
    profile,
    availabilityStatus,
    kycStatus,
    isOffline,
    lastOffersSyncedAt,
    refreshProfile,
    refreshAvailableOffers,
    dismissNewOfferAlert,
  } = useDriverPortal();

  const [offers, setOffers] = useState([]);
  const [activeTrip, setActiveTrip] = useState(null);
  const [activeTab, setActiveTab] = useState('AVAILABLE');
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState(null);

  const [acceptingId, setAcceptingId] = useState(null);
  const [decliningOffer, setDecliningOffer] = useState(null);
  const [decliningId, setDecliningId] = useState(null);
  const [actionError, setActionError] = useState(null);
  const [acceptedBanner, setAcceptedBanner] = useState(null);

  const loadRequests = useCallback(async ({ silent = false } = {}) => {
    if (silent) {
      setRefreshing(true);
    } else {
      setLoading(true);
      setError(null);
    }
    try {
      const [offersRes, activeRes] = await Promise.all([
        driverJobService.listJobOffers(),
        driverJobService.getActiveTrip(),
      ]);
      setOffers(Array.isArray(offersRes.data) ? offersRes.data : []);
      setActiveTrip(activeRes.data || null);
      dismissNewOfferAlert?.();
    } catch (err) {
      if (!silent) {
        setError(err);
      }
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [dismissNewOfferAlert]);

  useEffect(() => {
    loadRequests();
  }, [loadRequests]);

  useEffect(() => {
    if (!lastOffersSyncedAt) return;
    loadRequests({ silent: true });
  }, [lastOffersSyncedAt, loadRequests]);

  const handleOfferExpire = useCallback((offerId) => {
    setOffers((prev) =>
      prev.map((item) =>
        item.id === offerId && item.offerStatus === 'AVAILABLE'
          ? { ...item, offerStatus: 'EXPIRED', status: BOOKING_STATUS.EXPIRED }
          : item
      )
    );
    refreshAvailableOffers?.();
  }, [refreshAvailableOffers]);

  const handleAccept = async (offerId) => {
    setAcceptingId(offerId);
    setActionError(null);
    setAcceptedBanner(null);

    try {
      const response = await driverJobService.acceptJob(offerId);
      setActiveTrip(response.data);
      setOffers((prev) =>
        prev.map((item) =>
          item.id === offerId
            ? {
                ...item,
                offerStatus: 'ACCEPTED',
                status: BOOKING_STATUS.DRIVER_ASSIGNED,
              }
            : item
        )
      );
      await Promise.all([refreshProfile(), refreshAvailableOffers?.()]);
      setAcceptedBanner(
        `Accepted ${response.data?.bookingNumber || 'delivery offer'}. Proceed to Active Trip to start pickup.`
      );
    } catch (err) {
      setActionError(formatErrorMessage(err));
      await Promise.all([
        loadRequests({ silent: true }),
        refreshProfile(),
        refreshAvailableOffers?.(),
      ]);
    } finally {
      setAcceptingId(null);
    }
  };

  const handleConfirmDecline = async (offerId, reason) => {
    setDecliningId(offerId);
    setActionError(null);
    try {
      const response = await driverJobService.declineJob(offerId, reason);
      setOffers((prev) =>
        prev.map((item) =>
          item.id === offerId
            ? {
                ...item,
                offerStatus: 'DECLINED',
                declineReason: response.data?.declineReason || reason,
              }
            : item
        )
      );
      setDecliningOffer(null);
    } catch (err) {
      setActionError(formatErrorMessage(err));
    } finally {
      setDecliningId(null);
    }
  };

  const counts = useMemo(() => {
    const available = offers.filter((o) => o.offerStatus === 'AVAILABLE').length;
    const accepted = offers.filter((o) => o.offerStatus === 'ACCEPTED').length;
    const history = offers.filter(
      (o) => o.offerStatus === 'EXPIRED' || o.offerStatus === 'DECLINED'
    ).length;
    return { AVAILABLE: available, ACCEPTED: accepted, HISTORY: history };
  }, [offers]);

  const filteredOffers = useMemo(() => {
    if (activeTab === 'AVAILABLE') {
      return offers.filter((o) => o.offerStatus === 'AVAILABLE');
    }
    if (activeTab === 'ACCEPTED') {
      return offers.filter((o) => o.offerStatus === 'ACCEPTED');
    }
    return offers.filter(
      (o) => o.offerStatus === 'EXPIRED' || o.offerStatus === 'DECLINED'
    );
  }, [offers, activeTab]);

  if (loading && offers.length === 0) {
    return <DriverLoadingState label="Loading Bengaluru job offers…" />;
  }

  if (error && offers.length === 0) {
    return (
      <DriverApiErrorBanner
        error={error}
        title="Unable to load job offers"
        onRetry={loadRequests}
      />
    );
  }

  const hasActiveTrip =
    Boolean(activeTrip) || availabilityStatus === DRIVER_AVAILABILITY.ON_TRIP;

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="font-display text-2xl font-bold text-slate-900">
            Job Offers
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            Two-wheeler parcel delivery offers in your Bengaluru service zones.
          </p>
          {availabilityStatus === DRIVER_AVAILABILITY.ONLINE && !isOffline && (
            <p className="mt-1 flex items-center gap-1.5 text-xs font-medium text-emerald-700">
              <span className="h-2 w-2 animate-pulse rounded-full bg-emerald-600" />
              <span>
                Live offer feed active · Auto-refreshing every 10s
                {lastOffersSyncedAt
                  ? ` · Synced ${new Date(lastOffersSyncedAt).toLocaleTimeString('en-IN')}`
                  : ''}
              </span>
            </p>
          )}
        </div>

        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={() => loadRequests({ silent: false })}
          disabled={loading || refreshing}
        >
          <RefreshCw className={cn('h-3.5 w-3.5', (loading || refreshing) && 'animate-spin')} />
          Refresh Offers
        </Button>
      </div>

      {/* Explicit Status Banners */}
      {availabilityStatus === DRIVER_AVAILABILITY.OFFLINE && (
        <div
          role="status"
          className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-amber-200 bg-signal-50 px-4 py-3 text-xs text-amber-950"
        >
          <div className="flex items-center gap-2.5">
            <Power className="h-4 w-4 shrink-0 text-signal-600" />
            <span>
              <strong>Go Online to receive live delivery offers.</strong> You are currently OFFLINE, so Accept is disabled.
            </span>
          </div>
          <Link
            to={DRIVER_ROUTES.dashboard}
            className="font-semibold text-brand-700 hover:underline"
          >
            Duty Toggle →
          </Link>
        </div>
      )}

      {kycStatus !== KYC_STATUS.APPROVED && (
        <div
          role="status"
          className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-amber-200 bg-signal-50 px-4 py-3 text-xs text-amber-950"
        >
          <div className="flex items-center gap-2.5">
            <ShieldAlert className="h-4 w-4 shrink-0 text-signal-600" />
            <span>
              KYC approval by operations is required before accepting delivery offers ({kycStatus}).
            </span>
          </div>
          <Link
            to={DRIVER_ROUTES.onboarding}
            className="font-semibold text-brand-700 hover:underline"
          >
            View Onboarding →
          </Link>
        </div>
      )}

      {hasActiveTrip && (
        <div
          role="status"
          className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-brand-200 bg-brand-50 px-4 py-3 text-xs text-brand-900"
        >
          <div className="flex items-center gap-2.5">
            <Navigation className="h-4 w-4 shrink-0 text-brand-600" />
            <span>
              You already have an active trip in progress. Complete or cancel it before accepting a new offer.
            </span>
          </div>
          <Link
            to={DRIVER_ROUTES.active}
            className="font-semibold text-brand-700 hover:underline"
          >
            Open Active Trip →
          </Link>
        </div>
      )}

      {profile?.cashJobsBlocked && (
        <div
          role="status"
          className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-amber-200 bg-signal-50 px-4 py-3 text-xs text-amber-950"
        >
          <span>
            <strong>Cash-on-delivery orders paused:</strong> Your unpaid cash commission exceeds the platform limit. Visit Earnings to review your cash due balance.
          </span>
          <Link
            to={DRIVER_ROUTES.earnings}
            className="font-semibold text-brand-700 hover:underline"
          >
            View Cash Ledger →
          </Link>
        </div>
      )}

      {acceptedBanner && (
        <div
          role="status"
          className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-xs text-emerald-900"
        >
          <div className="flex items-center gap-2">
            <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
            <span className="font-medium">{acceptedBanner}</span>
          </div>
          <Link to={DRIVER_ROUTES.active}>
            <Button size="sm" variant="primary">
              Go to Active Trip
            </Button>
          </Link>
        </div>
      )}

      {actionError && (
        <div
          role="alert"
          className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-700"
        >
          {actionError}
        </div>
      )}

      {/* Filter Tabs */}
      <div className="flex flex-wrap gap-2 border-b border-slate-200 pb-3">
        {FILTER_TABS.map((tab) => {
          const active = activeTab === tab.key;
          return (
            <button
              key={tab.key}
              type="button"
              onClick={() => setActiveTab(tab.key)}
              className={cn(
                'rounded-lg px-3.5 py-2 text-xs font-semibold transition',
                active
                  ? 'bg-brand-600 text-white shadow-sm'
                  : 'border border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
              )}
            >
              {tab.label} ({counts[tab.key]})
            </button>
          );
        })}
      </div>

      {/* Offers List */}
      {filteredOffers.length === 0 ? (
        <EmptyState
          icon={ClipboardList}
          title={`No ${FILTER_TABS.find((t) => t.key === activeTab)?.label.toLowerCase()}`}
          description="Check back shortly or adjust your Bengaluru service zones on the dashboard."
        />
      ) : (
        <div className="grid gap-4 lg:grid-cols-2">
          {filteredOffers.map((offer) => (
            <JobOfferCard
              key={offer.id}
              offer={offer}
              availabilityStatus={availabilityStatus}
              kycStatus={kycStatus}
              isOffline={isOffline}
              hasActiveTrip={hasActiveTrip}
              cashJobsBlocked={Boolean(profile?.cashJobsBlocked)}
              accepting={acceptingId === offer.id}
              declining={decliningId === offer.id}
              onAccept={handleAccept}
              onDecline={setDecliningOffer}
              onExpire={handleOfferExpire}
            />
          ))}
        </div>
      )}

      <DeclineOfferModal
        offer={decliningOffer}
        submitting={Boolean(decliningId)}
        onCancel={() => setDecliningOffer(null)}
        onConfirm={handleConfirmDecline}
      />
    </div>
  );
}
