import { useCallback, useEffect, useState } from 'react';
import { Download, FileBarChart2, RefreshCw } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { LoadingState } from '@/components/feedback/LoadingState';
import { adminApi } from '@/services/api/adminService';
import { formatCurrencyINR, formatErrorMessage, formatNumber } from '@/utils/formatters';
import { ApiErrorBanner, KpiCard, LocalDemoBanner, PageHeader } from './components/AdminUi';
import { DualLineSparkChart, MiniBarChart, RevenueBarChart } from './components/AdminCharts';
import { useAdminToast } from './components/AdminToast';

function isoDaysAgo(days) {
  const d = new Date();
  d.setUTCDate(d.getUTCDate() - days);
  return d.toISOString().slice(0, 10);
}

export function AdminReportsPage() {
  const toast = useAdminToast();
  const [granularity, setGranularity] = useState('DAILY');
  const [from, setFrom] = useState(() => isoDaysAgo(29));
  const [to, setTo] = useState(() => isoDaysAgo(0));
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getReports({ granularity, from, to }, signal);
      setData(res.data);
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [granularity, from, to]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const handleExport = async (reportType = 'BOOKINGS') => {
    try {
      const blob = await adminApi.exportReportCsv({ reportType, granularity, from, to });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `parcel-mithra-report-${reportType.toLowerCase()}-${from}-to-${to}.csv`;
      a.click();
      URL.revokeObjectURL(url);
      toast.success('Report CSV exported.');
    } catch (err) {
      toast.error(formatErrorMessage(err));
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Reports & Analytics"
        description="Analyze bookings, revenue, cancellations, payment success rate, refunds, commissions, payouts, and top agents."
        actions={
          <div className="flex flex-wrap gap-2">
            <Button variant="outline" size="sm" onClick={() => handleExport('REVENUE')}>
              <Download className="h-3.5 w-3.5" />
              Export CSV
            </Button>
            <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </Button>
          </div>
        }
      />

      <LocalDemoBanner moduleName="Reports & Analytics" />

      <div className="flex flex-wrap items-end gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm text-xs">
        <label className="block">
          <span className="font-semibold text-slate-700">Granularity</span>
          <select value={granularity} onChange={(e) => setGranularity(e.target.value)} className="mt-1 block rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm">
            <option value="DAILY">Daily</option>
            <option value="WEEKLY">Weekly</option>
            <option value="MONTHLY">Monthly</option>
          </select>
        </label>
        <label className="block">
          <span className="font-semibold text-slate-700">From</span>
          <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} className="mt-1 block rounded-lg border border-slate-300 px-3 py-1.5 text-sm" />
        </label>
        <label className="block">
          <span className="font-semibold text-slate-700">To</span>
          <input type="date" value={to} onChange={(e) => setTo(e.target.value)} className="mt-1 block rounded-lg border border-slate-300 px-3 py-1.5 text-sm" />
        </label>
      </div>

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Computing analytics report…" />}

      {!loading && data && (
        <>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <KpiCard label="Total Bookings" value={formatNumber(data.totalBookings)} icon={FileBarChart2} note={`${formatNumber(data.completedBookings)} completed`} />
            <KpiCard label="Cancellation Rate" value={`${data.cancellationRatePct}%`} tone={data.cancellationRatePct > 15 ? 'danger' : 'default'} note={`${formatNumber(data.cancelledBookings)} cancelled`} />
            <KpiCard label="Verified Revenue" value={formatCurrencyINR(data.totalRevenueInr)} tone="success" note={`Refunds: ${formatCurrencyINR(data.totalRefundsInr)}`} />
            <KpiCard label="Payment Success" value={`${data.paymentSuccessRatePct}%`} tone="success" note={`${formatNumber(data.capturedPayments)} / ${formatNumber(data.totalPayments)} captured`} />
            <KpiCard label="Platform Commission" value={formatCurrencyINR(data.platformCommissionInr)} />
            <KpiCard label="Agent Payouts" value={formatCurrencyINR(data.totalPayoutsInr)} />
            <KpiCard label="New Customers" value={formatNumber(data.newCustomers)} />
          </div>

          <div className="grid grid-cols-1 gap-6 xl:grid-cols-2">
            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
              <h3 className="mb-3 font-display text-sm font-bold text-[#0B1F4B]">Revenue Over Period</h3>
              <RevenueBarChart data={data.series || []} />
            </section>
            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
              <h3 className="mb-3 font-display text-sm font-bold text-[#0B1F4B]">Bookings &amp; Cancellations</h3>
              <DualLineSparkChart data={data.series || []} />
            </section>
            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm xl:col-span-2">
              <h3 className="mb-3 font-display text-sm font-bold text-[#0B1F4B]">Customer Growth</h3>
              <MiniBarChart data={data.series || []} valueKey="newCustomers" color="#10B981" />
            </section>
          </div>

          <section className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
            <div className="border-b border-slate-200 px-5 py-4">
              <h3 className="font-display text-sm font-bold text-[#0B1F4B]">Top Agent Performance</h3>
            </div>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                  <tr>
                    <th className="px-4 py-3">Agent</th>
                    <th className="px-4 py-3">Completed</th>
                    <th className="px-4 py-3">Cancelled</th>
                    <th className="px-4 py-3">Rating</th>
                    <th className="px-4 py-3">Earnings</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {(data.topAgents || []).map((a) => (
                    <tr key={a.driverId}>
                      <td className="px-4 py-3 font-semibold text-[#0B1F4B]">{a.agentName}</td>
                      <td className="px-4 py-3 tabular-nums">{a.completedBookings}</td>
                      <td className="px-4 py-3 tabular-nums">{a.cancelledBookings}</td>
                      <td className="px-4 py-3 tabular-nums">{a.ratingAvg}</td>
                      <td className="px-4 py-3 font-medium tabular-nums">{formatCurrencyINR(a.earningsInr)}</td>
                    </tr>
                  ))}
                  {!(data.topAgents || []).length && (
                    <tr><td colSpan={5} className="px-4 py-6 text-center text-xs text-slate-400">No agent activity in selected range.</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </section>
        </>
      )}
    </div>
  );
}
