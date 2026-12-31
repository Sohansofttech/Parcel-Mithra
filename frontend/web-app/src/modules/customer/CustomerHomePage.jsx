import { useCallback, useContext, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Bell,
  Bike,
  CheckCircle2,
  Clock,
  CreditCard,
  LifeBuoy,
  MapPin,
  PackagePlus,
  User,
  XCircle,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { useOptionalCustomerPortal } from '@/modules/customer/context/CustomerPortalContext';
import { AuthContext } from '@/context/AuthContext';
import { customerService } from '@/services/api/customerService';
import { BOOKING_STATUS, ROUTES } from '@/constants/appConstants';

const ACTIVE_STATUSES = new Set([
  BOOKING_STATUS.REQUESTED,
  BOOKING_STATUS.SEARCHING_DRIVER,
  BOOKING_STATUS.DRIVER_ASSIGNED,
  BOOKING_STATUS.DRIVER_ARRIVED_PICKUP,
  BOOKING_STATUS.LOADING,
  BOOKING_STATUS.IN_TRANSIT,
  BOOKING_STATUS.ARRIVED_DROP,
]);

const CANCELLED_STATUSES = new Set([
  BOOKING_STATUS.CANCELLED_BY_CUSTOMER,
  BOOKING_STATUS.CANCELLED_BY_DRIVER,
  BOOKING_STATUS.CANCELLED_BY_ADMIN,
  BOOKING_STATUS.EXPIRED,
]);

function statusTone(status) {
  if (status === BOOKING_STATUS.COMPLETED) return 'success';
  if (CANCELLED_STATUSES.has(status)) return 'danger';
  return 'info';
}

export function CustomerHomePage() {
  const auth = useContext(AuthContext);
  const isAuthenticated = Boolean(auth?.isAuthenticated);
  const portal = useOptionalCustomerPortal();

  const [standaloneState, setStandaloneState] = useState({
    profile: null,
    addresses: [],
    bookings: [],
    isProfileDemo: false,
    loading: !portal,
    error: '',
  });

  const loadStandalone = useCallback(async () => {
    setStandaloneState((prev) => ({ ...prev, loading: true, error: '' }));
    try {
      const [profileRes, addressesRes, bookingsRes] = await Promise.all([
        customerService.getProfile(),
        customerService.getSavedAddresses(),
        customerService.getBookings({ page: 0, size: 20 }),
      ]);
      const bookingItems = Array.isArray(bookingsRes?.data?.items)
        ? bookingsRes.data.items
        : Array.isArray(bookingsRes?.data)
          ? bookingsRes.data
          : [];
      setStandaloneState({
        profile: profileRes?.data || null,
        addresses: addressesRes?.data || [],
        bookings: bookingItems,
        isProfileDemo: Boolean(profileRes?.isDemo),
        loading: false,
        error: '',
      });
    } catch (err) {
      const status = err?.response?.status;
      const msg =
        status === 401
          ? 'Your session is not authenticated. Please sign in to load your customer profile.'
          : status === 403
            ? 'Access denied. Your account does not have permission to view this customer workspace.'
            : err?.response?.data?.message || err.message || 'Unable to load customer portal.';
      setStandaloneState((prev) => ({ ...prev, loading: false, error: msg }));
    }
  }, []);

  useEffect(() => {
    if (!portal) {
      loadStandalone();
    }
  }, [portal, loadStandalone]);

  const {
    profile,
    addresses,
    bookings,
    transactions = [],
    notifications = [],
    unreadCount = 0,
    isLocalPreview = false,
    isProfileDemo,
    loading,
    error,
    refreshAll,
  } = portal || { ...standaloneState, refreshAll: loadStandalone };

  if (loading) {
    return <LoadingState label="Loading customer dashboard…" />;
  }

  if (error) {
    return (
      <div className="rounded-xl border border-rose-200 bg-rose-50 p-6 text-sm text-rose-800">
        <p className="font-semibold">Could not load customer workspace</p>
        <p className="mt-1">{error}</p>
        <div className="mt-4 flex flex-wrap gap-2.5">
          <Button size="sm" variant="outline" onClick={refreshAll}>
            Retry
          </Button>
          {!isAuthenticated && (
            <Link to={ROUTES.LOGIN}>
              <Button size="sm">Sign in</Button>
            </Link>
          )}
        </div>
      </div>
    );
  }

  const activeBookings = bookings.filter((b) => ACTIVE_STATUSES.has(b.status));
  const completedBookings = bookings.filter((b) => b.status === BOOKING_STATUS.COMPLETED);
  const cancelledBookings = bookings.filter((b) => CANCELLED_STATUSES.has(b.status));
  const totalPaid = transactions
    .filter((t) => ['CAPTURED', 'VERIFIED', 'PAID'].includes(String(t.status || '').toUpperCase()))
    .reduce((sum, t) => sum + Number(t.amountInr || 0), 0);

  return (
    <div className="space-y-6">
      {isProfileDemo && !isLocalPreview && <DemoDataBanner endpoint="GET /api/v1/customers/me" />}

      {/* Porter-Inspired Hero Booking Banner */}
      <div className="relative overflow-hidden rounded-2xl bg-gradient-to-r from-[#0B1F4B] via-[#102B6B] to-[#1E6BFF] p-6 text-white shadow-md sm:p-7">
        <div className="relative z-10 flex flex-col gap-6 lg:flex-row lg:items-center lg:justify-between">
          <div className="space-y-2">
            <div className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-1 text-[11px] font-semibold uppercase tracking-wider text-blue-100">
              <Bike className="h-3.5 w-3.5" />
              On-Demand Bengaluru Two-Wheeler Logistics
            </div>
            <div className="flex flex-wrap items-center gap-2.5">
              <h2 className="font-display text-2xl font-bold tracking-tight text-white">
                Welcome, {profile?.fullName || 'Customer'}
              </h2>
              <StatusBadge tone="success">{profile?.accountStatus || 'ACTIVE'}</StatusBadge>
            </div>
            <p className="text-sm text-blue-100/90">
              {profile?.companyName ? `${profile.companyName} · ` : ''}
              {profile?.defaultCity || 'Bengaluru'} two-wheeler parcel account
            </p>
            <div className="flex flex-wrap gap-2.5 pt-1">
              <Link to={ROUTES.CUSTOMER_PROFILE}>
                <Button
                  variant="outline"
                  size="sm"
                  className="border-white/25 bg-white/10 text-white hover:bg-white/20"
                >
                  <User className="h-4 w-4" />
                  Profile
                </Button>
              </Link>
              <Link to={ROUTES.CUSTOMER_ADDRESSES}>
                <Button
                  variant="outline"
                  size="sm"
                  className="border-white/25 bg-white/10 text-white hover:bg-white/20"
                >
                  <MapPin className="h-4 w-4" />
                  Addresses
                </Button>
              </Link>
            </div>
          </div>

          {/* Quick Pickup -> Drop Action Card */}
          <div className="w-full rounded-2xl bg-white p-4 text-slate-900 shadow-lg lg:max-w-sm">
            <p className="text-xs font-bold uppercase tracking-wide text-slate-500">
              Send a parcel in minutes
            </p>
            <div className="mt-3 space-y-2.5 rounded-xl border border-slate-100 bg-slate-50 p-3">
              <div className="flex items-center gap-2.5 text-xs text-slate-700">
                <span className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-rose-600 text-[10px] font-bold text-white">
                  P
                </span>
                <span className="truncate font-medium">
                  {addresses[0]?.addressLine || 'Select Bengaluru pickup point'}
                </span>
              </div>
              <div className="ml-2.5 h-3 border-l border-dashed border-slate-300" />
              <div className="flex items-center gap-2.5 text-xs text-slate-700">
                <span className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-rose-600 text-[10px] font-bold text-white">
                  D
                </span>
                <span className="truncate font-medium">Enter drop destination (up to 50 kg)</span>
              </div>
            </div>
            <Link to={ROUTES.CUSTOMER_BOOK} className="mt-3 block">
              <Button size="sm" className="w-full justify-center py-2.5 text-sm font-semibold">
                <PackagePlus className="h-4 w-4" />
                Book Two-Wheeler
              </Button>
            </Link>
          </div>
        </div>
      </div>

      {/* Two-Wheeler Service Presentation */}
      <div className="grid gap-3 sm:grid-cols-3">
        {[
          {
            title: 'Motorcycle Express',
            desc: 'Fastest point-to-point parcel & document delivery across city traffic.',
            badge: 'Up to 50 kg',
          },
          {
            title: 'Scooter Delivery',
            desc: 'Flat footboard & rear box space for groceries, boxes & retail orders.',
            badge: 'Up to 50 kg',
          },
          {
            title: 'Electric Two-Wheeler',
            desc: 'Zero-emission urban rides for sustainable intra-city logistics.',
            badge: 'Up to 50 kg',
          },
        ].map((svc) => (
          <Link
            key={svc.title}
            to={ROUTES.CUSTOMER_BOOK}
            className="group flex items-start gap-3.5 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm transition hover:border-brand-300 hover:shadow-md"
          >
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-brand-600 transition group-hover:bg-brand-600 group-hover:text-white">
              <Bike className="h-5 w-5" />
            </div>
            <div className="min-w-0 flex-1">
              <div className="flex items-center justify-between gap-2">
                <p className="font-display text-sm font-bold text-slate-900">{svc.title}</p>
                <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[10px] font-semibold text-slate-600">
                  {svc.badge}
                </span>
              </div>
              <p className="mt-1 text-xs leading-relaxed text-slate-500">{svc.desc}</p>
            </div>
          </Link>
        ))}
      </div>

      {/* Dynamic KPI Strip */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Link
          to={ROUTES.CUSTOMER_BOOKINGS}
          className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-brand-300 hover:shadow-md"
        >
          <div className="flex items-center justify-between">
            <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Active Bookings</p>
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-600">
              <Clock className="h-4 w-4" />
            </span>
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {activeBookings.length}
          </p>
          <p className="mt-1 text-xs text-slate-500">Live two-wheeler deliveries</p>
        </Link>

        <Link
          to={ROUTES.CUSTOMER_BOOKINGS}
          className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-brand-300 hover:shadow-md"
        >
          <div className="flex items-center justify-between">
            <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Completed Deliveries</p>
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-emerald-50 text-emerald-600">
              <CheckCircle2 className="h-4 w-4" />
            </span>
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {completedBookings.length}
          </p>
          <p className="mt-1 text-xs text-slate-500">Successfully delivered</p>
        </Link>

        <Link
          to={ROUTES.CUSTOMER_BOOKINGS}
          className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-brand-300 hover:shadow-md"
        >
          <div className="flex items-center justify-between">
            <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Cancelled Bookings</p>
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-rose-50 text-rose-500">
              <XCircle className="h-4 w-4" />
            </span>
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            {cancelledBookings.length}
          </p>
          <p className="mt-1 text-xs text-slate-500">Cancelled or expired</p>
        </Link>

        <Link
          to={ROUTES.CUSTOMER_PAYMENTS}
          className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-brand-300 hover:shadow-md"
        >
          <div className="flex items-center justify-between">
            <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Payment Summary</p>
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-600">
              <CreditCard className="h-4 w-4" />
            </span>
          </div>
          <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
            INR {totalPaid.toFixed(2)}
          </p>
          <p className="mt-1 text-xs text-slate-500">{transactions.length} recorded transactions</p>
        </Link>
      </div>

      {/* Recent Bookings & Notifications */}
      <div className="grid gap-6 lg:grid-cols-3">
        <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm lg:col-span-2">
          <div className="flex items-center justify-between">
            <h3 className="font-display text-base font-bold text-slate-900">Recent Booking Activity</h3>
            <Link to={ROUTES.CUSTOMER_BOOKINGS} className="text-xs font-semibold text-brand-600 hover:underline">
              View all →
            </Link>
          </div>
          {bookings.length === 0 ? (
            <div className="mt-6 rounded-2xl border border-dashed border-slate-200 bg-slate-50/50 p-8 text-center">
              <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-brand-50 text-brand-600">
                <Bike className="h-6 w-6" />
              </div>
              <p className="mt-3 text-sm font-semibold text-slate-800">No bookings yet</p>
              <p className="mt-1 text-xs text-slate-500">
                Book a two-wheeler rider for fast doorstep pickup across Bengaluru.
              </p>
              <Link to={ROUTES.CUSTOMER_BOOK} className="mt-4 inline-block">
                <Button size="sm">Book your first two-wheeler</Button>
              </Link>
            </div>
          ) : (
            <ul className="mt-4 space-y-3">
              {bookings.slice(0, 4).map((b) => {
                const pickup = b.stops?.find((s) => s.stopType === 'PICKUP') || b.stops?.[0];
                const drop = b.stops?.find((s) => s.stopType === 'DROP') || b.stops?.[1];
                return (
                  <li
                    key={b.bookingId}
                    className="rounded-2xl border border-slate-200 bg-white p-4 transition hover:border-brand-200 hover:shadow-sm"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex items-center gap-2">
                        <span className="rounded-md bg-slate-100 px-2 py-0.5 font-mono text-xs font-bold text-slate-900">
                          {b.bookingNumber}
                        </span>
                        <StatusBadge tone={statusTone(b.status)}>{b.status}</StatusBadge>
                      </div>
                      <span className="font-display text-sm font-bold text-slate-900 tabular-nums">
                        INR {Number(b.quotedAmountInr || 0).toFixed(2)}
                      </span>
                    </div>
                    <div className="mt-3 space-y-1.5 text-xs text-slate-600">
                      <div className="flex items-center gap-2">
                        <span className="flex h-4 w-4 shrink-0 items-center justify-center rounded-full bg-rose-600 text-[9px] font-bold text-white">
                          P
                        </span>
                        <span className="truncate">
                          <strong>From:</strong> {pickup?.addressLine || 'Pickup'}
                        </span>
                      </div>
                      <div className="flex items-center gap-2">
                        <span className="flex h-4 w-4 shrink-0 items-center justify-center rounded-full bg-rose-600 text-[9px] font-bold text-white">
                          D
                        </span>
                        <span className="truncate">
                          <strong>To:</strong> {drop?.addressLine || 'Drop'}
                        </span>
                      </div>
                    </div>
                    <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-2.5 text-[11px] text-slate-500">
                      <span>
                        {b.vehicleCategory} · {b.estimatedDistanceKm} km · {b.estimatedDurationMin} min
                      </span>
                      <Link
                        to={`${ROUTES.CUSTOMER_TRACKING}?bookingId=${b.bookingId}`}
                        className="font-semibold text-brand-600 hover:underline"
                      >
                        Track booking →
                      </Link>
                    </div>
                  </li>
                );
              })}
            </ul>
          )}
        </section>

        <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between">
            <h3 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
              <Bell className="h-4 w-4 text-brand-600" />
              Notifications
              {unreadCount > 0 && <StatusBadge tone="info">{unreadCount} new</StatusBadge>}
            </h3>
            <Link
              to={ROUTES.CUSTOMER_NOTIFICATIONS}
              className="text-xs font-semibold text-brand-600 hover:underline"
            >
              View all →
            </Link>
          </div>
          {notifications.length === 0 ? (
            <p className="mt-4 text-xs text-slate-500">No notifications yet.</p>
          ) : (
            <ul className="mt-4 space-y-2.5">
              {notifications.slice(0, 4).map((n) => (
                <li
                  key={n.id}
                  className={`rounded-xl border p-3 ${
                    n.read ? 'border-slate-200 bg-white' : 'border-brand-200 bg-brand-50/40'
                  }`}
                >
                  <p className="text-xs font-semibold text-slate-900">{n.title}</p>
                  <p className="mt-0.5 text-[11px] text-slate-600">{n.body || n.description}</p>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>

      {/* Saved Addresses & Customer Support */}
      <div className="grid gap-6 lg:grid-cols-2">
        <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center justify-between">
            <h3 className="font-display text-base font-bold text-slate-900">Saved Pickup &amp; Drop Addresses</h3>
            <Link to={ROUTES.CUSTOMER_ADDRESSES} className="text-xs font-semibold text-brand-600 hover:underline">
              Manage all →
            </Link>
          </div>
          {addresses.length === 0 ? (
            <p className="mt-4 text-sm text-slate-500">
              No saved addresses yet. Add frequent Bengaluru pickup or drop points.
            </p>
          ) : (
            <ul className="mt-4 space-y-3">
              {addresses.slice(0, 3).map((addr) => (
                <li
                  key={addr.id}
                  className="flex items-start gap-3 rounded-xl border border-slate-200 bg-slate-50/50 p-3.5"
                >
                  <span className="mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-brand-50 text-brand-600">
                    <MapPin className="h-4 w-4" />
                  </span>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-sm font-semibold text-slate-900">{addr.label}</span>
                      {addr.isDefault && <StatusBadge tone="info">Default</StatusBadge>}
                    </div>
                    <p className="mt-1 text-xs text-slate-600">
                      {addr.addressLine}, {addr.city} - {addr.postalCode || addr.pincode}
                    </p>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className="flex flex-col justify-between rounded-2xl border border-slate-200 bg-gradient-to-br from-slate-50 to-white p-5 shadow-sm">
          <div>
            <div className="flex items-center gap-2.5">
              <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-600">
                <LifeBuoy className="h-4 w-4" />
              </span>
              <h3 className="font-display text-base font-bold text-slate-900">Customer Support</h3>
            </div>
            <p className="mt-2.5 text-sm leading-relaxed text-slate-600">
              Need help with an active delivery, fare breakdown, or Razorpay payment receipt? Access FAQs or report an
              issue directly from the Support Centre.
            </p>
          </div>
          <div className="mt-4 flex flex-wrap gap-2.5">
            <Link to={ROUTES.CUSTOMER_SUPPORT}>
              <Button variant="outline" size="sm">
                Open Help &amp; Support
              </Button>
            </Link>
            <Link to={ROUTES.CUSTOMER_PAYMENTS}>
              <Button variant="outline" size="sm">
                View Receipts
              </Button>
            </Link>
          </div>
        </section>
      </div>
    </div>
  );
}
