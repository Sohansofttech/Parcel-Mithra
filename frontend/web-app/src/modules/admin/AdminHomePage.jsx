import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Activity,
  AlertTriangle,
  BarChart3,
  CheckCircle2,
  ClipboardList,
  CreditCard,
  FileCheck2,
  IndianRupee,
  RefreshCw,
  RotateCcw,
  ShieldAlert,
  Truck,
  UserCheck,
  UserPlus,
  Users,
  Wallet,
  XCircle,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { useAuth } from '@/hooks/useAuth';
import { adminApi } from '@/services/api/adminService';
import {
  IS_DEV_DIRECT_PORTAL_MODE,
  LOCAL_ADMIN_DASHBOARD_PREVIEW,
  ROUTES,
} from '@/constants/appConstants';
import { formatCurrencyINR, formatDateTime, formatErrorMessage, formatNumber } from '@/utils/formatters';
import { ApiErrorBanner, KpiCard, PageHeader } from './components/AdminUi';
import { DualLineSparkChart, MiniBarChart, RevenueBarChart, StatusDistributionBars } from './components/AdminCharts';
import { useAdminRealtime } from './context/AdminRealtimeContext';

function dashboardPayload(response) {
  // adminApi returns the Spring ApiResponse envelope. Accept the DTO directly as
  // well for compatible API gateways, but never treat an empty success envelope
  // as dashboard data (that used to hide every KPI without showing an error).
  if (response?.success === true && Object.prototype.hasOwnProperty.call(response, 'data')) {
    return response.data;
  }
  if (response?.data && typeof response.data === 'object') {
    if (response.data.success === true && Object.prototype.hasOwnProperty.call(response.data, 'data')) {
      return response.data.data;
    }
    return response.data;
  }
  if (response && typeof response === 'object' && response.success !== true) {
    return response;
  }
  return null;
}

const listOrEmpty = (value) => (Array.isArray(value) ? value : []);

