import { Link, Outlet } from 'react-router-dom';
import { useMemo } from 'react';
import {
  Activity,
  BarChart3,
  Bell,
  Bike,
  ClipboardList,
  CreditCard,
  FileBarChart2,
  FileCheck2,
  IndianRupee,
  Layers,
  LifeBuoy,
  MapPin,
  Navigation,
  Settings,
  ShieldAlert,
  UserCheck,
  UserCog,
  Users,
  Wallet,
} from 'lucide-react';
import { PortalShell } from '@/components/navigation/PortalShell';
import { LOCAL_DEMO_MODE, ROUTES } from '@/constants/appConstants';
import { AdminToastProvider } from '@/modules/admin/components/AdminToast';
import { AdminRealtimeProvider, useAdminRealtime } from '@/modules/admin/context/AdminRealtimeContext';

const NAV_GROUPS = [
  {
    key: 'overview',
    label: 'Command Centre',
    items: [
      { to: ROUTES.SUPER_ADMIN_DASHBOARD, label: 'Dashboard Overview', icon: BarChart3 },
      { to: ROUTES.SUPER_ADMIN_LIVE_TRACKING, label: 'Live Tracking', icon: Navigation },
    ],
  },
  {
    key: 'people',
    label: 'People & Fleet',
    items: [
      { to: ROUTES.SUPER_ADMIN_USERS, label: 'User Management', icon: Users },
      { to: ROUTES.SUPER_ADMIN_CUSTOMERS, label: 'Customers', icon: UserCheck },
      { to: ROUTES.SUPER_ADMIN_DRIVERS, label: 'Agent Management', icon: UserCog },
      { to: ROUTES.SUPER_ADMIN_KYC, label: 'KYC Verification', icon: FileCheck2 },
      { to: ROUTES.SUPER_ADMIN_VEHICLES, label: 'Two-Wheelers', icon: Bike },
    ],
  },
  {
    key: 'operations',
    label: 'Operations & Config',
    items: [
      { to: ROUTES.SUPER_ADMIN_BOOKINGS, label: 'Bookings', icon: ClipboardList },
      { to: ROUTES.SUPER_ADMIN_PRICING, label: 'Pricing & Fares', icon: IndianRupee },
      { to: ROUTES.SUPER_ADMIN_ZONES, label: 'Service Zones', icon: MapPin },
      { to: ROUTES.SUPER_ADMIN_CATEGORIES, label: 'Vehicle Categories', icon: Layers },
    ],
  },
  {
    key: 'finance',
    label: 'Finance & Payouts',
    items: [
      { to: ROUTES.SUPER_ADMIN_PAYMENTS, label: 'Payments & Refunds', icon: CreditCard },
      { to: ROUTES.SUPER_ADMIN_PAYOUTS, label: 'Agent Earnings', icon: Wallet },
      { to: ROUTES.SUPER_ADMIN_REPORTS, label: 'Reports & Analytics', icon: FileBarChart2 },
    ],
  },
  {
    key: 'governance',
    label: 'Support & Governance',
    items: [
      { to: ROUTES.SUPER_ADMIN_SUPPORT, label: 'Support & Disputes', icon: LifeBuoy },
      { to: ROUTES.SUPER_ADMIN_NOTIFICATIONS, label: 'Notifications', icon: Bell },
      { to: ROUTES.SUPER_ADMIN_AUDIT_LOGS, label: 'Audit Logs', icon: ShieldAlert },
      { to: ROUTES.SUPER_ADMIN_SETTINGS, label: 'System Settings', icon: Settings },
      { to: ROUTES.SUPER_ADMIN_PROFILE, label: 'Profile & Security', icon: Activity },
    ],
  },
];

function AdminLayoutShell() {
  const { unreadCount, connected } = useAdminRealtime();
  const navGroups = useMemo(
    () =>
      NAV_GROUPS.map((group) =>
        group.key === 'governance'
          ? {
              ...group,
              items: group.items.map((item) =>
                item.to === ROUTES.SUPER_ADMIN_NOTIFICATIONS
                  ? { ...item, badge: unreadCount }
                  : item
              ),
            }
          : group
      ),
    [unreadCount]
  );

  const headerSlot = (
    <Link
      to={ROUTES.SUPER_ADMIN_NOTIFICATIONS}
      aria-label={`Notifications (${unreadCount} unread)`}
      className="relative inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 transition hover:bg-slate-50 hover:text-brand-900"
    >
      <Bell className="h-3.5 w-3.5" />
      <span
        title={connected ? 'Live updates connected' : 'Polling fallback active'}
        className={`h-2 w-2 rounded-full ${connected ? 'bg-emerald-500' : 'bg-amber-400'}`}
      />
      {unreadCount > 0 && (
        <span className="inline-flex min-w-[18px] items-center justify-center rounded-full bg-rose-600 px-1 py-0.5 text-[10px] font-bold leading-none text-white">
          {unreadCount > 99 ? '99+' : unreadCount}
        </span>
      )}
    </Link>
  );

  return (
    <PortalShell
      portalName="PARCEL MITHRA — Super Admin"
      roleLabel="SUPER_ADMIN"
      navGroups={navGroups}
      settingsPath={ROUTES.SUPER_ADMIN_SETTINGS}
      tone="dark"
      stickySidebar
      headerSlot={headerSlot}
      accentBadge={LOCAL_DEMO_MODE ? 'LOCAL DEMO MODE' : 'RBAC Enforced'}
    >
      <Outlet />
    </PortalShell>
  );
}

export function AdminLayout() {
  return (
    <AdminToastProvider>
      <AdminRealtimeProvider>
        <AdminLayoutShell />
      </AdminRealtimeProvider>
    </AdminToastProvider>
  );
}
