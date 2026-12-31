import { Outlet } from 'react-router-dom';
import { Bell, Bike, BookMarked, CreditCard, Home, LifeBuoy, MapPin, PackagePlus, Settings, User } from 'lucide-react';
import { PortalShell } from '@/components/navigation/PortalShell';
import { useAuth } from '@/hooks/useAuth';

const NAV_ITEMS = [
  { to: '/customer', label: 'Overview', icon: Home, end: true },
  { to: '/customer/book', label: 'Book Two-Wheeler', icon: PackagePlus },
  { to: '/customer/bookings', label: 'My Bookings', icon: Bike },
  { to: '/customer/tracking', label: 'Live Tracking', icon: MapPin },
  { to: '/customer/payments', label: 'Payments', icon: CreditCard },
  { to: '/customer/addresses', label: 'Saved Addresses', icon: BookMarked },
  { to: '/customer/profile', label: 'Profile', icon: User },
  { to: '/customer/notifications', label: 'Alerts', icon: Bell },
  { to: '/customer/support', label: 'Support', icon: LifeBuoy },
  { to: '/customer/settings', label: 'Settings', icon: Settings },
];

export function CustomerLayout() {
  const { isCustomerPreview } = useAuth();

  return (
    <PortalShell
      portalName="Customer Portal"
      roleLabel="CUSTOMER"
      navItems={NAV_ITEMS}
      tone="light"
      accentBadge={isCustomerPreview ? 'DEVELOPMENT PREVIEW' : undefined}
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
  );
}
