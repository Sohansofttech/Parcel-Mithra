import { Outlet } from 'react-router-dom';
import {
  BarChart3,
  Bell,
  Bike,
  ClipboardList,
  FileCheck2,
  Layers,
  LifeBuoy,
  MapPin,
  Settings,
  UserCog,
  Users,
} from 'lucide-react';
import { PortalShell } from '@/components/navigation/PortalShell';
import { LOCAL_DEMO_MODE, ROUTES } from '@/constants/appConstants';

const NAV_ITEMS = [
  { to: ROUTES.SUPER_ADMIN_DASHBOARD, label: 'Dashboard', icon: BarChart3 },
  { to: ROUTES.SUPER_ADMIN_CUSTOMERS, label: 'Customers', icon: Users },
  { to: ROUTES.SUPER_ADMIN_DRIVERS, label: 'Drivers', icon: UserCog },
  { to: ROUTES.SUPER_ADMIN_VEHICLES, label: 'Two-Wheelers', icon: Bike },
  { to: ROUTES.SUPER_ADMIN_BOOKINGS, label: 'Bookings', icon: ClipboardList },
  { to: ROUTES.SUPER_ADMIN_KYC, label: 'KYC Centre', icon: FileCheck2 },
  { to: ROUTES.SUPER_ADMIN_ZONES, label: 'Service Zones', icon: MapPin },
  { to: ROUTES.SUPER_ADMIN_CATEGORIES, label: 'Vehicle Categories', icon: Layers },
  { to: ROUTES.SUPER_ADMIN_SUPPORT, label: 'Support & Disputes', icon: LifeBuoy },
  { to: ROUTES.SUPER_ADMIN_NOTIFICATIONS, label: 'Notifications', icon: Bell },
  { to: ROUTES.SUPER_ADMIN_SETTINGS, label: 'Settings', icon: Settings },
  { to: ROUTES.SUPER_ADMIN_PROFILE, label: 'Profile & Security', icon: UserCog },
];

export function AdminLayout() {
  return (
    <PortalShell
      portalName="PARCEL MITHRA — Super Admin"
      roleLabel="SUPER_ADMIN"
      navItems={NAV_ITEMS}
      settingsPath={ROUTES.SUPER_ADMIN_SETTINGS}
      tone="dark"
      accentBadge={LOCAL_DEMO_MODE ? 'LOCAL DEMO MODE' : 'RBAC Enforced'}
    >
      <Outlet />
    </PortalShell>
  );
}
