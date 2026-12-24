import { NavLink, Link } from 'react-router-dom';
import { BrandMark } from '@/components/common/BrandMark';
import { StatusBadge } from '@/components/common/StatusBadge';
import { cn } from '@/utils/formatters';

export function PortalShell({
  portalName,
  roleLabel,
  navItems,
  tone = 'light',
  accentBadge = 'Foundation Shell',
  children,
}) {
  const isDark = tone === 'dark';

  return (
    <div className="flex min-h-screen flex-col bg-slate-50 lg:flex-row">
      <aside
        className={cn(
          'flex w-full flex-col border-b lg:w-64 lg:border-b-0 lg:border-r',
          isDark
            ? 'border-[#102B6B] bg-[#071330] text-slate-200'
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

        <nav className="flex gap-1 overflow-x-auto px-3 pb-3 lg:flex-1 lg:flex-col lg:px-3 lg:py-2">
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
            'hidden space-y-2 border-t px-5 py-4 text-xs lg:block',
            isDark ? 'border-brand-800/60 text-slate-400' : 'border-slate-200 text-slate-500'
          )}
        >
          <Link
            to="/"
            className={cn(
              'block font-medium hover:underline',
              isDark ? 'text-slate-200' : 'text-brand-900'
            )}
          >
            ← Switch portal
          </Link>
          <p className="text-[11px] opacity-80">PARCEL MITHRA · Bengaluru, India</p>
        </div>
      </aside>

      <div className="flex flex-1 flex-col">
        <header className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 bg-white px-6 py-4">
          <div>
            <h1 className="font-display text-lg font-bold text-brand-900">{portalName}</h1>
            <p className="text-xs text-slate-500">
              Auth enforcement activates once Supabase Auth variables are configured.
            </p>
          </div>
          <StatusBadge tone="warning">{accentBadge}</StatusBadge>
        </header>

        <main className="flex-1 p-6">{children}</main>

        <footer className="border-t border-slate-200 bg-white px-6 py-3 text-xs text-slate-500">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span>PARCEL MITHRA — Move Smarter. Deliver Better.</span>
            <span>Bengaluru, Karnataka, India</span>
          </div>
        </footer>
      </div>
    </div>
  );
}
