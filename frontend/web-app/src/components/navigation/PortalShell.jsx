import { NavLink, Link, useLocation, useNavigate } from 'react-router-dom';
import { useState } from 'react';
import { ChevronDown, LogOut, Menu, Settings, X } from 'lucide-react';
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
  navGroups,
  settingsPath,
  headerExtras = null,
  mobileBottomNav = null,
  tone = 'light',
  accentBadge = 'Foundation Shell',
  showPortalSwitcher = true,
  stickySidebar = false,
  headerSlot = null,
  children,
}) {
  const { user, isAuthenticated, role, signOut } = useAuth();
  const isDark = tone === 'dark';
  const navigate = useNavigate();
  const location = useLocation();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [openGroups, setOpenGroups] = useState(() => {
    const initial = {};
    if (Array.isArray(navGroups)) {
      navGroups.forEach((g) => { initial[g.key] = true; });
    }
    return initial;
  });

  const handleSignOut = async () => {
    await signOut();
    navigate(ROUTES.LOGIN, { replace: true });
  };

  const toggleGroup = (key) => {
    setOpenGroups((prev) => ({ ...prev, [key]: !prev[key] }));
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

  const renderLink = ({ to, label, icon: Icon, end, badge }) => (
    <NavLink
      key={to}
      to={to}
      end={end}
      onClick={() => setMobileOpen(false)}
      className={({ isActive }) =>
        cn(
          'inline-flex shrink-0 items-center justify-between gap-2 rounded-lg px-3 py-2 text-sm font-medium transition lg:w-full',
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
      <span className="inline-flex min-w-0 items-center gap-2.5">
        {Icon && <Icon className="h-4 w-4 shrink-0" />}
        <span className="truncate">{label}</span>
      </span>
      {badge > 0 && (
        <span
          aria-label={`${badge} unread`}
          className={cn(
            'inline-flex min-w-[20px] shrink-0 items-center justify-center rounded-full px-1.5 py-0.5 text-[10px] font-bold leading-none',
            isDark ? 'bg-rose-500 text-white' : 'bg-brand-600 text-white'
          )}
        >
          {badge > 99 ? '99+' : badge}
        </span>
      )}
    </NavLink>
  );

  const hasGroups = Array.isArray(navGroups) && navGroups.length > 0;

  return (
    <div className="flex min-h-screen flex-col bg-slate-50 lg:flex-row">
      {/* Mobile backdrop */}
      {hasGroups && mobileOpen && (
        <div
          className="fixed inset-0 z-40 bg-slate-950/50 lg:hidden"
          onClick={() => setMobileOpen(false)}
          aria-hidden="true"
        />
      )}

      <aside
        className={cn(
          'flex flex-col border-b lg:w-64 lg:shrink-0 lg:border-b-0 lg:border-r',
          hasGroups
            ? cn(
                'fixed inset-y-0 left-0 z-50 w-72 transform transition-transform duration-200 lg:static lg:translate-x-0',
                mobileOpen
                  ? 'visible translate-x-0'
                  : 'invisible pointer-events-none -translate-x-full lg:visible lg:pointer-events-auto'
              )
            : 'w-full',
          (stickySidebar || hasGroups) && 'lg:sticky lg:top-0 lg:h-screen',
          isDark
            ? 'border-brand-800/60 bg-brand-950 text-slate-200'
            : 'border-slate-200 bg-white text-slate-800'
        )}
      >
        <div className="flex items-center justify-between overflow-hidden px-4 py-4 lg:block lg:px-5">
          <Link to="/" className="inline-flex max-w-full overflow-hidden">
            <BrandMark
              tone={isDark ? 'light' : 'dark'}
              size="sm"
              subtitle={isDark ? 'COMMAND CENTRE' : undefined}
            />
          </Link>
          <div className="flex items-center gap-2 lg:mt-4">
            <StatusBadge tone={isDark ? 'info' : 'neutral'}>{roleLabel}</StatusBadge>
            {hasGroups && (
              <button
                type="button"
                aria-label="Close sidebar"
                onClick={() => setMobileOpen(false)}
                className="rounded-lg p-1 text-slate-300 hover:bg-brand-900 lg:hidden"
              >
                <X className="h-4 w-4" />
              </button>
            )}
          </div>
        </div>

        <nav
          aria-label={`${portalName} navigation`}
          className={cn(
            hasGroups
              ? 'flex-1 space-y-2 overflow-y-auto px-3 py-2'
              : 'flex gap-1 overflow-x-auto px-3 pb-3 lg:flex-1 lg:flex-col lg:px-3 lg:py-2',
            stickySidebar && !hasGroups && 'lg:overflow-y-auto'
          )}
        >
          {hasGroups
            ? navGroups.map((group) => {
                const isOpen = openGroups[group.key] !== false;
                const groupActive = group.items.some((i) => location.pathname.startsWith(i.to));
                return (
                  <div key={group.key} className="space-y-1">
                    <button
                      type="button"
                      onClick={() => toggleGroup(group.key)}
                      aria-expanded={isOpen}
                      className={cn(
                        'flex w-full items-center justify-between rounded-md px-2.5 py-1.5 text-[11px] font-semibold uppercase tracking-wider transition',
                        isDark
                          ? groupActive
                            ? 'text-blue-300'
                            : 'text-slate-400 hover:text-slate-200'
                          : 'text-slate-500 hover:text-slate-800'
                      )}
                    >
                      <span>{group.label}</span>
                      <ChevronDown
                        className={cn('h-3.5 w-3.5 transition-transform', isOpen ? 'rotate-0' : '-rotate-90')}
                      />
                    </button>
                    {isOpen && <div className="space-y-0.5 pl-0.5">{group.items.map(renderLink)}</div>}
                  </div>
                );
              })
            : (navItems || []).map(renderLink)}
        </nav>

        <div
          className={cn(
            'space-y-2.5 border-t px-5 py-4 text-xs',
            !hasGroups && 'hidden lg:block',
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

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 bg-white px-4 py-3.5 sm:px-6">
          <div className="flex items-center gap-3">
            {hasGroups && (
              <button
                type="button"
                aria-label="Open menu"
                onClick={() => setMobileOpen(true)}
                className="rounded-lg border border-slate-200 p-2 text-slate-700 hover:bg-slate-50 lg:hidden"
              >
                <Menu className="h-4 w-4" />
              </button>
            )}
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
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {headerExtras}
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
            {headerSlot}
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

        <main className={cn('min-w-0 flex-1 overflow-x-hidden p-4 sm:p-6', mobileBottomNav ? 'pb-20 lg:pb-6' : '')}>
          {children}
        </main>

        {mobileBottomNav}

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
