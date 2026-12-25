import { useCallback, useEffect, useState } from 'react';
import {
  BarChart3,
  Bike,
  CheckCircle2,
  ClipboardList,
  FileCheck2,
  IndianRupee,
  AlertTriangle,
  RefreshCw,
  UserCheck,
  Users,
  XCircle,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { useAuth } from '@/hooks/useAuth';
import { adminApi } from '@/services/api/adminService';
import {
  IS_DEV_DIRECT_PORTAL_MODE,
  LOCAL_ADMIN_DASHBOARD_PREVIEW,
} from '@/constants/appConstants';
import { formatCurrencyINR, formatErrorMessage, formatNumber } from '@/utils/formatters';
import { ApiErrorBanner, KpiCard, PageHeader } from './components/AdminUi';

const DEV_DASHBOARD_METRICS = [
  'totalCustomers', 'totalDrivers', 'verifiedDrivers', 'pendingKycCount', 'totalVehicles',
  'totalBookings', 'activeBookings', 'completedBookings', 'cancelledBookings',
  'totalRevenueInr', 'pendingDisputes',
];
const ADMIN_DASHBOARD_METRICS = [
  'totalCustomers', 'totalDrivers', 'verifiedDrivers', 'pendingKycCount', 'totalVehicles',
  'activeBookings', 'completedBookings', 'cancelledBookings', 'totalRevenueInr', 'pendingDisputes',
];

export function AdminHomePage() {
  const { accessToken, role, isAuthConfigured, loading: authLoading } = useAuth();
  const hasSuperAdminSession = Boolean(accessToken && role === 'SUPER_ADMIN');
  const localPreview = LOCAL_ADMIN_DASHBOARD_PREVIEW && !hasSuperAdminSession;
  const useDevEndpoint = localPreview || (IS_DEV_DIRECT_PORTAL_MODE && !hasSuperAdminSession);
  const endpointLabel = useDevEndpoint
    ? '/api/v1/dev/dashboard'
    : hasSuperAdminSession
      ? '/api/v1/admin/dashboard'
      : null;
  const requiredMetrics = useDevEndpoint ? DEV_DASHBOARD_METRICS : ADMIN_DASHBOARD_METRICS;

  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = useDevEndpoint
        ? await adminApi.getDevDashboard(signal)
        : await adminApi.getDashboard(signal);
      if (!res || res.success !== true || !res.data || typeof res.data !== 'object') {
        throw new Error(res?.message || `Unexpected response envelope from ${endpointLabel}.`);
      }
      const missingMetrics = requiredMetrics.filter((key) =>
        res.data[key] === null || res.data[key] === undefined || !Number.isFinite(Number(res.data[key]))
      );
      if (missingMetrics.length) {
        throw new Error(`Dashboard response from ${endpointLabel} is missing valid metrics: ${missingMetrics.join(', ')}.`);
      }
      setData(res.data);
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      console.error('[AdminHomePage] Failed to load dashboard KPIs', {
        endpoint: endpointLabel,
        status: err.response?.status,
        code: err.response?.data?.errors?.[0]?.code,
        correlationId: err.response?.data?.correlationId,
        message: err.message,
      });
      setError(
        useDevEndpoint && err.response?.status === 401
          ? 'The local dashboard preview endpoint was rejected. Confirm the backend is running with SPRING_PROFILES_ACTIVE=dev-db and LOCAL_SUPER_ADMIN_PREVIEW_ENABLED=true.'
          : formatErrorMessage(err)
      );
      setData(null);
    } finally {
      setLoading(false);
    }
  }, [useDevEndpoint, endpointLabel, requiredMetrics]);

  useEffect(() => {
    if (authLoading) return undefined;

    if (!localPreview && !IS_DEV_DIRECT_PORTAL_MODE && !hasSuperAdminSession) {
      if (!isAuthConfigured) {
        setData(null);
        setError(
          'Supabase Auth is not configured for the frontend. Set VITE_SUPABASE_URL and VITE_SUPABASE_PUBLISHABLE_KEY in frontend/web-app/.env and sign in as SUPER_ADMIN.'
        );
        setLoading(false);
        return undefined;
      }
      if (!accessToken || role !== 'SUPER_ADMIN') {
        setData(null);
        setError(
          accessToken
            ? 'A SUPER_ADMIN session is required to load dashboard KPIs.'
            : 'Authentication required. Please sign in with a SUPER_ADMIN account to load dashboard KPIs.'
        );
        setLoading(false);
        return undefined;
      }
    }

    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [authLoading, isAuthConfigured, accessToken, role, hasSuperAdminSession, localPreview, load]);

  const cards = data
    ? [
        { label: 'Total Customers', value: formatNumber(data.totalCustomers), icon: Users },
        { label: 'Total Drivers', value: formatNumber(data.totalDrivers), icon: UserCheck },
        { label: 'Verified Drivers', value: formatNumber(data.verifiedDrivers), icon: CheckCircle2, tone: 'success' },
        { label: 'Pending KYC', value: formatNumber(data.pendingKycCount), icon: FileCheck2, tone: 'warning' },
        { label: 'Active Two-Wheelers', value: formatNumber(data.totalVehicles), icon: Bike },
        ...(data.totalBookings !== undefined
          ? [{ label: 'Total Bookings', value: formatNumber(data.totalBookings), icon: ClipboardList }]
          : []),
        { label: 'Active Bookings', value: formatNumber(data.activeBookings), icon: ClipboardList },
        { label: 'Completed Bookings', value: formatNumber(data.completedBookings), icon: CheckCircle2, tone: 'success' },
        { label: 'Cancelled Bookings', value: formatNumber(data.cancelledBookings), icon: XCircle, tone: 'danger' },
        { label: 'Verified Revenue', value: formatCurrencyINR(data.totalRevenueInr), icon: IndianRupee, tone: 'success' },
        { label: 'Pending Disputes', value: formatNumber(data.pendingDisputes), icon: AlertTriangle, tone: 'warning' },
      ]
    : [];

  const allZero =
    Boolean(data) &&
    requiredMetrics.every((key) => Number(data[key]) === 0);

  const canRefresh = localPreview || useDevEndpoint || (isAuthConfigured && hasSuperAdminSession);

  return (
    <div className="space-y-6">
      <PageHeader
        title="Operations Dashboard"
        description={
          localPreview
            ? 'Local development preview · Read-only counts are loaded from Supabase PostgreSQL; privileged operations still require an authenticated SUPER_ADMIN session.'
            : useDevEndpoint
            ? 'Live aggregate KPI metrics loaded from GET /api/v1/dev/dashboard (local dev-db only, read-only, no PII).'
            : hasSuperAdminSession
              ? 'Live KPI metrics loaded strictly from GET /api/v1/admin/dashboard. No synthetic or placeholder numbers.'
              : 'Sign in with an active SUPER_ADMIN account to load protected dashboard metrics.'
        }
        actions={
          <Button
            variant="outline"
            size="sm"
            onClick={() => load()}
            disabled={loading || authLoading || !canRefresh}
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh
          </Button>
        }
      />

      <ApiErrorBanner message={error} onRetry={canRefresh ? () => load() : undefined} />

      {localPreview && (
        <div
          role="status"
          className="rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-sm text-[#0B1F4B]"
        >
          <p className="font-semibold">LOCAL DEVELOPMENT PREVIEW · LIVE DATABASE COUNTS · READ ONLY</p>
          <p className="mt-1 text-xs leading-relaxed text-slate-700">
            Aggregate counts come from the configured Supabase PostgreSQL database. This preview
            does not return customer details, KYC documents, or individual payment records, and it
            does not permit privileged operations. Those actions still require an authenticated SUPER_ADMIN session.
          </p>
        </div>
      )}

      {(loading || authLoading) && <LoadingState label="Loading live dashboard metrics…" />}

      {!loading && !authLoading && !error && data && (
        <>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
            {cards.map((card) => (
              <KpiCard key={card.label} {...card} />
            ))}
          </div>
          {allZero && (
            <p className="rounded-xl border border-slate-200 bg-slate-50 px-4 py-3 text-xs text-slate-600">
              Connected to the database successfully. No operational records exist yet, so all live KPI counts currently show 0.
            </p>
          )}
        </>
      )}

      {!loading && !authLoading && error && (
        <EmptyState
          icon={BarChart3}
          title="Live KPI data unavailable"
          description={
            useDevEndpoint
              ? 'Start the Spring Boot backend with SPRING_PROFILES_ACTIVE=dev-db and LOCAL_SUPER_ADMIN_PREVIEW_ENABLED=true, then confirm Supabase PostgreSQL is reachable. Errors are never replaced with zero.'
              : 'Verify the Spring Boot API and Supabase PostgreSQL connection (profile dev-db or prod) to view real operational figures.'
          }
        />
      )}
    </div>
  );
}
