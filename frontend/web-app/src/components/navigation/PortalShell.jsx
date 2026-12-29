import { NavLink, Link, useNavigate } from 'react-router-dom';
import { LogOut, Settings } from 'lucide-react';
import { BrandMark } from '@/components/common/BrandMark';
import { StatusBadge } from '@/components/common/StatusBadge';
import {
  IS_DEV_DIRECT_PORTAL_MODE,
  LOCAL_ADMIN_DASHBOARD_PREVIEW,
  ROUTES,
} from '@/constants/appConstants';
import { cn } from '@/utils/formatters';
import { useAuth } from '@/hooks/useAuth';

const PORTAL_SWITCH_TARGETS = [
  { role: 'CUSTOMER', label: 'Customer', to: ROUTES.CUSTOMER },
  { role: 'DRIVER', label: 'Driver', to: ROUTES.DRIVER },
  { role: 'SUPER_ADMIN', label: 'Super Admin', to: ROUTES.SUPER_ADMIN_DASHBOARD },
];

export function PortalShell({
  portalName,
  roleLabel,
  navItems,
  settingsPath,
  tone = 'light',
  accentBadge = 'Foundation Shell',
  showPortalSwitcher = true,
  stickySidebar = false,
  children,
}) {
  const { user, isAuthenticated, role, signOut } = useAuth();
  const isDark = tone === 'dark';
  const navigate = useNavigate();

  const handleSignOut = async () => {
    await signOut();
    navigate(ROUTES.LOGIN, { replace: true });
  };

  const isLocalAdminDashboardPreview =
    LOCAL_ADMIN_DASHBOARD_PREVIEW &&
    roleLabel === 'SUPER_ADMIN' &&
    !(isAuthenticated && role === 'SUPER_ADMIN') &&
    typeof window !== 'undefined' &&
    window.location.pathname === ROUTES.SUPER_ADMIN_DASHBOARD;
  const otherPortals = PORTAL_SWITCH_TARGETS.filter((target) => target.role !== roleLabel);
  const resolvedBadge =
    isLocalAdminDashboardPreview
      ? 'LOCAL DASHBOARD PREVIEW'
      : IS_DEV_DIRECT_PORTAL_MODE && (accentBadge === 'RBAC Enforced' || accentBadge === 'LOCAL DEMO MODE')
      ? 'LOCAL DEMO MODE'
      : IS_DEV_DIRECT_PORTAL_MODE && accentBadge === 'Foundation Shell'
        ? 'LOCAL DEMO MODE'
        : accentBadge;

  return (
    <div className="flex min-h-screen flex-col bg-slate-50 lg:flex-row">
      <aside
        className={cn(
          'flex w-full flex-col border-b lg:w-64 lg:shrink-0 lg:border-b-0 lg:border-r',
          stickySidebar && 'lg:sticky lg:top-0 lg:h-screen',
          isDark
            ? 'border-brand-800/60 bg-brand-950 text-slate-200'
            : 'border-slate-200 bg-white text-slate-800'
        )}
      >
        <div className="flex items-center justify-between px-5 py-4 lg:block">
          <Link to="/" className="inline-flex">
            <BrandMark tone={isDark ? 'light' : 'dark'} />
          </Link>
          <div className="mt-0 lg:mt-4">
            <StatusBadge tone={isDark ? 'info' : 'neutral'}>{roleLabel}</StatusBadge>
          </div>
        </div>

        <nav
          aria-label={`${portalName} navigation`}
          className={cn(
            'flex gap-1 overflow-x-auto px-3 pb-3 lg:flex-1 lg:flex-col lg:px-3 lg:py-2',
            stickySidebar && 'lg:overflow-y-auto'
          )}
        >
          {navItems.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              className={({ isActive }) =>
                cn(
                  'inline-flex shrink-0 items-center gap-2.5 rounded-lg px-3 py-2 text-sm font-medium transition',
                  isActive
                    ? isDark
                      ? 'bg-brand-600 text-white shadow-sm'
                      : 'bg-brand-50 text-brand-700'
                    : isDark
                      ? 'text-slate-300 hover:bg-brand-900 hover:text-white'
                      : 'text-slate-600 hover:bg-slate-100 hover:text-brand-900'
                )
              }
            >
              {Icon && <Icon className="h-4 w-4" />}
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div
          className={cn(
            'hidden space-y-2.5 border-t px-5 py-4 text-xs lg:block',
            isDark ? 'border-brand-800/60 text-slate-400' : 'border-slate-200 text-slate-500'
          )}
        >
          {showPortalSwitcher && (
            <>
              <Link
                to={ROUTES.HOME}
                className={cn(
                  'block font-medium hover:underline',
                  isDark ? 'text-slate-200' : 'text-brand-900'
                )}
              >
                ← Switch portal
              </Link>
              <div className="flex flex-wrap gap-1.5">
                {otherPortals.map((target) => (
                  <Link
                    key={target.role}
                    to={target.to}
                    className={cn(
                      'rounded-md border px-2 py-1 text-[11px] font-medium transition',
                      isDark
                        ? 'border-brand-800 text-slate-300 hover:border-brand-600 hover:text-white'
                        : 'border-slate-200 text-slate-600 hover:border-brand-600 hover:text-brand-900'
                    )}
                  >
                    {target.label}
                  </Link>
                ))}
              </div>
            </>
          )}
          <p className="text-[11px] opacity-80">PARCEL MITHRA · Bengaluru, India</p>
        </div>
      </aside>

      <div className="flex flex-1 flex-col">
        <header className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 bg-white px-6 py-4">
          <div>
            <h1 className="font-display text-lg font-bold text-brand-900">{portalName}</h1>
            <p className="text-xs text-slate-500">
              {isAuthenticated && user?.email
                ? `Signed in as ${user.email}`
                : isLocalAdminDashboardPreview
                ? 'Local dashboard preview · Live data and privileged operations require an authenticated SUPER_ADMIN session.'
                : IS_DEV_DIRECT_PORTAL_MODE
                ? 'Local development direct navigation · Protected backend APIs remain secured.'
                : 'Role-based portal workspace · Protected backend APIs validate JWT.'}
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {showPortalSwitcher && (
              <Link
                to={ROUTES.HOME}
                className="text-xs font-medium text-brand-900 hover:underline lg:hidden"
              >
                ← Switch portal
              </Link>
            )}
            <StatusBadge tone={isAuthenticated ? 'success' : IS_DEV_DIRECT_PORTAL_MODE || isLocalAdminDashboardPreview ? 'info' : 'warning'}>
              {isAuthenticated ? 'Authenticated' : resolvedBadge}
            </StatusBadge>
            {settingsPath && (
              <Link
                to={settingsPath}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 transition hover:bg-slate-50 hover:text-brand-900"
              >
                <Settings className="h-3.5 w-3.5" />
                Settings
              </Link>
            )}
            {isAuthenticated && (
              <button
                type="button"
                onClick={handleSignOut}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 transition hover:border-rose-200 hover:bg-rose-50 hover:text-rose-700"
              >
                <LogOut className="h-3.5 w-3.5" />
                Sign out
              </button>
            )}
          </div>
        </header>

        <main className="flex-1 p-6">{children}</main>

        <footer className="border-t border-slate-200 bg-white px-6 py-3 text-xs text-slate-500">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span>Parcel Mithra — Move Smarter. Deliver Better.</span>
            <span>Bengaluru, Karnataka, India</span>
          </div>
        </footer>
      </div>
    </div>
  );
}