export function AdminHomePage() {
  const { accessToken, role, isAuthConfigured, loading: authLoading } = useAuth();
  const { refreshVersion } = useAdminRealtime();
  const lastRefreshVersionRef = useRef(refreshVersion);
  const hasSuperAdminSession = Boolean(accessToken && role === 'SUPER_ADMIN');
  const localPreview = LOCAL_ADMIN_DASHBOARD_PREVIEW && !hasSuperAdminSession;
  const useDevEndpoint = localPreview || (IS_DEV_DIRECT_PORTAL_MODE && !hasSuperAdminSession);

  const [days, setDays] = useState(14);
  const [overview, setOverview] = useState(null);
  const [devSummary, setDevSummary] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      if (useDevEndpoint) {
        const res = await adminApi.getDevDashboard(signal);
        const payload = dashboardPayload(res);
        if (!payload || typeof payload !== 'object' || Array.isArray(payload) || Object.keys(payload).length === 0) {
          throw new Error('The local dashboard API returned no metrics. Check the backend response and try again.');
        }
        setDevSummary(payload);
        setOverview(null);
      } else {
        const res = await adminApi.getDashboardOverview({ days }, signal);
        const payload = dashboardPayload(res);
        if (!payload || typeof payload !== 'object' || Array.isArray(payload) || Object.keys(payload).length === 0) {
          throw new Error('The dashboard API returned no metrics. Check the Spring Boot response and try again.');
        }
        setOverview(payload);
        setDevSummary(null);
      }
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(
        useDevEndpoint && err.response?.status === 401
          ? 'The local dashboard preview endpoint was rejected. Confirm the backend is running with SPRING_PROFILES_ACTIVE=dev-db and LOCAL_SUPER_ADMIN_PREVIEW_ENABLED=true.'
          : formatErrorMessage(err)
      );
      setOverview(null);
      setDevSummary(null);
    } finally {
      setLoading(false);
    }
  }, [useDevEndpoint, days]);

  useEffect(() => {
    if (authLoading) return undefined;
    if (!localPreview && !IS_DEV_DIRECT_PORTAL_MODE && !hasSuperAdminSession) {
      setError(
        !isAuthConfigured
          ? 'Supabase Auth is not configured. Set VITE_SUPABASE_URL and VITE_SUPABASE_PUBLISHABLE_KEY in frontend/web-app/.env and sign in as SUPER_ADMIN.'
          : role
            ? 'A SUPER_ADMIN session is required to access the Command Centre.'
            : 'Authentication required. Please sign in with a SUPER_ADMIN account.'
      );
      setLoading(false);
      return undefined;
    }
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [authLoading, isAuthConfigured, hasSuperAdminSession, role, localPreview, load]);

  // Auto-refresh live KPIs & tables whenever the backend pushes a committed operational event
  useEffect(() => {
    if (refreshVersion === lastRefreshVersionRef.current) return undefined;
    lastRefreshVersionRef.current = refreshVersion;
    if (authLoading || (!localPreview && !IS_DEV_DIRECT_PORTAL_MODE && !hasSuperAdminSession)) {
      return undefined;
    }
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [refreshVersion, authLoading, localPreview, hasSuperAdminSession, load]);

  const d = overview;
  const countMetric = (value) => formatNumber(value ?? 0);
  const currencyMetric = (value) => formatCurrencyINR(value ?? 0);
  const trendSeries = listOrEmpty(d?.trendSeries);
  const bookingStatusDistribution = listOrEmpty(d?.bookingStatusDistribution);
  const recentBookings = listOrEmpty(d?.recentBookings);
  const recentPayments = listOrEmpty(d?.recentPayments);
  const recentRegistrations = listOrEmpty(d?.recentRegistrations);
  const pendingApprovals = listOrEmpty(d?.pendingApprovals);
  const recentAdminActivity = listOrEmpty(d?.recentAdminActivity);
  const rangeRevenueTotal = trendSeries.reduce((sum, item) => sum + Number(item.revenueInr || 0), 0);
  const rangeCustomersTotal = trendSeries.reduce((sum, item) => sum + Number(item.newCustomers || 0), 0);

  const kpiCards = d
    ? [
        { label: 'Total Customers', value: countMetric(d.totalCustomers), icon: Users, to: ROUTES.SUPER_ADMIN_CUSTOMERS },
        { label: 'Total Registered Agents', value: countMetric(d.totalAgents), icon: UserCheck, to: ROUTES.SUPER_ADMIN_DRIVERS },
        { label: 'Total Two-Wheelers', value: countMetric(d.totalVehicles), icon: Truck, to: ROUTES.SUPER_ADMIN_VEHICLES },
        { label: 'Active Agents', value: countMetric(d.activeAgents), icon: Activity, tone: 'success', to: ROUTES.SUPER_ADMIN_LIVE_TRACKING },
        { label: 'Available Agents', value: countMetric(d.availableAgents), icon: UserCheck, tone: 'success', to: ROUTES.SUPER_ADMIN_DRIVERS },
        { label: 'Verified Agents', value: countMetric(d.verifiedAgents), icon: CheckCircle2, tone: 'success', to: ROUTES.SUPER_ADMIN_DRIVERS },
        { label: 'Pending Verification', value: countMetric(d.pendingAgentVerification), icon: FileCheck2, tone: Number(d.pendingAgentVerification || 0) > 0 ? 'warning' : 'default', to: ROUTES.SUPER_ADMIN_KYC },
        { label: 'Total Bookings', value: countMetric(d.totalBookings), icon: ClipboardList, to: ROUTES.SUPER_ADMIN_BOOKINGS },
        { label: "Today's Bookings", value: countMetric(d.todaysBookings), icon: BarChart3, to: ROUTES.SUPER_ADMIN_BOOKINGS },
        { label: 'Pending Bookings', value: countMetric(d.pendingBookings), icon: Truck, tone: Number(d.pendingBookings || 0) > 0 ? 'warning' : 'default', to: ROUTES.SUPER_ADMIN_BOOKINGS },
        { label: 'Active Deliveries', value: countMetric(d.activeDeliveries), icon: Activity, to: ROUTES.SUPER_ADMIN_LIVE_TRACKING },
        { label: 'Completed Deliveries', value: countMetric(d.completedDeliveries), icon: CheckCircle2, tone: 'success', to: ROUTES.SUPER_ADMIN_BOOKINGS },
        { label: 'Cancelled Bookings', value: countMetric(d.cancelledBookings), icon: XCircle, tone: Number(d.cancelledBookings || 0) > 0 ? 'danger' : 'default', to: ROUTES.SUPER_ADMIN_BOOKINGS },
        { label: 'Total Revenue', value: currencyMetric(d.totalRevenueInr), icon: IndianRupee, tone: 'success', note: 'Verified captured only', to: ROUTES.SUPER_ADMIN_PAYMENTS },
        { label: "Today's Revenue", value: currencyMetric(d.todaysRevenueInr), icon: IndianRupee, tone: 'success', to: ROUTES.SUPER_ADMIN_PAYMENTS },
        { label: 'Pending Payments', value: countMetric(d.pendingPayments), icon: CreditCard, tone: Number(d.pendingPayments || 0) > 0 ? 'warning' : 'default', to: ROUTES.SUPER_ADMIN_PAYMENTS },
        { label: 'Successful Payments', value: countMetric(d.successfulPayments), icon: CheckCircle2, tone: 'success', to: ROUTES.SUPER_ADMIN_PAYMENTS },
        { label: 'Refund Requests', value: countMetric(d.refundRequests), icon: RotateCcw, tone: Number(d.refundRequests || 0) > 0 ? 'warning' : 'default', to: ROUTES.SUPER_ADMIN_PAYMENTS },
        { label: 'Open Disputes', value: countMetric(d.openDisputes), icon: AlertTriangle, tone: Number(d.openDisputes || 0) > 0 ? 'danger' : 'default', to: ROUTES.SUPER_ADMIN_SUPPORT },
        { label: 'Platform Commission', value: currencyMetric(d.platformCommissionInr), icon: Wallet, to: ROUTES.SUPER_ADMIN_PAYOUTS },
        { label: 'Agent Payouts', value: currencyMetric(d.agentPayoutsInr), icon: Wallet, to: ROUTES.SUPER_ADMIN_PAYOUTS },
        { label: 'Pending Vehicle Approvals', value: countMetric(d.pendingVehicleApprovals), icon: Truck, tone: Number(d.pendingVehicleApprovals || 0) > 0 ? 'warning' : 'default', to: ROUTES.SUPER_ADMIN_VEHICLES },
        { label: 'Pending Bank Approvals', value: countMetric(d.pendingBankApprovals), icon: CreditCard, tone: Number(d.pendingBankApprovals || 0) > 0 ? 'warning' : 'default', to: ROUTES.SUPER_ADMIN_PAYOUTS },
        { label: 'Outstanding COD', value: currencyMetric(d.outstandingCodInr), icon: IndianRupee, tone: Number(d.outstandingCodInr || 0) > 0 ? 'warning' : 'default', to: ROUTES.SUPER_ADMIN_PAYOUTS },
        { label: 'Pending Payouts', value: countMetric(d.pendingPayouts), icon: Wallet, tone: Number(d.pendingPayouts || 0) > 0 ? 'warning' : 'default', to: ROUTES.SUPER_ADMIN_PAYOUTS },
        { label: 'Open Support Tickets', value: countMetric(d.openSupportTickets), icon: AlertTriangle, tone: Number(d.openSupportTickets || 0) > 0 ? 'warning' : 'default', to: ROUTES.SUPER_ADMIN_SUPPORT },
      ]
    : devSummary
      ? [
          { label: 'Total Customers', value: countMetric(devSummary.totalCustomers), icon: Users },
          { label: 'Total Agents', value: countMetric(devSummary.totalDrivers), icon: UserCheck },
          { label: 'Verified Agents', value: countMetric(devSummary.verifiedDrivers), icon: CheckCircle2, tone: 'success' },
          { label: 'Pending KYC', value: countMetric(devSummary.pendingKycCount), icon: FileCheck2, tone: Number(devSummary.pendingKycCount || 0) > 0 ? 'warning' : 'default' },
          { label: 'Total Bookings', value: countMetric(devSummary.totalBookings), icon: ClipboardList },
          { label: 'Active Bookings', value: countMetric(devSummary.activeBookings), icon: Activity },
          { label: 'Completed Deliveries', value: countMetric(devSummary.completedBookings), icon: CheckCircle2, tone: 'success' },
          { label: 'Cancelled Bookings', value: countMetric(devSummary.cancelledBookings), icon: XCircle, tone: Number(devSummary.cancelledBookings || 0) > 0 ? 'danger' : 'default' },
          { label: 'Verified Revenue', value: currencyMetric(devSummary.totalRevenueInr), icon: IndianRupee, tone: 'success' },
          { label: 'Open Disputes', value: countMetric(devSummary.pendingDisputes), icon: AlertTriangle, tone: Number(devSummary.pendingDisputes || 0) > 0 ? 'danger' : 'default' },
        ]
      : [];

  const totalAgentsBase = Math.max(1, Number(d?.totalAgents || 0));
  const agentSummaryRows = d
    ? [
        { label: 'Active on network', value: Number(d.activeAgents || 0), bar: 'bg-[#1E6BFF]', dot: 'bg-[#1E6BFF]' },
        { label: 'Available for dispatch', value: Number(d.availableAgents || 0), bar: 'bg-emerald-500', dot: 'bg-emerald-500' },
        { label: 'KYC verified', value: Number(d.verifiedAgents || 0), bar: 'bg-[#0B1F4B]', dot: 'bg-[#0B1F4B]' },
        { label: 'Pending verification', value: Number(d.pendingAgentVerification || 0), bar: 'bg-amber-500', dot: 'bg-amber-500' },
      ]
    : [];

  return (
    <div className="mx-auto w-full max-w-[1680px] space-y-6">
      <PageHeader
        title="Command Centre Overview"
        description={
          useDevEndpoint
            ? 'Read-only local preview KPIs. Sign in as SUPER_ADMIN for full analytics, charts, and operational controls.'
            : 'Real-time operational metrics, financial telemetry, and live delivery activity across Parcel Mithra.'
        }
        actions={
          <div className="flex flex-wrap items-center gap-2">
            {!useDevEndpoint && (
              <select
                value={days}
                onChange={(e) => setDays(Number(e.target.value))}
                className="h-9 rounded-lg border border-slate-300 bg-white px-3 text-xs font-medium text-slate-700 shadow-sm transition focus:border-[#1E6BFF] focus:outline-none focus:ring-2 focus:ring-[#1E6BFF]/20"
                aria-label="Trend window"
              >
                <option value={7}>Last 7 days</option>
                <option value={14}>Last 14 days</option>
                <option value={30}>Last 30 days</option>
                <option value={90}>Last 90 days</option>
              </select>
            )}
            <Button variant="outline" size="sm" onClick={() => load()} disabled={loading} className="h-9 shadow-sm">
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </Button>
          </div>
        }
      />

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading Command Centre metrics…" />}
      {!loading && !overview && !devSummary && !error && (
        <EmptyState
          icon={BarChart3}
          title="Dashboard metrics are unavailable"
          description="The API did not return dashboard data. Refresh to try again."
        />
      )}

      {!loading && kpiCards.length > 0 && (
        <section aria-label="Key performance indicators" className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="text-xs font-semibold uppercase tracking-[0.08em] text-slate-500">
              Platform Snapshot
            </h3>
            <span className="text-xs text-slate-400">
              {useDevEndpoint ? 'Local preview metrics' : `${kpiCards.length} live metrics`}
            </span>
          </div>
          <div className="grid auto-rows-fr grid-cols-1 gap-4 sm:grid-cols-2 md:grid-cols-3 xl:grid-cols-4 min-[1400px]:grid-cols-6">
            {kpiCards.map((card) =>
              card.to ? (
                <Link
                  key={card.label}
                  to={card.to}
                  className="flex h-full min-w-0 rounded-xl focus:outline-none focus:ring-2 focus:ring-[#1E6BFF]/40"
                >
                  <KpiCard label={card.label} value={card.value} icon={card.icon} tone={card.tone} note={card.note} />
                </Link>
              ) : (
                <div key={card.label} className="flex h-full min-w-0">
                  <KpiCard label={card.label} value={card.value} icon={card.icon} tone={card.tone} note={card.note} />
                </div>
              )
            )}
          </div>
        </section>
      )}

      {!loading && d && (
        <>
          {/* Analytics row */}
          <section aria-label="Booking and revenue analytics" className="grid grid-cols-1 gap-5 xl:grid-cols-2">
            <div className="flex min-w-0 flex-col rounded-xl border border-slate-200/90 bg-white p-5 shadow-[0_1px_2px_rgba(11,31,75,0.04)]">
              <div className="mb-4 flex flex-wrap items-start justify-between gap-2">
                <div>
                  <h3 className="font-display text-sm font-bold text-[#0B1F4B]">Booking Activity</h3>
                  <p className="mt-0.5 text-xs text-slate-500">Daily volume, completions, and cancellations</p>
                </div>
                <span className="rounded-md bg-slate-100 px-2 py-1 text-[11px] font-medium text-slate-600">
                  Last {days} days
                </span>
              </div>
              <DualLineSparkChart data={trendSeries} />
            </div>

            <div className="flex min-w-0 flex-col rounded-xl border border-slate-200/90 bg-white p-5 shadow-[0_1px_2px_rgba(11,31,75,0.04)]">
              <div className="mb-4 flex flex-wrap items-start justify-between gap-2">
                <div>
                  <h3 className="font-display text-sm font-bold text-[#0B1F4B]">Revenue Trend (INR)</h3>
                  <p className="mt-0.5 text-xs text-slate-500">Captured &amp; verified payments only</p>
                </div>
                <span className="rounded-md bg-emerald-50 px-2 py-1 text-[11px] font-semibold text-emerald-700 tabular-nums">
                  {currencyMetric(rangeRevenueTotal)}
                </span>
              </div>
              <RevenueBarChart data={trendSeries} />
            </div>
          </section>

          {/* Breakdown & Fleet Summary row */}
          <section aria-label="Status and fleet summaries" className="grid grid-cols-1 gap-5 lg:grid-cols-2 xl:grid-cols-3">
            <div className="flex min-w-0 flex-col rounded-xl border border-slate-200/90 bg-white p-5 shadow-[0_1px_2px_rgba(11,31,75,0.04)]">
              <div className="mb-4 flex items-center justify-between gap-2">
                <div>
                  <h3 className="font-display text-sm font-bold text-[#0B1F4B]">Booking Status Breakdown</h3>
                  <p className="mt-0.5 text-xs text-slate-500">Distribution across current lifecycle states</p>
                </div>
                <Link to={ROUTES.SUPER_ADMIN_BOOKINGS} className="shrink-0 text-xs font-medium text-[#1E6BFF] hover:underline">
                  View all
                </Link>
              </div>
              <StatusDistributionBars items={bookingStatusDistribution} />
            </div>

            <div className="flex min-w-0 flex-col rounded-xl border border-slate-200/90 bg-white p-5 shadow-[0_1px_2px_rgba(11,31,75,0.04)]">
              <div className="mb-4 flex items-center justify-between gap-2">
                <div>
                  <h3 className="font-display text-sm font-bold text-[#0B1F4B]">Agent Availability Summary</h3>
                  <p className="mt-0.5 text-xs text-slate-500">
                    Out of {countMetric(d.totalAgents)} registered agent{Number(d.totalAgents || 0) === 1 ? '' : 's'}
                  </p>
                </div>
                <Link to={ROUTES.SUPER_ADMIN_LIVE_TRACKING} className="shrink-0 text-xs font-medium text-[#1E6BFF] hover:underline">
                  Live map
                </Link>
              </div>
              {Number(d.totalAgents || 0) === 0 ? (
                <div className="flex flex-1 min-h-[148px] items-center justify-center rounded-lg border border-dashed border-slate-200 bg-slate-50/70 px-6 text-center text-xs text-slate-500">
                  No registered agents are available yet.
                </div>
              ) : (
                <div className="space-y-3.5">
                  {agentSummaryRows.map((row) => {
                    const pct = Math.min(100, Math.round((row.value / totalAgentsBase) * 100));
                    return (
                      <div key={row.label} className="space-y-1.5">
                        <div className="flex items-center justify-between gap-2 text-xs">
                          <span className="inline-flex min-w-0 items-center gap-2 font-medium text-slate-700">
                            <span className={`h-2 w-2 shrink-0 rounded-full ${row.dot}`} />
                            <span className="truncate">{row.label}</span>
                          </span>
                          <span className="shrink-0 font-semibold text-[#0B1F4B] tabular-nums">
                            {countMetric(row.value)}{' '}
                            <span className="font-normal text-slate-400">({pct}%)</span>
                          </span>
                        </div>
                        <div className="h-2 w-full overflow-hidden rounded-full bg-slate-100">
                          <div
                            className={`h-full rounded-full transition-all duration-300 ${row.bar}`}
                            style={{ width: `${row.value > 0 ? Math.max(3, pct) : 0}%` }}
                          />
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>

            <div className="flex min-w-0 flex-col rounded-xl border border-slate-200/90 bg-white p-5 shadow-[0_1px_2px_rgba(11,31,75,0.04)] lg:col-span-2 xl:col-span-1">
              <div className="mb-4 flex items-start justify-between gap-2">
                <div>
                  <h3 className="font-display text-sm font-bold text-[#0B1F4B]">Customer Growth</h3>
                  <p className="mt-0.5 text-xs text-slate-500">New sign-ups over last {days} days</p>
                </div>
                <span className="rounded-md bg-[#EFF5FF] px-2 py-1 text-[11px] font-semibold text-[#1E6BFF] tabular-nums">
                  +{countMetric(rangeCustomersTotal)}
                </span>
              </div>
              <MiniBarChart
                data={trendSeries}
                valueKey="newCustomers"
                color="#10B981"
                emptyMessage="No new customer registrations recorded for the selected date range."
              />
            </div>
          </section>

          {/* Operational Tables & Activity row */}
          <section aria-label="Recent operations and activity" className="grid grid-cols-1 gap-5 lg:grid-cols-2">
            <div className="flex min-w-0 flex-col rounded-xl border border-slate-200/90 bg-white p-5 shadow-[0_1px_2px_rgba(11,31,75,0.04)]">
              <div className="mb-3 flex items-center justify-between gap-2">
                <div>
                  <h3 className="font-display text-sm font-bold text-[#0B1F4B]">Recent Bookings</h3>
                  <p className="mt-0.5 text-xs text-slate-500">Latest shipment requests across all zones</p>
                </div>
                <Link to={ROUTES.SUPER_ADMIN_BOOKINGS} className="shrink-0 text-xs font-medium text-[#1E6BFF] hover:underline">
                  View all →
                </Link>
              </div>
              {recentBookings.length === 0 ? (
                <div className="flex min-h-[120px] items-center justify-center rounded-lg border border-dashed border-slate-200 bg-slate-50/70 px-6 text-center text-xs text-slate-500">
                  No recent bookings are available yet.
                </div>
              ) : (
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-xs">
                    <thead>
                      <tr className="text-left text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                        <th className="py-2 pr-3">Booking #</th>
                        <th className="py-2 pr-3">Customer</th>
                        <th className="py-2 pr-3">Status</th>
                        <th className="py-2 text-right">Amount</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {recentBookings.map((b) => (
                        <tr key={b.id} className="hover:bg-slate-50/70">
                          <td className="whitespace-nowrap py-2.5 pr-3 font-semibold text-[#0B1F4B]">{b.bookingNumber}</td>
                          <td className="py-2.5 pr-3 text-slate-600">{b.customerName}</td>
                          <td className="whitespace-nowrap py-2.5 pr-3">
                            <StatusBadge tone={b.status === 'COMPLETED' ? 'success' : /CANCEL/.test(b.status) ? 'danger' : 'info'}>
                              {b.status}
                            </StatusBadge>
                          </td>
                          <td className="whitespace-nowrap py-2.5 text-right font-semibold text-[#0B1F4B] tabular-nums">
                            {currencyMetric(b.finalAmountInr ?? b.quotedAmountInr)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>

            <div className="flex min-w-0 flex-col rounded-xl border border-slate-200/90 bg-white p-5 shadow-[0_1px_2px_rgba(11,31,75,0.04)]">
              <div className="mb-3 flex items-center justify-between gap-2">
                <div>
                  <h3 className="font-display text-sm font-bold text-[#0B1F4B]">Recent Payments</h3>
                  <p className="mt-0.5 text-xs text-slate-500">Latest transaction and verification records</p>
                </div>
                <Link to={ROUTES.SUPER_ADMIN_PAYMENTS} className="shrink-0 text-xs font-medium text-[#1E6BFF] hover:underline">
                  View all →
                </Link>
              </div>
              {recentPayments.length === 0 ? (
                <div className="flex min-h-[120px] items-center justify-center rounded-lg border border-dashed border-slate-200 bg-slate-50/70 px-6 text-center text-xs text-slate-500">
                  No recent payment records are available yet.
                </div>
              ) : (
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-xs">
                    <thead>
                      <tr className="text-left text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                        <th className="py-2 pr-3">Booking #</th>
                        <th className="py-2 pr-3">Method</th>
                        <th className="py-2 pr-3">Status</th>
                        <th className="py-2 text-right">Amount</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {recentPayments.map((p) => (
                        <tr key={p.id} className="hover:bg-slate-50/70">
                          <td className="whitespace-nowrap py-2.5 pr-3 font-semibold text-[#0B1F4B]">{p.bookingNumber}</td>
                          <td className="whitespace-nowrap py-2.5 pr-3 text-slate-600">{p.paymentMethod || '—'}</td>
                          <td className="whitespace-nowrap py-2.5 pr-3">
                            <StatusBadge tone={p.status === 'CAPTURED' && p.signatureVerified ? 'success' : p.status === 'FAILED' ? 'danger' : 'warning'}>
                              {p.status}
                            </StatusBadge>
                          </td>
                          <td className="whitespace-nowrap py-2.5 text-right font-semibold text-[#0B1F4B] tabular-nums">
                            {currencyMetric(p.amountInr)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>

            <div className="flex min-w-0 flex-col rounded-xl border border-slate-200/90 bg-white p-5 shadow-[0_1px_2px_rgba(11,31,75,0.04)]">
              <div className="mb-3 flex items-center justify-between gap-2">
                <h3 className="inline-flex items-center gap-2 font-display text-sm font-bold text-[#0B1F4B]">
                  <span className="inline-flex h-7 w-7 items-center justify-center rounded-lg bg-[#EFF5FF] text-[#1E6BFF]">
                    <UserPlus className="h-3.5 w-3.5" />
                  </span>
                  Recent Registrations
                </h3>
                <Link to={ROUTES.SUPER_ADMIN_USERS} className="shrink-0 text-xs font-medium text-[#1E6BFF] hover:underline">
                  Manage users →
                </Link>
              </div>
              {recentRegistrations.length === 0 ? (
                <div className="flex min-h-[120px] items-center justify-center rounded-lg border border-dashed border-slate-200 bg-slate-50/70 px-6 text-center text-xs text-slate-500">
                  No recent user registrations are available yet.
                </div>
              ) : (
                <ul className="divide-y divide-slate-100 text-xs">
                  {recentRegistrations.map((r) => {
                    const initials = String(r.fullName || 'U')
                      .trim()
                      .split(/\s+/)
                      .map((part) => part[0])
                      .slice(0, 2)
                      .join('')
                      .toUpperCase();
                    return (
                      <li key={r.userId} className="flex items-center justify-between gap-3 py-2.5">
                        <div className="flex min-w-0 items-center gap-2.5">
                          <span className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-slate-100 text-[11px] font-bold text-[#0B1F4B]">
                            {initials}
                          </span>
                          <div className="min-w-0">
                            <p className="truncate font-semibold text-[#0B1F4B]">{r.fullName}</p>
                            <p className="truncate text-slate-500">{r.role} · {r.phone || 'No phone'}</p>
                          </div>
                        </div>
                        <span className="shrink-0 text-[11px] text-slate-400 tabular-nums">{formatDateTime(r.createdAt)}</span>
                      </li>
                    );
                  })}
                </ul>
              )}
            </div>

            <div className="flex min-w-0 flex-col rounded-xl border border-slate-200/90 bg-white p-5 shadow-[0_1px_2px_rgba(11,31,75,0.04)]">
              <div className="mb-3 flex items-center justify-between gap-2">
                <h3 className="inline-flex items-center gap-2 font-display text-sm font-bold text-[#0B1F4B]">
                  <span className="inline-flex h-7 w-7 items-center justify-center rounded-lg bg-amber-50 text-amber-700">
                    <ShieldAlert className="h-3.5 w-3.5" />
                  </span>
                  Recent Operational Activity
                </h3>
                <Link to={ROUTES.SUPER_ADMIN_AUDIT_LOGS} className="shrink-0 text-xs font-medium text-[#1E6BFF] hover:underline">
                  Audit logs →
                </Link>
              </div>
              {!pendingApprovals.length && !recentAdminActivity.length ? (
                <div className="flex min-h-[120px] items-center justify-center rounded-lg border border-dashed border-slate-200 bg-slate-50/70 px-6 text-center text-xs text-slate-500">
                  No pending approvals or recent operational activity recorded.
                </div>
              ) : (
                <ul className="divide-y divide-slate-100 text-xs">
                  {pendingApprovals.slice(0, 4).map((a) => (
                    <li key={a.id} className="flex items-center justify-between gap-3 py-2.5">
                      <div className="min-w-0">
                        <p className="truncate font-semibold text-[#0B1F4B]">{a.driverName}</p>
                        <p className="truncate text-slate-500">{a.documentType} · Awaiting KYC review</p>
                      </div>
                      <StatusBadge tone="warning">PENDING</StatusBadge>
                    </li>
                  ))}
                  {recentAdminActivity.slice(0, 5).map((log) => (
                    <li key={log.id} className="flex items-center justify-between gap-3 py-2.5">
                      <div className="min-w-0">
                        <p className="truncate font-semibold text-slate-800">{String(log.action || '').replace(/_/g, ' ')}</p>
                        <p className="truncate text-slate-500">
                          {log.resourceType}{log.reason ? ` · ${log.reason}` : ''}
                        </p>
                      </div>
                      <span className="shrink-0 text-[11px] text-slate-400 tabular-nums">{formatDateTime(log.createdAt)}</span>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </section>
        </>
      )}
    </div>
  );
}
