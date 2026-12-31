import { useState } from 'react';
import { Link } from 'react-router-dom';
import { Lock, Power, ShieldAlert } from 'lucide-react';
import { Button } from '@/components/common/Button';
import {
  DRIVER_AVAILABILITY,
  DRIVER_ROUTES,
  KYC_STATUS,
} from '@/constants/appConstants';
import { formatErrorMessage } from '@/utils/formatters';
import { AvailabilityStatusBadge } from './DriverStatusBadges';

export function AvailabilityControlCard({
  availabilityStatus,
  kycStatus,
  isOffline,
  locationPermission,
  updating = false,
  onToggleAvailability,
}) {
  const [actionError, setActionError] = useState(null);

  const isOnTrip = availabilityStatus === DRIVER_AVAILABILITY.ON_TRIP;
  const isOnline = availabilityStatus === DRIVER_AVAILABILITY.ONLINE;
  const isKycApproved = kycStatus === KYC_STATUS.APPROVED;
  const targetStatus = isOnline
    ? DRIVER_AVAILABILITY.OFFLINE
    : DRIVER_AVAILABILITY.ONLINE;

  const blockedGoingOnline = !isOnline && (!isKycApproved || isOffline);
  const disabled = updating || isOnTrip || isOffline || (!isOnline && !isKycApproved);

  const handleToggle = async () => {
    setActionError(null);
    try {
      await onToggleAvailability(targetStatus);
    } catch (err) {
      setActionError(formatErrorMessage(err));
    }
  };

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="space-y-1">
          <div className="flex items-center gap-2.5">
            <h2 className="font-display text-base font-bold text-slate-900">
              Duty Availability
            </h2>
            <AvailabilityStatusBadge
              status={availabilityStatus}
              kycStatus={kycStatus}
            />
          </div>
          <p className="text-sm text-slate-600">
            {isOnTrip
              ? 'You are currently on an active delivery. Complete or cancel your trip before going offline.'
              : isOnline
                ? 'You are visible for two-wheeler parcel dispatch across your selected Bengaluru zones.'
                : 'Go online when you are ready to receive nearby two-wheeler delivery offers.'}
          </p>
        </div>

        {isOnTrip ? (
          <Link to={DRIVER_ROUTES.active}>
            <Button variant="secondary" size="sm">
              <Lock className="h-4 w-4" />
              View Active Trip
            </Button>
          </Link>
        ) : (
          <Button
            type="button"
            variant={isOnline ? 'outline' : 'primary'}
            disabled={disabled}
            onClick={handleToggle}
          >
            <Power className="h-4 w-4" />
            {updating
              ? 'Updating…'
              : isOnline
                ? 'Go Offline'
                : 'Go Online'}
          </Button>
        )}
      </div>

      {!isKycApproved && !isOnTrip && (
        <div className="mt-4 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-amber-200 bg-signal-50 px-3.5 py-2.5 text-xs text-amber-950">
          <div className="flex items-center gap-2">
            <ShieldAlert className="h-4 w-4 shrink-0 text-signal-600" />
            <span>
              KYC approval by operations/admin is required before going ONLINE (current status: <strong>{kycStatus}</strong>).
            </span>
          </div>
          <Link
            to={DRIVER_ROUTES.onboarding}
            className="font-semibold text-brand-700 hover:underline"
          >
            Review Onboarding →
          </Link>
        </div>
      )}

      {isOffline && !blockedGoingOnline && (
        <p className="mt-3 text-xs text-slate-500">
          Reconnect to the internet to update your duty status.
        </p>
      )}

      {locationPermission === 'denied' && !isOnTrip && (
        <p className="mt-3 text-xs text-amber-700">
          Browser location permission is currently denied. Enable location access so dispatch can verify your live Bengaluru pickup zone.
        </p>
      )}

      {actionError && (
        <div
          role="alert"
          className="mt-3 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700"
        >
          {actionError}
        </div>
      )}
    </section>
  );
}
