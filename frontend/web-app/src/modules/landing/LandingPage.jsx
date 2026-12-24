import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowRight,
  CheckCircle2,
  MapPinned,
  RefreshCw,
  ShieldCheck,
  Truck,
  UserCheck,
  XCircle,
} from 'lucide-react';
import { BrandMark } from '@/components/common/BrandMark';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { fetchHealthStatus } from '@/services/api/healthService';
import { formatErrorMessage } from '@/utils/formatters';
import { ROUTES } from '@/constants/appConstants';

const PORTALS = [
  {
    title: 'Customer Portal',
    role: 'CUSTOMER',
    description:
      'On-demand mini-trucks, two-wheelers, and pickups across Bengaluru with upfront fare estimation and live tracking.',
    to: ROUTES.CUSTOMER,
    icon: Truck,
  },
  {
    title: 'Driver Partner Portal',
    role: 'DRIVER',
    description:
      'Manage availability, vehicle compliance, trip dispatch requests, and verified payout ledgers.',
    to: ROUTES.DRIVER,
    icon: UserCheck,
  },
  {
    title: 'Super Admin Portal',
    role: 'SUPER_ADMIN',
    description:
      'Fleet oversight, driver KYC approval, fare rule configuration, booking operations, and audit visibility.',
    to: ROUTES.ADMIN,
    icon: ShieldCheck,
  },
];

const HIGHLIGHTS = [
  { label: 'Launch Market', value: 'Bengaluru, Karnataka' },
  { label: 'Platform Architecture', value: 'Java 21 · Spring Boot · React' },
  { label: 'Access Control', value: '3 Role-Isolated Portals' },
];

