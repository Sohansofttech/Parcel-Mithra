import { Outlet } from 'react-router-dom';
import { Bell, Bike, CreditCard, Home, MapPin, PackagePlus } from 'lucide-react';
import { PortalShell } from '@/components/navigation/PortalShell';

const NAV_ITEMS = [
  { to: '/customer', label: 'Overview', icon: Home, end: true },
  { to: '/customer/book', label: 'Book Two-Wheeler', icon: PackagePlus },
  { to: '/customer/bookings', label: 'My Bookings', icon: Bike },
  { to: '/customer/tracking', label: 'Live Tracking', icon: MapPin },
  { to: '/customer/payments', label: 'Payments', icon: CreditCard },
  { to: '/customer/notifications', label: 'Alerts', icon: Bell },
];

export function CustomerLayout() {
  return (
    <PortalShell portalName="Customer Portal" roleLabel="CUSTOMER" navItems={NAV_ITEMS} tone="light">
      <Outlet />
    </PortalShell>
  );
}
