import { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  BarChart3,
  CheckCircle2,
  ClipboardList,
  FileCheck2,
  IndianRupee,
  RefreshCw,
  Truck,
  UserCheck,
  Users,
  XCircle,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatCurrencyINR, formatErrorMessage, formatNumber } from '@/utils/formatters';
import { ApiErrorBanner, KpiCard, PageHeader } from './components/AdminUi';

export function AdminHomePage() {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getDashboard(signal);
      setData(res.data);
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
      setData(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const cards = data
    ? [
        { label: 'Total Customers', value: formatNumber(data.totalCustomers), icon: Users },
        { label: 'Total Drivers', value: formatNumber(data.totalDrivers), icon: UserCheck },
        { label: 'Verified Drivers', value: formatNumber(data.verifiedDrivers), icon: CheckCircle2, tone: 'success' },
        { label: 'Pending KYC', value: formatNumber(data.pendingKycCount), icon: FileCheck2, tone: 'warning' },
        { label: 'Active Vehicles', value: formatNumber(data.totalVehicles), icon: Truck },
        { label: 'Active Bookings', value: formatNumber(data.activeBookings), icon: ClipboardList },
        { label: 'Completed Bookings', value: formatNumber(data.completedBookings), icon: CheckCircle2, tone: 'success' },
        { label: 'Cancelled Bookings', value: formatNumber(data.cancelledBookings), icon: XCircle, tone: 'danger' },
        { label: 'Verified Revenue', value: formatCurrencyINR(data.totalRevenueInr), icon: IndianRupee, tone: 'success' },
        { label: 'Pending Disputes', value: formatNumber(data.pendingDisputes), icon: AlertTriangle, tone: 'warning' },
      ]
    : [];

  return (
    <div className="space-y-6">
      <PageHeader
        title="Operations Dashboard"
        description="Live KPI metrics loaded strictly from GET /api/v1/admin/dashboard. No synthetic or placeholder numbers."
        actions={
          <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh
          </Button>
        }
      />

      <ApiErrorBanner message={error} onRetry={() => load()} />

      {loading && <LoadingState label="Loading live dashboard metrics…" />}

      {!loading && !error && data && (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
          {cards.map((card) => (
            <KpiCard key={card.label} {...card} />
          ))}
        </div>
      )}

      {!loading && error && (
        <EmptyState
          icon={BarChart3}
          title="Live KPI data unavailable"
          description="Authenticate as SUPER_ADMIN with Supabase PostgreSQL connected (profile dev-db or prod) to view real operational figures."
        />
      )}
    </div>
  );
}
