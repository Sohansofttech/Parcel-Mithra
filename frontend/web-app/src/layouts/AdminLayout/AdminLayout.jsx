import { Outlet } from 'react-router-dom';
import { BarChart3, ClipboardList, DollarSign, ShieldCheck, Truck, Users } from 'lucide-react';
import { PortalShell } from '@/components/navigation/PortalShell';

const NAV_ITEMS = [
  { to: '/admin', label: 'Operations', icon: BarChart3, end: true },
  { to: '/admin/bookings', label: 'Bookings', icon: ClipboardList },
  { to: '/admin/drivers', label: 'Drivers & KYC', icon: Users },
  { to: '/admin/vehicles', label: 'Fleet & Vehicles', icon: Truck },
  { to: '/admin/pricing', label: 'Fare Rules', icon: DollarSign },
  { to: '/admin/audit', label: 'Security & Audit', icon: ShieldCheck },
];

export function AdminLayout() {
  return (
    <PortalShell portalName="Super Admin Operations" roleLabel="SUPER_ADMIN" navItems={NAV_ITEMS} tone="dark">
      <Outlet />
    </PortalShell>
  );
}
