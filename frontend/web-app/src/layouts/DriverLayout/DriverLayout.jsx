import { Outlet } from 'react-router-dom';
import { Bell, Bike, ClipboardList, Home, Navigation, Wallet } from 'lucide-react';
import { PortalShell } from '@/components/navigation/PortalShell';

const NAV_ITEMS = [
  { to: '/driver', label: 'Dashboard', icon: Home, end: true },
  { to: '/driver/requests', label: 'Trip Requests', icon: ClipboardList },
  { to: '/driver/active', label: 'Active Trip', icon: Navigation },
  { to: '/driver/vehicle', label: 'My Two-Wheeler', icon: Bike },
  { to: '/driver/earnings', label: 'Earnings', icon: Wallet },
  { to: '/driver/notifications', label: 'Alerts', icon: Bell },
];

export function DriverLayout() {
  return (
    <PortalShell portalName="Driver Partner Portal" roleLabel="DRIVER" navItems={NAV_ITEMS} tone="light">
      <Outlet />
    </PortalShell>
  );
}
