import { useContext } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import {
  Bell,
  Bike,
  ClipboardList,
  FileCheck2,
  Home,
  LifeBuoy,
  LogOut,
  Navigation,
  User,
  Volume2,
  VolumeX,
  Wallet,
  X,
} from 'lucide-react';
import { BrandMark } from '@/components/common/BrandMark';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { DRIVER_AVAILABILITY, DRIVER_ROUTES, ROUTES } from '@/constants/appConstants';
import { AuthContext } from '@/context/AuthContext';
import {
  DriverPortalProvider,
  useDriverPortal,
} from '@/modules/driver/context/DriverPortalContext';
import { AvailabilityStatusBadge } from '@/modules/driver/components/DriverStatusBadges';
import {
  ConnectivityBanner,
  DriverTrackingNoticeBanner,
  LocationDeniedBanner,
} from '@/modules/driver/components/DriverStateFeedback';
import { cn } from '@/utils/formatters';

const SIDEBAR_NAV_ITEMS = [
  { to: DRIVER_ROUTES.dashboard, label: 'Dashboard', icon: Home, end: true },
  { to: DRIVER_ROUTES.onboarding, label: 'Onboarding', icon: FileCheck2 },
  { to: DRIVER_ROUTES.vehicle, label: 'My Vehicle', icon: Bike },
  { to: DRIVER_ROUTES.requests, label: 'Job Offers', icon: ClipboardList },
  { to: DRIVER_ROUTES.active, label: 'Active Trip', icon: Navigation },
  { to: DRIVER_ROUTES.earnings, label: 'Earnings', icon: Wallet },
  { to: DRIVER_ROUTES.profile, label: 'Profile', icon: User },
  { to: DRIVER_ROUTES.notifications, label: 'Alerts', icon: Bell },
  { to: DRIVER_ROUTES.support, label: 'Support', icon: LifeBuoy },
];

const MOBILE_TAB_ITEMS = [
  { to: DRIVER_ROUTES.dashboard, label: 'Home', icon: Home, end: true },
  { to: DRIVER_ROUTES.requests, label: 'Offers', icon: ClipboardList },
  { to: DRIVER_ROUTES.active, label: 'Active', icon: Navigation },
  { to: DRIVER_ROUTES.earnings, label: 'Earnings', icon: Wallet },
  { to: DRIVER_ROUTES.profile, label: 'Profile', icon: User },
];

const MOBILE_SECONDARY_ITEMS = [
  { to: DRIVER_ROUTES.onboarding, label: 'Onboarding', icon: FileCheck2 },
  { to: DRIVER_ROUTES.vehicle, label: 'My Vehicle', icon: Bike },
  { to: DRIVER_ROUTES.notifications, label: 'Alerts', icon: Bell },
  { to: DRIVER_ROUTES.support, label: 'Support', icon: LifeBuoy },
];

