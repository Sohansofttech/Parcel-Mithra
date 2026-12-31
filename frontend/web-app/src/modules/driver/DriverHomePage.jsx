import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowRight,
  Bike,
  ClipboardList,
  FileCheck2,
  Navigation,
  ShieldCheck,
  Star,
  Wallet,
} from 'lucide-react';
import { DRIVER_ROUTES } from '@/constants/appConstants';
import { useDriverPortal } from '@/modules/driver/context/DriverPortalContext';
import { AvailabilityControlCard } from '@/modules/driver/components/AvailabilityControlCard';
import { ServiceAreaSelector } from '@/modules/driver/components/ServiceAreaSelector';
import { KycStatusBadge } from '@/modules/driver/components/DriverStatusBadges';
import {
  DriverApiErrorBanner,
  DriverLoadingState,
} from '@/modules/driver/components/DriverStateFeedback';
import * as driverEarningsService from '@/services/driver/driverEarningsService';
import * as driverJobService from '@/services/driver/driverJobService';

const inrFormatter = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 2,
});

export function DriverHomePage() {
  const {
    profile,
    availabilityStatus,
    serviceAreas,
    serviceRadiusKm,
    kycStatus,
    loading,
    error,
    isOffline,
    locationPermission,
    updatingAvailability,
    updatingServiceAreas,
    refreshProfile,
    toggleAvailability,
    updateServiceAreas,
  } = useDriverPortal();

  const [metrics, setMetrics] = useState({
    earningsInr: null,
    todayTripsCount: null,
    hasActiveTrip: false,
  });

  useEffect(() => {
    let active = true;

    async function loadDashboardMetrics() {
      const [earningsRes, historyRes, activeTripRes] = await Promise.allSettled([
        driverEarningsService.getEarningsSummary({ period: 'today' }),
        driverJobService.getTripHistory(),
        driverJobService.getActiveTrip(),
      ]);

      if (!active) return;

      const todayStr = new Date().toISOString().slice(0, 10);
      const historyItems =
        historyRes.status === 'fulfilled' && Array.isArray(historyRes.value?.data)
          ? historyRes.value.data
          : null;

      const todayTripsCount = historyItems
        ? historyItems.filter(
            (trip) =>
              typeof trip.completedAt === 'string' &&
              trip.completedAt.startsWith(todayStr)
          ).length
        : null;

      setMetrics({
        earningsInr:
          earningsRes.status === 'fulfilled'
            ? earningsRes.value?.data?.netEarningsInr ?? null
            : null,
        todayTripsCount,
        hasActiveTrip:
          activeTripRes.status === 'fulfilled' && Boolean(activeTripRes.value?.data),
      });
    }

    if (profile) {
      loadDashboardMetrics();
    }

    return () => {
      active = false;
    };
  }, [profile]);

  if (loading && !profile) {
    return <DriverLoadingState label="Loading driver dashboard…" />;
  }

  if (error && !profile) {
    if (error?.response?.status === 404) {
      return (
        <div className="rounded-xl border border-brand-200 bg-white p-6 shadow-sm">
          <h2 className="font-display text-lg font-bold text-slate-900">
            Complete Your Two-Wheeler Driver Setup
          </h2>
          <p className="mt-1.5 text-sm text-slate-600">
            Your driver profile has not been initialized yet. Complete the short rider
            registration form to start KYC onboarding.
          </p>
          <Link to={DRIVER_ROUTES.apply} className="mt-4 inline-flex">
            <span className="inline-flex items-center gap-2 rounded-lg bg-brand-600 px-4 py-2 text-sm font-semibold text-white hover:bg-brand-700">
              Register as Two-Wheeler Driver
              <ArrowRight className="h-4 w-4" />
            </span>
          </Link>
        </div>
      );
    }
    return (
      <DriverApiErrorBanner
        error={error}
        title="Unable to load driver dashboard"
        onRetry={refreshProfile}
      />
    );
  }

  return (
    <div className="space-y-6">
      {error && (
        <DriverApiErrorBanner
          error={error}
          title="Could not refresh driver profile"
          onRetry={refreshProfile}
        />
      )}

      {/* Summary Cards */}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between">
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
              KYC Review Status
            </p>
            <ShieldCheck className="h-4 w-4 text-brand-600" />
          </div>
          <div className="mt-3">
            <KycStatusBadge status={kycStatus} />
          </div>
          <p className="mt-2 text-xs text-slate-500">
            Licence: {profile?.licenseNumber || 'Not submitted'}
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between">
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
              Today&apos;s Trips
            </p>
            <Navigation className="h-4 w-4 text-brand-600" />
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {metrics.todayTripsCount !== null ? metrics.todayTripsCount : '—'}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {metrics.hasActiveTrip
              ? '1 active delivery currently assigned'
              : 'Two-wheeler trips completed today'}
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between">
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
              Verified Earnings
            </p>
            <Wallet className="h-4 w-4 text-brand-600" />
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {metrics.earningsInr !== null
              ? inrFormatter.format(metrics.earningsInr)
              : '—'}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            Synced from driver_earnings ledger
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between">
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
              Rating &amp; Trips
            </p>
            <Star className="h-4 w-4 text-signal-500" />
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {Number(profile?.ratingAvg ?? 0).toFixed(2)} ★
          </p>
          <p className="mt-1 text-xs text-slate-500 tabular-nums">
            {profile?.completedTripsCount ?? 0} total completed trips
          </p>
        </div>
      </div>

      {/* Duty Toggle */}
      <AvailabilityControlCard
        availabilityStatus={availabilityStatus}
        kycStatus={kycStatus}
        isOffline={isOffline}
        locationPermission={locationPermission}
        updating={updatingAvailability}
        onToggleAvailability={toggleAvailability}
      />

      {/* Service Areas */}
      <ServiceAreaSelector
        serviceAreas={serviceAreas}
        serviceRadiusKm={serviceRadiusKm}
        isOffline={isOffline}
        saving={updatingServiceAreas}
        onSaveServiceAreas={updateServiceAreas}
      />

      {/* Quick Actions */}
      <section className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        {[
          {
            to: DRIVER_ROUTES.requests,
            title: 'Job Offers',
            desc: 'Review nearby Bengaluru two-wheeler parcel offers.',
            icon: ClipboardList,
          },
          {
            to: DRIVER_ROUTES.active,
            title: 'Active Trip',
            desc: 'Track current pickup, transit, and handover stages.',
            icon: Navigation,
          },
          {
            to: DRIVER_ROUTES.onboarding,
            title: 'Onboarding & KYC',
            desc: 'Upload driving licence, ID, RC, and insurance files.',
            icon: FileCheck2,
          },
          {
            to: DRIVER_ROUTES.vehicle,
            title: 'My Two-Wheeler',
            desc: 'Verify scooter/motorcycle details and cargo capacity.',
            icon: Bike,
          },
        ].map(({ to, title, desc, icon: Icon }) => (
          <Link
            key={to}
            to={to}
            className="group flex items-start justify-between gap-3 rounded-xl border border-slate-200 bg-white p-4 transition hover:border-brand-300 hover:shadow-sm"
          >
            <div className="space-y-1">
              <div className="inline-flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-700">
                <Icon className="h-4 w-4" />
              </div>
              <h3 className="text-sm font-semibold text-slate-900 group-hover:text-brand-700">
                {title}
              </h3>
              <p className="text-xs text-slate-500">{desc}</p>
            </div>
            <ArrowRight className="mt-1 h-4 w-4 shrink-0 text-slate-400 transition group-hover:translate-x-0.5 group-hover:text-brand-600" />
          </Link>
        ))}
      </section>
    </div>
  );
}