export function LandingPage() {
  const [health, setHealth] = useState({ state: 'loading', data: null, error: null });

  const checkHealth = async () => {
    setHealth({ state: 'loading', data: null, error: null });
    try {
      const response = await fetchHealthStatus();
      setHealth({ state: 'up', data: response.data, error: null });
    } catch (err) {
      setHealth({ state: 'down', data: null, error: formatErrorMessage(err) });
    }
  };

  useEffect(() => {
    checkHealth();
  }, []);

  return (
    <div className="flex min-h-screen flex-col bg-slate-50">
      <header className="sticky top-0 z-20 border-b border-slate-200/80 bg-white/95 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-between px-6 py-4">
          <Link to={ROUTES.HOME} className="inline-flex">
            <BrandMark />
          </Link>
          <div className="flex items-center gap-3">
            <Link to={ROUTES.LOGIN}>
              <Button variant="ghost" size="sm">
                Sign in
              </Button>
            </Link>
            <Link to={ROUTES.REGISTER}>
              <Button size="sm">Get started</Button>
            </Link>
          </div>
        </div>
      </header>

      <main className="flex-1">
        {/* Hero Band */}
        <section className="relative overflow-hidden border-b border-slate-200 bg-gradient-to-br from-brand-950 via-brand-900 to-brand-800 text-white">
          <div className="pointer-events-none absolute -right-24 -top-24 h-80 w-80 rounded-full bg-brand-600/20 blur-3xl" />
          <div className="mx-auto max-w-6xl px-6 py-16 lg:py-20">
            <div className="grid gap-10 lg:grid-cols-12 lg:items-center">
              <div className="lg:col-span-7">
                <span className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-1 text-xs font-medium text-brand-100 ring-1 ring-inset ring-white/20">
                  <span className="h-1.5 w-1.5 rounded-full bg-brand-400" />
                  Bengaluru, Karnataka · Project Foundation
                </span>
                <h1 className="mt-5 font-display text-4xl font-extrabold tracking-tight text-white sm:text-5xl">
                  Move Smarter.
                  <span className="block text-brand-400">Deliver Better.</span>
                </h1>
                <p className="mt-5 max-w-2xl text-base leading-relaxed text-slate-200 sm:text-lg">
                  MOVORA is a smart urban logistics and transportation platform connecting
                  customers, verified drivers, and fleet operators across Bengaluru — built to
                  scale across Indian cities.
                </p>
                <div className="mt-8 flex flex-wrap gap-3">
                  <Link to={ROUTES.CUSTOMER}>
                    <Button size="lg">
                      Explore Customer Portal
                      <ArrowRight className="h-4 w-4" />
                    </Button>
                  </Link>
                  <Link to={ROUTES.ADMIN}>
                    <Button
                      variant="outline"
                      size="lg"
                      className="border-white/25 bg-white/10 text-white hover:bg-white/20"
                    >
                      Open Admin Console
                    </Button>
                  </Link>
                </div>

                <dl className="mt-10 grid grid-cols-1 gap-4 border-t border-white/15 pt-6 sm:grid-cols-3">
                  {HIGHLIGHTS.map((item) => (
                    <div key={item.label}>
                      <dt className="text-[11px] font-medium uppercase tracking-wider text-brand-200">
                        {item.label}
                      </dt>
                      <dd className="mt-1 text-sm font-semibold text-white">{item.value}</dd>
                    </div>
                  ))}
                </dl>
              </div>

              <div className="lg:col-span-5">
                <div className="rounded-2xl border border-white/15 bg-white p-6 text-slate-900 shadow-xl">
                  <div className="flex items-center justify-between">
                    <div className="flex items-center gap-2">
                      <MapPinned className="h-4 w-4 text-brand-600" />
                      <h2 className="font-display text-sm font-bold text-brand-900">
                        Backend Connectivity Check
                      </h2>
                    </div>
                    <button
                      type="button"
                      onClick={checkHealth}
                      className="inline-flex items-center gap-1 rounded-md px-2 py-1 text-xs font-medium text-slate-600 hover:bg-slate-100"
                    >
                      <RefreshCw className="h-3.5 w-3.5" />
                      Retry
                    </button>
                  </div>
                  <p className="mt-1 text-xs text-slate-500">Live probe to GET /api/v1/health</p>

                  <div className="mt-5 rounded-xl bg-slate-50 p-4 ring-1 ring-inset ring-slate-200/80">
                    {health.state === 'loading' && (
                      <p className="text-sm text-slate-600">Checking Spring Boot API…</p>
                    )}

                    {health.state === 'up' && health.data && (
                      <div className="space-y-3">
                        <div className="flex items-center gap-2 text-emerald-700">
                          <CheckCircle2 className="h-4 w-4" />
                          <span className="text-sm font-semibold">{health.data.service} is UP</span>
                        </div>
                        <dl className="grid grid-cols-2 gap-3 text-xs">
                          <div>
                            <dt className="text-slate-500">API Version</dt>
                            <dd className="mt-0.5 font-medium text-slate-900 tabular-nums">
                              {health.data.version}
                            </dd>
                          </div>
                          <div>
                            <dt className="text-slate-500">Database</dt>
                            <dd className="mt-0.5 font-medium text-slate-900">
                              {health.data.databaseStatus}
                            </dd>
                          </div>
                          <div>
                            <dt className="text-slate-500">JWT Auth</dt>
                            <dd className="mt-0.5 font-medium text-slate-900">
                              {health.data.authStatus}
                            </dd>
                          </div>
                          <div>
                            <dt className="text-slate-500">Profiles</dt>
                            <dd className="mt-0.5 font-medium text-slate-900">
                              {health.data.activeProfiles?.join(', ') || 'default'}
                            </dd>
                          </div>
                        </dl>
                      </div>
                    )}

                    {health.state === 'down' && (
                      <div className="space-y-2">
                        <div className="flex items-center gap-2 text-rose-700">
                          <XCircle className="h-4 w-4" />
                          <span className="text-sm font-semibold">API unreachable</span>
                        </div>
                        <p className="text-xs text-slate-600">{health.error}</p>
                      </div>
                    )}
                  </div>
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* Portals Section */}
        <section className="mx-auto max-w-6xl px-6 py-16">
          <div className="mb-8 flex flex-wrap items-baseline justify-between gap-2">
            <div>
              <h2 className="font-display text-2xl font-bold text-brand-900">
                Role-Based MOVORA Portals
              </h2>
              <p className="mt-1 text-sm text-slate-600">
                Dedicated workspaces engineered for shippers, fleet partners, and operations teams.
              </p>
            </div>
            <StatusBadge tone="info">Independent layouts &amp; route guards</StatusBadge>
          </div>

          <div className="grid gap-6 md:grid-cols-3">
            {PORTALS.map(({ title, role, description, to, icon: Icon }) => (
              <Link
                key={role}
                to={to}
                className="group flex flex-col rounded-2xl border border-slate-200 bg-white p-6 shadow-sm transition hover:border-brand-400 hover:shadow-md"
              >
                <div className="flex items-center justify-between">
                  <span className="inline-flex h-11 w-11 items-center justify-center rounded-xl bg-brand-50 text-brand-600 ring-1 ring-inset ring-brand-100">
                    <Icon className="h-5 w-5" />
                  </span>
                  <StatusBadge>{role}</StatusBadge>
                </div>
                <h3 className="mt-5 font-display text-lg font-bold text-brand-900">{title}</h3>
                <p className="mt-2 flex-1 text-sm leading-relaxed text-slate-600">{description}</p>
                <span className="mt-5 inline-flex items-center gap-1.5 text-sm font-semibold text-brand-600 transition-all group-hover:gap-2">
                  Open portal shell
                  <ArrowRight className="h-4 w-4" />
                </span>
              </Link>
            ))}
          </div>
        </section>
      </main>

      <footer className="border-t border-slate-200 bg-white">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-4 px-6 py-6 text-xs text-slate-500">
          <BrandMark size="sm" subtitle="Move Smarter. Deliver Better." />
          <div className="text-right">
            <p className="font-medium text-brand-900">
              Smart Urban Logistics &amp; Transportation Platform
            </p>
            <p className="mt-0.5">© 2026 MOVORA · Bengaluru, Karnataka, India</p>
          </div>
        </div>
      </footer>
    </div>
  );
}
