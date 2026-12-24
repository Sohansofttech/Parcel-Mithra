import { Outlet } from 'react-router-dom';
import {
  Bell,
  ClipboardCheck,
  ClipboardList,
  Home,
  Navigation,
  Settings,
  Truck,
  UserCheck,
  Wallet,
} from 'lucide-react';
import { PortalShell } from '@/components/navigation/PortalShell';
import { ROUTES } from '@/constants/appConstants';

const NAV_ITEMS = [
  { to: '/driver', label: 'Dashboard', icon: Home, end: true },
  { to: '/driver/requests', label: 'Trip Requests', icon: ClipboardList },
  { to: '/driver/active', label: 'Active Trip', icon: Navigation },
  { to: '/driver/vehicle', label: 'My Vehicle', icon: Truck },
  { to: '/driver/profile', label: 'Profile & KYC', icon: UserCheck },
  { to: '/driver/onboarding', label: 'Onboarding', icon: ClipboardCheck },
  { to: '/driver/earnings', label: 'Earnings', icon: Wallet },
  { to: '/driver/notifications', label: 'Alerts', icon: Bell },
  { to: '/driver/settings', label: 'Settings', icon: Settings },
];

export function DriverLayout() {
  return (
    <PortalShell
      portalName="Driver Partner Portal"
      roleLabel="DRIVER"
      navItems={NAV_ITEMS}
      settingsPath={ROUTES.DRIVER_SETTINGS}
      tone="light"
    >
      <Outlet />
    </PortalShell>
  );
}
