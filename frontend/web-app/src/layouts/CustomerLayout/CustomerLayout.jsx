import { Outlet } from 'react-router-dom';
import { Bell, Bike, BookMarked, CreditCard, Home, MapPin, PackagePlus, Settings, User } from 'lucide-react';
import { PortalShell } from '@/components/navigation/PortalShell';
import { ROUTES } from '@/constants/appConstants';

const NAV_ITEMS = [
  { to: '/customer', label: 'Overview', icon: Home, end: true },
  { to: '/customer/book', label: 'Book Two-Wheeler', icon: PackagePlus },
  { to: '/customer/bookings', label: 'My Bookings', icon: Bike },
  { to: '/customer/tracking', label: 'Live Tracking', icon: MapPin },
  { to: '/customer/payments', label: 'Payments', icon: CreditCard },
  { to: '/customer/addresses', label: 'Saved Addresses', icon: BookMarked },
  { to: '/customer/profile', label: 'Profile', icon: User },
  { to: '/customer/notifications', label: 'Alerts', icon: Bell },
  { to: '/customer/settings', label: 'Settings', icon: Settings },
];

export function CustomerLayout() {
  return (
    <PortalShell
      portalName="Customer Portal"
      roleLabel="CUSTOMER"
      navItems={NAV_ITEMS}
      settingsPath={ROUTES.CUSTOMER_SETTINGS}
      tone="light"
    >
      <Outlet />
    </PortalShell>
  );
}
