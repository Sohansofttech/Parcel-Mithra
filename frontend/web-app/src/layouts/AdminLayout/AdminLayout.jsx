import { Outlet } from 'react-router-dom';
import { BarChart3, ClipboardList, DollarSign, Settings, ShieldCheck, Truck, Users } from 'lucide-react';
import { PortalShell } from '@/components/navigation/PortalShell';
import { ROUTES } from '@/constants/appConstants';

const NAV_ITEMS = [
  { to: '/admin', label: 'Operations', icon: BarChart3, end: true },
  { to: '/admin/bookings', label: 'Bookings', icon: ClipboardList },
  { to: '/admin/drivers', label: 'Drivers & KYC', icon: Users },
  { to: '/admin/vehicles', label: 'Fleet & Vehicles', icon: Truck },
  { to: '/admin/pricing', label: 'Fare Rules', icon: DollarSign },
  { to: '/admin/audit', label: 'Security & Audit', icon: ShieldCheck },
  { to: '/admin/settings', label: 'Settings', icon: Settings },
];

export function AdminLayout() {
  return (
    <PortalShell
      portalName="Super Admin Operations"
      roleLabel="SUPER_ADMIN"
      navItems={NAV_ITEMS}
      settingsPath={ROUTES.ADMIN_SETTINGS}
      tone="dark"
    >
      <Outlet />
    </PortalShell>
  );
}
