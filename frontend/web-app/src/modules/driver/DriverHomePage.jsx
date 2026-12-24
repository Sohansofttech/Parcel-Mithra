import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { FileCheck2, Navigation, Power, ShieldCheck, Star, Truck, UserCheck } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { driverService } from '@/services/api/driverService';
import { DRIVER_AVAILABILITY, KYC_STATUS, ROUTES } from '@/constants/appConstants';

const KYC_TONE = {
  [KYC_STATUS.APPROVED]: 'success',
  [KYC_STATUS.PENDING]: 'warning',
  [KYC_STATUS.REJECTED]: 'danger',
  [KYC_STATUS.NOT_SUBMITTED]: 'neutral',
};

const AVAILABILITY_TONE = {
  [DRIVER_AVAILABILITY.ONLINE]: 'success',
  [DRIVER_AVAILABILITY.ON_TRIP]: 'info',
  [DRIVER_AVAILABILITY.OFFLINE]: 'neutral',
};

export function DriverHomePage() {
  const [driver, setDriver] = useState(null);
  const [docs, setDocs] = useState([]);
  const [isDemo, setIsDemo] = useState(false);
  const [loading, setLoading] = useState(true);
  const [toggling, setToggling] = useState(false);
  const [error, setError] = useState('');

  const loadDriver = async () => {
    setLoading(true);
    setError('');
    try {
      const [profileRes, docsRes] = await Promise.all([
        driverService.getProfile(),
        driverService.getDocuments(),
      ]);
      setDriver(profileRes.data);
      setDocs(docsRes.data || []);
      setIsDemo(Boolean(profileRes.isDemo || docsRes.isDemo));
    } catch (err) {
      setError(err.message || 'Unable to load driver dashboard.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadDriver();
  }, []);

  const handleToggleAvailability = async (nextStatus) => {
    if (!driver || toggling) return;
    setToggling(true);
    setError('');
    try {
      const res = await driverService.updateAvailability(nextStatus);
      setDriver(res.data);
      setIsDemo(res.isDemo);
    } catch (err) {
      setError(err.message || 'Could not update availability status.');
    } finally {
      setToggling(false);
    }
  };

  if (loading) return <LoadingState label="Loading driver partner dashboard…" />;

  if (error && !driver) {
    return (
      <div className="rounded-xl border border-rose-200 bg-rose-50 p-6 text-sm text-rose-800">
        <p className="font-semibold">Unable to load driver workspace</p>
        <p className="mt-1">{error}</p>
        <Button size="sm" variant="outline" onClick={loadDriver} className="mt-4">
          Retry
        </Button>
      </div>
    );
  }

  const isOnline = driver?.availabilityStatus === DRIVER_AVAILABILITY.ONLINE;
  const approvedDocs = docs.filter((d) => d.status === KYC_STATUS.APPROVED).length;

  return (
    <div className="space-y-6">
      {isDemo && <DemoDataBanner endpoint="GET /api/v1/drivers/me" />}

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          {error}
        </div>
      )}

      {/* Duty Status & Quick Actions */}
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-slate-200 bg-white p-6">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h2 className="font-display text-xl font-bold text-slate-900">
              {driver?.fullName || 'Driver Partner'}
            </h2>
            <StatusBadge tone={AVAILABILITY_TONE[driver?.availabilityStatus] || 'neutral'}>
              {driver?.availabilityStatus || DRIVER_AVAILABILITY.OFFLINE}
            </StatusBadge>
            <StatusBadge tone={KYC_TONE[driver?.kycStatus] || 'neutral'}>
              KYC: {driver?.kycStatus || KYC_STATUS.NOT_SUBMITTED}
            </StatusBadge>
          </div>
          <p className="mt-1 text-sm text-slate-500">
            License: {driver?.licenseNumber || 'Not submitted'} · {driver?.operatingCity || 'Bengaluru'}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <Button
            size="sm"
            variant={isOnline ? 'outline' : 'primary'}
            disabled={toggling}
            onClick={() =>
              handleToggleAvailability(
                isOnline ? DRIVER_AVAILABILITY.OFFLINE : DRIVER_AVAILABILITY.ONLINE
              )
            }
          >
            <Power className="h-4 w-4" />
            {toggling
              ? 'Updating…'
              : isOnline
                ? 'Go Offline'
                : 'Go Online'}
          </Button>
          <Link to={ROUTES.DRIVER_PROFILE}>
            <Button variant="outline" size="sm">
              <UserCheck className="h-4 w-4" />
              Profile &amp; KYC
            </Button>
          </Link>
          <Link to={ROUTES.DRIVER_VEHICLE}>
            <Button variant="outline" size="sm">
              <Truck className="h-4 w-4" />
              My Vehicle
            </Button>
          </Link>
        </div>
      </div>

      {/* KPI Cards */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Duty Status</p>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900">
            {driver?.availabilityStatus || 'OFFLINE'}
          </p>
          <p className="mt-1 text-xs text-slate-500">PUT /api/v1/drivers/availability</p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-medium uppercase tracking-wide text-slate-500">KYC Verification</p>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900">
            {driver?.kycStatus || 'NOT_SUBMITTED'}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {approvedDocs}/{docs.length} documents approved
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Completed Trips</p>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {driver?.completedTripsCount ?? 0}
          </p>
          <p className="mt-1 text-xs text-slate-500">Bengaluru urban deliveries</p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Partner Rating</p>
          <p className="mt-2 flex items-center gap-1.5 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {Number(driver?.ratingAvg ?? 0).toFixed(2)}
            <Star className="h-5 w-5 fill-amber-400 text-amber-400" />
          </p>
          <p className="mt-1 text-xs text-slate-500">Customer feedback average</p>
        </div>
      </div>

      {/* Onboarding & Compliance Checklist */}
      <div className="grid gap-6 lg:grid-cols-2">
        <section className="rounded-xl border border-slate-200 bg-white p-5">
          <div className="flex items-center justify-between">
            <h3 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
              <FileCheck2 className="h-5 w-5 text-brand-600" />
              Document Verification Status
            </h3>
            <Link to={ROUTES.DRIVER_PROFILE} className="text-xs font-semibold text-brand-600 hover:underline">
              Upload docs →
            </Link>
          </div>
          <ul className="mt-4 space-y-2.5">
            {docs.map((doc) => (
              <li
                key={doc.type}
                className="flex items-center justify-between gap-3 rounded-lg border border-slate-200 px-3.5 py-2.5"
              >
                <div>
                  <p className="text-sm font-medium text-slate-900">{doc.label}</p>
                  <p className="text-xs text-slate-500">{doc.fileName || 'No file uploaded yet'}</p>
                </div>
                <StatusBadge tone={KYC_TONE[doc.status] || 'neutral'}>
                  {doc.status}
                </StatusBadge>
              </li>
            ))}
          </ul>
        </section>

        <section className="flex flex-col justify-between rounded-xl border border-slate-200 bg-white p-5">
          <div>
            <h3 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
              <ShieldCheck className="h-5 w-5 text-brand-600" />
              Partner Onboarding
            </h3>
            <p className="mt-2 text-sm text-slate-600">
              Complete your personal details, commercial driving license information, and KYC uploads to receive Bengaluru dispatch requests.
            </p>
          </div>
          <div className="mt-5 flex flex-wrap gap-2.5">
            <Link to={ROUTES.DRIVER_ONBOARDING}>
              <Button size="sm">
                <Navigation className="h-4 w-4" />
                {driver?.onboardingCompleted ? 'Review Onboarding Form' : 'Start Onboarding'}
              </Button>
            </Link>
            <Link to="/driver/requests">
              <Button variant="outline" size="sm">
                View Trip Requests
              </Button>
            </Link>
          </div>
        </section>
      </div>
    </div>
  );
}
