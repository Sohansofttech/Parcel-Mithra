import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Building2, MapPin, PackagePlus, Phone, Truck, User } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { customerService } from '@/services/api/customerService';
import { ROUTES } from '@/constants/appConstants';

export function CustomerHomePage() {
  const [profile, setProfile] = useState(null);
  const [addresses, setAddresses] = useState([]);
  const [isDemo, setIsDemo] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadDashboard = async () => {
    setLoading(true);
    setError('');
    try {
      const [profileRes, addressesRes] = await Promise.all([
        customerService.getProfile(),
        customerService.getSavedAddresses(),
      ]);
      setProfile(profileRes.data);
      setAddresses(addressesRes.data || []);
      setIsDemo(Boolean(profileRes.isDemo || addressesRes.isDemo));
    } catch (err) {
      setError(err.message || 'Unable to load customer dashboard.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadDashboard();
  }, []);

  if (loading) {
    return <LoadingState label="Loading customer dashboard…" />;
  }

  if (error) {
    return (
      <div className="rounded-xl border border-rose-200 bg-rose-50 p-6 text-sm text-rose-800">
        <p className="font-semibold">Could not load customer workspace</p>
        <p className="mt-1">{error}</p>
        <Button size="sm" variant="outline" onClick={loadDashboard} className="mt-4">
          Retry
        </Button>
      </div>
    );
  }

  const defaultAddress = addresses.find((a) => a.isDefault) || addresses[0];

  return (
    <div className="space-y-6">
      {isDemo && <DemoDataBanner endpoint="GET /api/v1/customers/me" />}

      <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-slate-200 bg-white p-6">
        <div>
          <div className="flex items-center gap-2.5">
            <h2 className="font-display text-xl font-bold text-slate-900">
              Welcome, {profile?.fullName || 'Customer'}
            </h2>
            <StatusBadge tone="success">{profile?.accountStatus || 'ACTIVE'}</StatusBadge>
          </div>
          <p className="mt-1 text-sm text-slate-500">
            {profile?.companyName ? `${profile.companyName} · ` : ''}
            {profile?.defaultCity || 'Bengaluru'} freight account
          </p>
        </div>

        <div className="flex flex-wrap gap-2.5">
          <Link to={ROUTES.CUSTOMER_PROFILE}>
            <Button variant="outline" size="sm">
              <User className="h-4 w-4" />
              Manage Profile
            </Button>
          </Link>
          <Link to={ROUTES.CUSTOMER_ADDRESSES}>
            <Button variant="outline" size="sm">
              <MapPin className="h-4 w-4" />
              Saved Addresses
            </Button>
          </Link>
          <Link to="/customer/book">
            <Button size="sm">
              <PackagePlus className="h-4 w-4" />
              Book a Vehicle
            </Button>
          </Link>
        </div>
      </div>

      <div className="grid gap-4 sm:grid-cols-3">
        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Saved Locations</p>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {addresses.length}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {defaultAddress ? `Default: ${defaultAddress.label}` : 'Add a pickup or drop location'}
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-medium uppercase tracking-wide text-slate-500">GSTIN Status</p>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {profile?.gstNumber ? 'Configured' : 'Not Added'}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {profile?.gstNumber || 'Add GSTIN in profile for tax invoices'}
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Active Shipments</p>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">—</p>
          <p className="mt-1 text-xs text-slate-500">Connects to GET /api/v1/bookings</p>
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <section className="rounded-xl border border-slate-200 bg-white p-5">
          <div className="flex items-center justify-between">
            <h3 className="font-display text-base font-bold text-slate-900">Account Snapshot</h3>
            <Link to={ROUTES.CUSTOMER_PROFILE} className="text-xs font-semibold text-brand-600 hover:underline">
              Edit profile →
            </Link>
          </div>
          <dl className="mt-4 space-y-3 text-sm">
            <div className="flex items-center justify-between gap-4 border-b border-slate-100 pb-2.5">
              <dt className="flex items-center gap-2 text-slate-500">
                <Building2 className="h-4 w-4" /> Company
              </dt>
              <dd className="font-medium text-slate-900">{profile?.companyName || 'Individual Account'}</dd>
            </div>
            <div className="flex items-center justify-between gap-4 border-b border-slate-100 pb-2.5">
              <dt className="flex items-center gap-2 text-slate-500">
                <Phone className="h-4 w-4" /> Phone
              </dt>
              <dd className="font-medium text-slate-900">{profile?.phone || profile?.phoneE164 || 'Not provided'}</dd>
            </div>
            <div className="flex items-center justify-between gap-4">
              <dt className="flex items-center gap-2 text-slate-500">
                <Truck className="h-4 w-4" /> Default City
              </dt>
              <dd className="font-medium text-slate-900">{profile?.defaultCity || 'Bengaluru'}</dd>
            </div>
          </dl>
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-5">
          <div className="flex items-center justify-between">
            <h3 className="font-display text-base font-bold text-slate-900">Saved Addresses</h3>
            <Link to={ROUTES.CUSTOMER_ADDRESSES} className="text-xs font-semibold text-brand-600 hover:underline">
              Manage all →
            </Link>
          </div>
          {addresses.length === 0 ? (
            <p className="mt-4 text-sm text-slate-500">
              No saved addresses yet. Add your frequent Bengaluru pickup or drop points.
            </p>
          ) : (
            <ul className="mt-4 space-y-3">
              {addresses.slice(0, 3).map((addr) => (
                <li key={addr.id} className="rounded-lg border border-slate-200 p-3">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-sm font-semibold text-slate-900">{addr.label}</span>
                    {addr.isDefault && <StatusBadge tone="info">Default</StatusBadge>}
                  </div>
                  <p className="mt-1 text-xs text-slate-600">
                    {addr.addressLine}, {addr.city} - {addr.postalCode || addr.pincode}
                  </p>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </div>
  );
}
