import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowRight,
  Bike,
  Building2,
  Edit3,
  Mail,
  PackagePlus,
  Phone,
  Plus,
  ShieldCheck,
  Trash2,
  Truck,
  User,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { ConfirmDialog } from '@/components/common/ConfirmDialog';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { ShipmentProgress } from '@/modules/customer/components/ShipmentProgress';
import {
  ACTIVE_BOOKING_STATUSES,
  getBookingStatusTone,
  getStopAddress,
} from '@/modules/customer/utils/bookingHelpers';
import { customerService } from '@/services/api/customerService';
import { BOOKING_STATUS, ROUTES } from '@/constants/appConstants';
import { useAuth } from '@/hooks/useAuth';
import { formatDateTime } from '@/utils/formatters';

export function CustomerHomePage() {
  const { isCustomerPreview } = useAuth();
  const [profile, setProfile] = useState(null);
  const [addresses, setAddresses] = useState([]);
  const [bookingsPage, setBookingsPage] = useState({ items: [], totalElements: 0 });
  const [isDemo, setIsDemo] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);
  const [actionError, setActionError] = useState('');

  const loadDashboard = async () => {
    setLoading(true);
    setError('');
    setActionError('');
    try {
      const [profileRes, addressesRes, bookingsRes] = await Promise.all([
        customerService.getProfile(),
        customerService.getSavedAddresses(),
        customerService.getBookings({ page: 0, size: 20 }),
      ]);
      setProfile(profileRes.data);
      setAddresses(addressesRes.data || []);
      setBookingsPage(bookingsRes.data || { items: [], totalElements: 0 });
      setIsDemo(Boolean(profileRes.isDemo || addressesRes.isDemo || bookingsRes.isDemo));
    } catch (err) {
      setError(err.message || 'Unable to load customer dashboard.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadDashboard();
  }, []);

  const handleConfirmDeleteAddress = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    setActionError('');
    try {
      await customerService.deleteAddress(deleteTarget.id);
      setDeleteTarget(null);
      await loadDashboard();
    } catch (err) {
      setActionError(err?.response?.data?.message || err.message || 'Failed to delete address.');
      setDeleteTarget(null);
    } finally {
      setDeleting(false);
    }
  };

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

  const bookings = Array.isArray(bookingsPage.items) ? bookingsPage.items : [];
  const totalBookingsCount = bookingsPage.totalElements ?? bookings.length;
  const activeBookings = bookings.filter((b) => ACTIVE_BOOKING_STATUSES.has(b.status));
  const deliveredBookingsCount = bookings.filter((b) => b.status === BOOKING_STATUS.COMPLETED).length;
  const latestActiveBooking = activeBookings[0] || null;
  const defaultAddress = addresses.find((a) => a.isDefault) || addresses[0];

  return (
    <div className="space-y-6">
      {isDemo && !isCustomerPreview && <DemoDataBanner endpoint="GET /api/v1/customers/me" />}

      {actionError && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          {actionError}
        </div>
      )}

      {/* Welcome Section */}
      <div className="rounded-xl border border-slate-200 bg-white p-6">
        <div className="flex items-center gap-2.5">
          <h2 className="font-display text-xl font-bold text-slate-900">
            Welcome back, {profile?.fullName || 'Customer'}
          </h2>
          <StatusBadge tone="success">{profile?.accountStatus || 'ACTIVE'}</StatusBadge>
        </div>
        <p className="mt-1 text-sm text-slate-500">
          Manage your two-wheeler parcel deliveries, track active shipments, and keep pickup locations ready in{' '}
          {profile?.defaultCity || 'Bengaluru'}.
        </p>
      </div>

      {/* Summary Cards */}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Link
          to="/customer/bookings"
          className="block cursor-pointer rounded-xl border border-slate-200 bg-white p-5 transition hover:border-brand-300 hover:shadow-sm focus:outline-none focus:ring-2 focus:ring-brand-500/20"
        >
          <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Total Bookings</p>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {totalBookingsCount}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {totalBookingsCount === 0 ? 'No bookings yet' : 'All recorded two-wheeler orders'}
          </p>
        </Link>

        <Link
          to="/customer/bookings?status=ACTIVE"
          className="block cursor-pointer rounded-xl border border-slate-200 bg-white p-5 transition hover:border-brand-300 hover:shadow-sm focus:outline-none focus:ring-2 focus:ring-brand-500/20"
        >
          <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Active Shipments</p>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {activeBookings.length}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {latestActiveBooking
              ? `Latest: ${latestActiveBooking.bookingNumber || latestActiveBooking.bookingId}`
              : 'No active deliveries right now'}
          </p>
        </Link>

        <Link
          to="/customer/bookings?status=COMPLETED"
          className="block cursor-pointer rounded-xl border border-slate-200 bg-white p-5 transition hover:border-brand-300 hover:shadow-sm focus:outline-none focus:ring-2 focus:ring-brand-500/20"
        >
          <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Delivered Shipments</p>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {deliveredBookingsCount}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {totalBookingsCount > bookings.length
              ? `From latest ${bookings.length} bookings`
              : 'Completed deliveries'}
          </p>
        </Link>

        <Link
          to={ROUTES.CUSTOMER_ADDRESSES}
          className="block cursor-pointer rounded-xl border border-slate-200 bg-white p-5 transition hover:border-brand-300 hover:shadow-sm focus:outline-none focus:ring-2 focus:ring-brand-500/20"
        >
          <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Saved Locations</p>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {addresses.length}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {defaultAddress ? `Default: ${defaultAddress.label}` : 'Add a pickup or drop location'}
          </p>
        </Link>
      </div>

      {/* Active Shipment Progress */}
      {latestActiveBooking && (
        <section className="rounded-xl border border-slate-200 bg-white p-5">
          <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h3 className="font-display text-base font-bold text-slate-900">
                Active Shipment Progress — {latestActiveBooking.bookingNumber || latestActiveBooking.bookingId}
              </h3>
              <p className="mt-0.5 text-xs text-slate-500">
                {getStopAddress(latestActiveBooking.stops, 'PICKUP')} →{' '}
                {getStopAddress(latestActiveBooking.stops, 'DROP')}
              </p>
            </div>
            <Link to="/customer/tracking" className="text-xs font-semibold text-brand-600 hover:underline">
              Track Shipment →
            </Link>
          </div>
          <ShipmentProgress status={latestActiveBooking.status} />
        </section>
      )}

      {/* Recent Bookings */}
      <section className="rounded-xl border border-slate-200 bg-white p-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h3 className="font-display text-base font-bold text-slate-900">Recent Bookings</h3>
          <Link to="/customer/bookings" className="inline-flex items-center gap-1 text-xs font-semibold text-brand-600 hover:underline">
            View All Bookings <ArrowRight className="h-3.5 w-3.5" />
          </Link>
        </div>

        {bookings.length === 0 ? (
          <div className="mt-4">
            <EmptyState
              icon={Bike}
              title="No bookings yet"
              description="Book a two-wheeler delivery to track pickup, transit, and completion here."
              action={
                <Link to="/customer/book">
                  <Button size="sm">
                    <PackagePlus className="h-4 w-4" />
                    Book a Two-Wheeler
                  </Button>
                </Link>
              }
            />
          </div>
        ) : (
          <div className="mt-4 divide-y divide-slate-100">
            {bookings.slice(0, 5).map((booking) => {
              const id = booking.bookingNumber || booking.bookingId;
              return (
                <article key={booking.bookingId || id} className="flex flex-col gap-3 py-4 first:pt-1 last:pb-1 sm:flex-row sm:items-center sm:justify-between">
                  <div className="min-w-0 space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-sm font-semibold text-slate-900">{id}</span>
                      <StatusBadge tone={getBookingStatusTone(booking.status)}>
                        {booking.status}
                      </StatusBadge>
                    </div>
                    <p className="truncate text-xs text-slate-600">
                      <span className="font-medium text-slate-800">Pickup:</span>{' '}
                      {getStopAddress(booking.stops, 'PICKUP')} ·{' '}
                      <span className="font-medium text-slate-800">Drop:</span>{' '}
                      {getStopAddress(booking.stops, 'DROP')}
                    </p>
                    <p className="text-xs text-slate-500">
                      Booked: {formatDateTime(booking.createdAt)}
                    </p>
                  </div>
                  <div className="flex shrink-0 flex-wrap gap-2">
                    <Link to="/customer/bookings">
                      <Button variant="outline" size="sm">
                        View Details
                      </Button>
                    </Link>
                    <Link to="/customer/tracking">
                      <Button size="sm">
                        Track Shipment
                      </Button>
                    </Link>
                  </div>
                </article>
              );
            })}
          </div>
        )}
      </section>

      {/* Account Snapshot & Saved Addresses */}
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
                <User className="h-4 w-4" /> Customer Name
              </dt>
              <dd className="font-medium text-slate-900">{profile?.fullName || 'Customer'}</dd>
            </div>
            <div className="flex items-center justify-between gap-4 border-b border-slate-100 pb-2.5">
              <dt className="flex items-center gap-2 text-slate-500">
                <Building2 className="h-4 w-4" /> Company
              </dt>
              <dd className="font-medium text-slate-900">{profile?.companyName || 'Individual Account'}</dd>
            </div>
            <div className="flex items-center justify-between gap-4 border-b border-slate-100 pb-2.5">
              <dt className="flex items-center gap-2 text-slate-500">
                <Phone className="h-4 w-4" /> Mobile Number
              </dt>
              <dd className="font-medium text-slate-900">{profile?.phone || 'Not provided'}</dd>
            </div>
            <div className="flex items-center justify-between gap-4 border-b border-slate-100 pb-2.5">
              <dt className="flex items-center gap-2 text-slate-500">
                <Mail className="h-4 w-4" /> Email
              </dt>
              <dd className="truncate font-medium text-slate-900">{profile?.email || 'Not provided'}</dd>
            </div>
            <div className="flex items-center justify-between gap-4 border-b border-slate-100 pb-2.5">
              <dt className="flex items-center gap-2 text-slate-500">
                <Truck className="h-4 w-4" /> Default City
              </dt>
              <dd className="font-medium text-slate-900">{profile?.defaultCity || 'Bengaluru'}</dd>
            </div>
            {profile?.gstNumber && (
              <div className="flex items-center justify-between gap-4">
                <dt className="flex items-center gap-2 text-slate-500">
                  <ShieldCheck className="h-4 w-4" /> GSTIN
                </dt>
                <dd className="font-mono text-xs font-semibold text-slate-900">{profile.gstNumber}</dd>
              </div>
            )}
          </dl>
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="font-display text-base font-bold text-slate-900">Saved Addresses</h3>
            <Link to={ROUTES.CUSTOMER_ADDRESSES}>
              <Button variant="outline" size="sm">
                <Plus className="h-3.5 w-3.5" />
                Add New Address
              </Button>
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
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="text-sm font-semibold text-slate-900">{addr.label}</span>
                        {addr.isDefault && <StatusBadge tone="info">Default</StatusBadge>}
                      </div>
                      <p className="mt-1 text-xs text-slate-600">
                        {addr.addressLine}, {addr.city}
                        {addr.postalCode ? ` - ${addr.postalCode}` : ''}
                      </p>
                    </div>
                    <div className="flex shrink-0 items-center gap-1">
                      <Link to={ROUTES.CUSTOMER_ADDRESSES}>
                        <Button
                          variant="ghost"
                          size="sm"
                          disabled={isCustomerPreview}
                          title={isCustomerPreview ? 'Disabled in Development Preview Mode' : 'Edit address'}
                        >
                          <Edit3 className="h-3.5 w-3.5" />
                          <span className="sr-only">Edit</span>
                        </Button>
                      </Link>
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => setDeleteTarget(addr)}
                        disabled={isCustomerPreview}
                        title={isCustomerPreview ? 'Disabled in Development Preview Mode' : 'Delete address'}
                        className="text-rose-600 hover:bg-rose-50 hover:text-rose-700"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                        <span className="sr-only">Delete</span>
                      </Button>
                    </div>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Delete saved address?"
        description={
          deleteTarget
            ? `Are you sure you want to remove "${deleteTarget.label}"? This action cannot be undone.`
            : ''
        }
        confirmLabel="Delete Address"
        loading={deleting}
        onConfirm={handleConfirmDeleteAddress}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