function DriverShellContent() {
  const navigate = useNavigate();
  const location = useLocation();
  const auth = useContext(AuthContext);
  const signOut = auth?.signOut;
  const user = auth?.user;
  const {
    profile,
    availabilityStatus,
    kycStatus,
    isOffline,
    locationPermission,
    isRequestingLocation,
    lastLocationAt,
    gpsSyncStatus,
    lastGpsSyncedAt,
    gpsSyncError,
    retryGpsSync,
    updatingAvailability,
    availableOffersCount,
    hasNewOfferAlert,
    soundAlertsEnabled,
    toggleSoundAlerts,
    dismissNewOfferAlert,
    toggleAvailability,
    requestLocationPermission,
  } = useDriverPortal();

  const handleSignOut = async () => {
    try {
      if (typeof signOut === 'function') {
        await signOut();
      }
      navigate(ROUTES.LOGIN, { replace: true });
    } catch {
      navigate(ROUTES.LOGIN, { replace: true });
    }
  };

  const isTrackingActive =
    availabilityStatus !== DRIVER_AVAILABILITY.OFFLINE &&
    locationPermission === 'granted';

  return (
    <div className="flex min-h-screen flex-col bg-slate-50 lg:flex-row">
      {/* Desktop Sidebar */}
      <aside className="hidden w-64 shrink-0 flex-col border-r border-slate-200 bg-white text-slate-800 lg:flex">
        <div className="px-5 py-4">
          <Link to={DRIVER_ROUTES.dashboard} className="inline-flex max-w-full overflow-hidden">
            <BrandMark size="sm" tone="dark" />
          </Link>
          <div className="mt-4 flex items-center gap-2">
            <StatusBadge tone="neutral">DRIVER</StatusBadge>
            <StatusBadge tone="info">Two-Wheeler</StatusBadge>
          </div>
        </div>

        <nav
          aria-label="Driver desktop navigation"
          className="flex flex-1 flex-col gap-1 px-3 py-2"
        >
          {SIDEBAR_NAV_ITEMS.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              className={({ isActive }) =>
                cn(
                  'inline-flex items-center gap-2.5 rounded-lg px-3 py-2 text-sm font-medium transition',
                  isActive
                    ? 'bg-brand-50 text-brand-700'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-brand-900'
                )
              }
            >
              {Icon && <Icon className="h-4 w-4" />}
              <span className="flex-1">{label}</span>
              {to === DRIVER_ROUTES.requests && availableOffersCount > 0 && (
                <span
                  aria-label={`${availableOffersCount} available job offers`}
                  className="inline-flex min-w-[20px] items-center justify-center rounded-full bg-emerald-600 px-1.5 py-0.5 text-[11px] font-bold text-white tabular-nums"
                >
                  {availableOffersCount}
                </span>
              )}
            </NavLink>
          ))}
        </nav>

        <div className="space-y-2 border-t border-slate-200 px-5 py-4 text-xs text-slate-500">
          {(user?.email || profile?.email) && (
            <p className="truncate font-medium text-slate-700" title={user?.email || profile?.email}>
              {user?.email || profile?.email}
            </p>
          )}
          <div className="flex items-center justify-start">
            <button
              type="button"
              onClick={handleSignOut}
              className="inline-flex items-center gap-1.5 font-semibold text-rose-700 hover:underline"
            >
              <LogOut className="h-3.5 w-3.5" />
              Sign out
            </button>
          </div>
          <p className="text-[11px] opacity-80">
            PARCEL MITHRA · {profile?.operatingCity || 'Bengaluru'}, India
          </p>
        </div>
      </aside>

      {/* Main Column */}
      <div className="flex min-w-0 flex-1 flex-col">
        {/* Sticky Top Bar (Mobile + Desktop) */}
        <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/95 backdrop-blur">
          <div className="flex items-center justify-between gap-3 px-4 py-3 sm:px-6 lg:py-4">
            <div className="flex min-w-0 items-center gap-3">
              <Link to={DRIVER_ROUTES.dashboard} className="inline-flex lg:hidden">
                <BrandMark size="sm" showWordmark={false} />
              </Link>
              <div className="min-w-0">
                <h1 className="truncate font-display text-base font-bold text-brand-900 sm:text-lg">
                  Driver Partner Portal
                </h1>
                <p className="hidden text-xs text-slate-500 sm:block">
                  Two-wheeler parcel operations · {profile?.operatingCity || 'Bengaluru'}
                </p>
              </div>
            </div>

            <div className="flex items-center gap-2">
              <AvailabilityStatusBadge
                status={availabilityStatus}
                kycStatus={kycStatus}
              />
              <button
                type="button"
                onClick={toggleSoundAlerts}
                aria-label={soundAlertsEnabled ? 'Mute offer alert sound' : 'Enable offer alert sound'}
                title={soundAlertsEnabled ? 'Offer alert chime enabled' : 'Offer alert chime muted'}
                className="inline-flex h-8 w-8 items-center justify-center rounded-lg border border-slate-200 bg-white text-slate-600 transition hover:bg-slate-50"
              >
                {soundAlertsEnabled ? (
                  <Volume2 className="h-4 w-4 text-brand-600" />
                ) : (
                  <VolumeX className="h-4 w-4 text-slate-400" />
                )}
              </button>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={handleSignOut}
                aria-label="Sign out"
                className="border-rose-200 text-rose-700 hover:bg-rose-50 lg:hidden"
              >
                <LogOut className="h-3.5 w-3.5" />
                <span>Sign out</span>
              </Button>
              <Link
                to={DRIVER_ROUTES.notifications}
                aria-label="Driver alerts"
                className="inline-flex h-8 w-8 items-center justify-center rounded-lg border border-slate-200 bg-white text-slate-600 transition hover:bg-slate-50 lg:hidden"
              >
                <Bell className="h-4 w-4" />
              </Link>
            </div>
          </div>

          {/* Mobile Secondary Links Strip */}
          <nav
            aria-label="Driver secondary navigation"
            className="flex gap-1.5 overflow-x-auto border-t border-slate-100 px-4 py-2 lg:hidden"
          >
            {MOBILE_SECONDARY_ITEMS.map(({ to, label, icon: Icon }) => (
              <NavLink
                key={to}
                to={to}
                className={({ isActive }) =>
                  cn(
                    'inline-flex shrink-0 items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-medium transition',
                    isActive
                      ? 'border-brand-600 bg-brand-50 text-brand-700'
                      : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                  )
                }
              >
                {Icon && <Icon className="h-3.5 w-3.5" />}
                <span>{label}</span>
              </NavLink>
            ))}
          </nav>
        </header>

        <main className="flex-1 space-y-4 p-4 pb-24 sm:p-6 lg:pb-6">
          <ConnectivityBanner isOffline={isOffline} />
          <LocationDeniedBanner
            permissionState={locationPermission}
            onRequestPermission={requestLocationPermission}
            isRequesting={isRequestingLocation}
            isDriverOnline={availabilityStatus === DRIVER_AVAILABILITY.ONLINE}
            isOffline={isOffline}
            updatingAvailability={updatingAvailability}
            onGoOffline={() =>
              toggleAvailability(DRIVER_AVAILABILITY.OFFLINE).catch(() => {})
            }
          />
          {availableOffersCount > 0 &&
            availabilityStatus === DRIVER_AVAILABILITY.ONLINE &&
            location.pathname !== DRIVER_ROUTES.requests && (
              <div
                role="status"
                aria-live="polite"
                className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-xs text-emerald-950"
              >
                <div className="flex items-center gap-2.5">
                  <span className="h-2.5 w-2.5 animate-pulse rounded-full bg-emerald-600" />
                  <span>
                    <strong>
                      {availableOffersCount}{' '}
                      {availableOffersCount === 1 ? 'delivery offer' : 'delivery offers'} available
                    </strong>{' '}
                    {hasNewOfferAlert ? '— new parcel request in your zone!' : 'for your two-wheeler.'}
                  </span>
                </div>
                <div className="flex items-center gap-2">
                  <Link
                    to={DRIVER_ROUTES.requests}
                    onClick={dismissNewOfferAlert}
                    className="rounded-lg bg-emerald-600 px-3 py-1.5 font-semibold text-white hover:bg-emerald-700"
                  >
                    View Offers →
                  </Link>
                  {hasNewOfferAlert && (
                    <button
                      type="button"
                      onClick={dismissNewOfferAlert}
                      aria-label="Dismiss offer alert"
                      className="rounded p-1 text-emerald-800 hover:bg-emerald-100"
                    >
                      <X className="h-3.5 w-3.5" />
                    </button>
                  )}
                </div>
              </div>
            )}
          <DriverTrackingNoticeBanner
            isTracking={isTrackingActive}
            isOffline={isOffline}
            lastLocationAt={lastLocationAt}
            gpsSyncStatus={gpsSyncStatus}
            lastGpsSyncedAt={lastGpsSyncedAt}
            gpsSyncError={gpsSyncError}
            onRetryGpsSync={retryGpsSync}
          />
          <Outlet />
        </main>

        <footer className="hidden border-t border-slate-200 bg-white px-6 py-3 text-xs text-slate-500 lg:block">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span>PARCEL MITHRA — Move Smarter. Deliver Better.</span>
            <span>Bengaluru, Karnataka, India</span>
          </div>
        </footer>
      </div>

      {/* Mobile Bottom Tab Bar */}
      <nav
        aria-label="Driver mobile navigation"
        className="fixed inset-x-0 bottom-0 z-30 grid grid-cols-5 border-t border-slate-200 bg-white/95 backdrop-blur lg:hidden"
      >
        {MOBILE_TAB_ITEMS.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            className={({ isActive }) =>
              cn(
                'relative flex flex-col items-center justify-center gap-1 py-2 text-[11px] font-medium transition',
                isActive ? 'text-brand-600' : 'text-slate-500 hover:text-brand-900'
              )
            }
          >
            {Icon && <Icon className="h-4 w-4" />}
            {to === DRIVER_ROUTES.requests && availableOffersCount > 0 && (
              <span className="absolute right-3 top-1 inline-flex min-w-[16px] items-center justify-center rounded-full bg-emerald-600 px-1 text-[10px] font-bold text-white tabular-nums">
                {availableOffersCount}
              </span>
            )}
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>
    </div>
  );
}

export function DriverLayout() {
  return (
    <DriverPortalProvider>
      <DriverShellContent />
    </DriverPortalProvider>
  );
}
