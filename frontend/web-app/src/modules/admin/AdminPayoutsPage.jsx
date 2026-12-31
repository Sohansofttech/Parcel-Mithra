import { useCallback, useEffect, useState } from 'react';
import { AlertCircle, RefreshCw, Wallet } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatCurrencyINR, formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, KpiCard, LocalDemoBanner, PageHeader, PaginationBar } from './components/AdminUi';

export function AdminPayoutsPage() {
  const [tab, setTab] = useState('agents');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [summary, setSummary] = useState(null);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const [sumRes, listRes] = await Promise.all([
        adminApi.getPayoutSummary(signal),
        tab === 'agents'
          ? adminApi.getAgentEarnings({ search, page, size: 20 }, signal)
          : adminApi.getPayouts({ status: statusFilter, page, size: 20 }, signal),
      ]);
      setSummary(sumRes.data);
      setResult(listRes.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [tab, search, statusFilter, page]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  return (
    <div className="space-y-6">
      <PageHeader
        title="Agent Earnings & Payouts"
        description="Ledger summary, agent-wise earnings breakdown, and payout settlement history."
        actions={
          <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </Button>
        }
      />

      <LocalDemoBanner moduleName="Agent Earnings & Payouts" />

      <div className="flex items-start gap-2.5 rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-xs text-[#0B1F4B]">
        <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-[#1E6BFF]" />
        <p>
          <strong>Automated bank transfers are not enabled.</strong> Parcel Mithra never simulates real bank payouts.
          Integrate an approved payout provider (e.g., RazorpayX) on the Spring Boot backend before triggering live transfers.
        </p>
      </div>

      {summary && (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-5">
          <KpiCard label="Total Agent Earnings" value={formatCurrencyINR(summary.totalAgentEarningsInr)} icon={Wallet} />
          <KpiCard label="Pending Earnings" value={formatCurrencyINR(summary.pendingEarningsInr)} tone="warning" />
          <KpiCard label="Eligible Payouts" value={formatCurrencyINR(summary.eligiblePayoutsInr)} tone="success" />
          <KpiCard label="Completed Payouts" value={formatCurrencyINR(summary.completedPayoutsInr)} tone="success" />
          <KpiCard label="Platform Commission" value={formatCurrencyINR(summary.platformCommissionInr)} />
        </div>
      )}

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex gap-2">
          <Button variant={tab === 'agents' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('agents'); setPage(0); }}>Agent-wise Earnings</Button>
          <Button variant={tab === 'history' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('history'); setPage(0); }}>Payout History</Button>
        </div>
        {tab === 'agents' ? (
          <input type="search" value={search} onChange={(e) => { setSearch(e.target.value); setPage(0); }} placeholder="Search agent name or phone…" className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm" />
        ) : (
          <select value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }} className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm">
            <option value="">All Statuses</option>
            <option value="INITIATED">INITIATED</option>
            <option value="PROCESSING">PROCESSING</option>
            <option value="PROCESSED">PROCESSED</option>
            <option value="FAILED">FAILED</option>
          </select>
        )}
      </div>

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading payout data…" />}
      {!loading && !error && result.items.length === 0 && (
        <EmptyState icon={Wallet} title="No records found" description="No agent earnings or payout settlements match your current filter." />
      )}

      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            {tab === 'agents' ? (
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                  <tr>
                    <th className="px-4 py-3">Agent</th>
                    <th className="px-4 py-3">Completed Trips</th>
                    <th className="px-4 py-3">Gross Earnings</th>
                    <th className="px-4 py-3">Commission</th>
                    <th className="px-4 py-3">Settled</th>
                    <th className="px-4 py-3">Pending</th>
                    <th className="px-4 py-3">Bank KYC</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {result.items.map((a) => (
                    <tr key={a.driverId} className="hover:bg-slate-50">
                      <td className="px-4 py-3"><p className="font-semibold text-[#0B1F4B]">{a.agentName}</p><p className="text-xs text-slate-500">{a.phoneMasked || '—'}</p></td>
                      <td className="px-4 py-3 tabular-nums">{a.completedBookings}</td>
                      <td className="px-4 py-3 font-medium tabular-nums">{formatCurrencyINR(a.grossTripEarningsInr)}</td>
                      <td className="px-4 py-3 tabular-nums text-slate-600">{formatCurrencyINR(a.platformCommissionInr)}</td>
                      <td className="px-4 py-3 tabular-nums text-emerald-700">{formatCurrencyINR(a.netSettledInr)}</td>
                      <td className="px-4 py-3 tabular-nums text-amber-700">{formatCurrencyINR(a.pendingSettlementInr)}</td>
                      <td className="px-4 py-3"><StatusBadge tone={a.bankVerificationStatus === 'APPROVED' ? 'success' : 'warning'}>{a.bankVerificationStatus || 'NOT_SUBMITTED'}</StatusBadge></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            ) : (
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                  <tr>
                    <th className="px-4 py-3">Reference</th>
                    <th className="px-4 py-3">Agent</th>
                    <th className="px-4 py-3">Account (Masked)</th>
                    <th className="px-4 py-3">Amount</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3">Initiated</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {result.items.map((p) => (
                    <tr key={p.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-mono text-xs font-semibold text-[#0B1F4B]">{p.referenceNumber}</td>
                      <td className="px-4 py-3">{p.agentName}</td>
                      <td className="px-4 py-3 font-mono text-xs text-slate-600">{p.bankAccountMasked} · {p.ifscCode}</td>
                      <td className="px-4 py-3 font-semibold tabular-nums">{formatCurrencyINR(p.amountInr)}</td>
                      <td className="px-4 py-3"><StatusBadge tone={p.status === 'PROCESSED' ? 'success' : p.status === 'FAILED' ? 'danger' : 'warning'}>{p.status}</StatusBadge></td>
                      <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(p.initiatedAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
          <PaginationBar page={page} totalPages={result.totalPages} totalElements={result.totalElements} onPageChange={setPage} />
        </div>
      )}
    </div>
  );
}
