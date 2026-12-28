import { AlertCircle, MapPinOff, Radio, RefreshCw, WifiOff } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { LoadingState } from '@/components/feedback/LoadingState';
import { cn, formatErrorMessage } from '@/utils/formatters';
import { SampleDataBanner } from './SampleDataBanner';

export function DriverLoadingState({ label = 'Loading driver workspace…' }) {
  return <LoadingState label={label} />;
}

export function DriverApiErrorBanner({
  error,
  title = 'Unable to load driver data',
  onRetry,
  retryLabel = 'Retry',
  className = '',
}) {
  if (!error) {
    return null;
  }

  return (
    <div
      role="alert"
      className={cn(
        'flex flex-wrap items-start justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-900',
        className
      )}
    >
      <div className="flex items-start gap-2.5">
        <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-600" />
        <div>
          <p className="font-semibold">{title}</p>
          <p className="mt-0.5 text-xs text-rose-700">
            {formatErrorMessage(error)}
          </p>
        </div>
      </div>
      {typeof onRetry === 'function' && (
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={onRetry}
          className="border-rose-300 bg-white text-rose-800 hover:bg-rose-100"
        >
          <RefreshCw className="h-3.5 w-3.5" />
          {retryLabel}
        </Button>
      )}
    </div>
  );
}

export function DriverOfflineBanner({ isOffline = true, className = '' }) {
  if (!isOffline) {
    return null;
  }

  return (
    <div
      role="status"
      aria-live="assertive"
      className={cn(
        'flex items-start gap-2.5 rounded-xl border border-slate-300 bg-slate-900 px-4 py-3 text-xs text-white',
        className
      )}
    >
      <WifiOff className="mt-0.5 h-4 w-4 shrink-0 text-signal-400" />
      <div>
        <p className="font-semibold">You are offline</p>
        <p className="mt-0.5 text-slate-300">
          Duty toggles, job actions, and Proof of Delivery submissions require an active internet connection.
        </p>
      </div>
    </div>
  );
}

export function DriverLocationDeniedBanner({
  permissionState = 'denied',
  onRequestPermission,
  isRequesting = false,
  className = '',
}) {
  if (permissionState !== 'denied' && permissionState !== 'unsupported') {
    return null;
  }

  const isUnsupported = permissionState === 'unsupported';

  return (
    <div
      role="alert"
      className={cn(
        'flex flex-wrap items-start justify-between gap-3 rounded-xl border border-amber-200 bg-signal-50 px-4 py-3 text-xs text-amber-950',
        className
      )}
    >
      <div className="flex items-start gap-2.5">
        <MapPinOff className="mt-0.5 h-4 w-4 shrink-0 text-signal-600" />
        <div>
          <p className="font-semibold">
            {isUnsupported
              ? 'Browser geolocation is unavailable'
              : 'Location permission denied'}
          </p>
          <p className="mt-0.5 text-amber-800">
            {isUnsupported
              ? 'This browser cannot share device GPS coordinates. Use a GPS-capable mobile or desktop browser for live dispatch.'
              : 'Allow browser location access in site settings so PARCEL MITHRA can verify your live Bengaluru pickup zone without estimating fake coordinates.'}
          </p>
        </div>
      </div>
      {!isUnsupported && typeof onRequestPermission === 'function' && (
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={onRequestPermission}
          disabled={isRequesting}
          className="border-amber-300 bg-white text-amber-900 hover:bg-amber-100"
        >
          {isRequesting ? 'Checking…' : 'Check Location Access'}
        </Button>
      )}
    </div>
  );
}

export function DriverStateFeedback({
  loading = false,
  loadingLabel,
  error = null,
  onRetry,
  isOffline = false,
  locationPermission = 'unknown',
  onRequestLocation,
  isRequestingLocation = false,
  isSampleData = false,
}) {
  return (
    <div className="space-y-3">
      <SampleDataBanner isSampleData={isSampleData} />
      <DriverOfflineBanner isOffline={isOffline} />
      <DriverLocationDeniedBanner
        permissionState={locationPermission}
        onRequestPermission={onRequestLocation}
        isRequesting={isRequestingLocation}
      />
      <DriverApiErrorBanner error={error} onRetry={onRetry} />
      {loading && <DriverLoadingState label={loadingLabel} />}
    </div>
  );
}

export function DriverTrackingNoticeBanner({
  isTracking = false,
  isOffline = false,
  lastLocationAt = null,
  className = '',
}) {
  if (!isTracking) {
    return null;
  }

  const formattedTime = lastLocationAt
    ? new Date(lastLocationAt).toLocaleTimeString('en-IN', {
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit',
      })
    : null;

  return (
    <div
      role="status"
      aria-live="polite"
      className={cn(
        'flex flex-wrap items-center justify-between gap-2 rounded-xl border px-4 py-2.5 text-xs',
        isOffline
          ? 'border-amber-300 bg-signal-50 text-amber-950'
          : 'border-emerald-200 bg-emerald-50 text-emerald-950',
        className
      )}
    >
      <div className="flex items-center gap-2">
        <Radio
          className={cn(
            'h-4 w-4 shrink-0',
            isOffline ? 'text-signal-600' : 'text-emerald-600'
          )}
        />
        <span>
          {isOffline ? (
            <>
              <strong>Tracking paused (offline)</strong> —{' '}
              {formattedTime
                ? `Last known GPS sync at ${formattedTime}. Reconnecting…`
                : 'Waiting for internet to reconnect…'}
            </>
          ) : (
            <>
              <strong>Tracking is on</strong> — Location sharing is active while on duty.
              {formattedTime
                ? ` Last GPS sync: ${formattedTime}.`
                : ' Waiting for device GPS fix…'}
            </>
          )}
        </span>
      </div>
    </div>
  );
}

export const ConnectivityBanner = DriverOfflineBanner;
export const LocationDeniedBanner = DriverLocationDeniedBanner;
