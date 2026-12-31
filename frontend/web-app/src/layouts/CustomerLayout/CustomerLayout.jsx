import { NavLink, Outlet } from 'react-router-dom';
import {
  Bell,
  Bike,
  BookMarked,
  CreditCard,
  Home,
  LifeBuoy,
  MapPin,
  PackagePlus,
  Settings,
  User,
} from 'lucide-react';
import { PortalShell } from '@/components/navigation/PortalShell';
import { useAuth } from '@/hooks/useAuth';
import { CustomerPortalProvider } from '@/modules/customer/context/CustomerPortalContext';
import { NotificationBell } from '@/modules/customer/components/NotificationBell';
import { LOCAL_CUSTOMER_DEMO_MODE, ROUTES } from '@/constants/appConstants';
import { isCustomerPreviewDismissed } from '@/utils/customerPreview';
import { cn } from '@/utils/formatters';

const NAV_ITEMS = [
  { to: ROUTES.CUSTOMER, label: 'Overview', icon: Home, end: true },
  { to: ROUTES.CUSTOMER_BOOK, label: 'Book Two-Wheeler', icon: PackagePlus },
  { to: ROUTES.CUSTOMER_BOOKINGS, label: 'My Bookings', icon: Bike },
  { to: ROUTES.CUSTOMER_TRACKING, label: 'Live Tracking', icon: MapPin },
  { to: ROUTES.CUSTOMER_PAYMENTS, label: 'Payments', icon: CreditCard },
  { to: ROUTES.CUSTOMER_NOTIFICATIONS, label: 'Notifications', icon: Bell },
  { to: ROUTES.CUSTOMER_ADDRESSES, label: 'Saved Addresses', icon: BookMarked },
  { to: ROUTES.CUSTOMER_PROFILE, label: 'Profile', icon: User },
  { to: ROUTES.CUSTOMER_SUPPORT, label: 'Help & Support', icon: LifeBuoy },
  { to: ROUTES.CUSTOMER_SETTINGS, label: 'Settings', icon: Settings },
];

const MOBILE_TABS = [
  { to: ROUTES.CUSTOMER, label: 'Home', icon: Home, end: true },
  { to: ROUTES.CUSTOMER_BOOK, label: 'Book', icon: PackagePlus },
  { to: ROUTES.CUSTOMER_BOOKINGS, label: 'Bookings', icon: Bike },
  { to: ROUTES.CUSTOMER_TRACKING, label: 'Track', icon: MapPin },
  { to: ROUTES.CUSTOMER_PROFILE, label: 'Profile', icon: User },
];

function CustomerMobileNav() {
  return (
    <nav
      aria-label="Customer mobile quick navigation"
      className="fixed bottom-0 left-0 right-0 z-40 grid grid-cols-5 border-t border-slate-200 bg-white py-1.5 lg:hidden"
    >
      {MOBILE_TABS.map(({ to, label, icon: Icon, end }) => (
        <NavLink
          key={to}
          to={to}
          end={end}
          className={({ isActive }) =>
            cn(
              'flex flex-col items-center justify-center gap-0.5 py-1 text-[10px] font-medium',
              isActive ? 'text-brand-600' : 'text-slate-500'
            )
          }
        >
          <Icon className="h-4 w-4" />
          <span>{label}</span>
        </NavLink>
      ))}
    </nav>
  );
}

export function CustomerLayout() {
  const { isAuthenticated, isCustomerPreview } = useAuth();
  const isLocalPreview =
    !isAuthenticated &&
    (isCustomerPreview || (LOCAL_CUSTOMER_DEMO_MODE && !isCustomerPreviewDismissed()));

  return (
    <CustomerPortalProvider>
      <PortalShell
        portalName="Customer Portal"
        roleLabel="CUSTOMER"
        navItems={NAV_ITEMS}
        settingsPath={ROUTES.CUSTOMER_SETTINGS}
        headerExtras={<NotificationBell />}
        mobileBottomNav={<CustomerMobileNav />}
        tone="light"
        accentBadge={isLocalPreview ? 'LOCAL PREVIEW' : undefined}
        showPortalSwitcher={false}
        stickySidebar={true}
      >
        {isCustomerPreview && (
          <div
            role="status"
            className="mb-5 rounded-xl border border-amber-300 bg-amber-50 px-4 py-3 text-sm text-amber-900"
          >
            <p className="font-semibold">DEVELOPMENT PREVIEW — Demo data only</p>
            <p className="mt-0.5 text-xs text-amber-800">
              All real write operations, bookings, payments, cancellations, and API mutations are disabled.
            </p>
          </div>
        )}
        <Outlet />
      </PortalShell>
    </CustomerPortalProvider>
  );
}
