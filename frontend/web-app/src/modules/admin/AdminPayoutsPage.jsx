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
  const [settlementHistory, setSettlementHistory] = useState(null);
  const [settlementOpen, setSettlementOpen] = useState(false);
  const [settlementDriverName, setSettlementDriverName] = useState('');
  const [settlementLoading, setSettlementLoading] = useState(false);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const [sumRes, listRes] = await Promise.all([
        adminApi.getPayoutSummary(signal),
        tab === 'agents'
          ? adminApi.getAgentEarnings({ search, page, size: 20 }, signal)
          : tab === 'cod'
            ? adminApi.getCodDues({ search, page, size: 20 }, signal)
            : tab === 'banks'
              ? adminApi.getBankAccounts({ status: statusFilter, search, page, size: 20 }, signal)
              : adminApi.getManagedPayouts({ status: statusFilter, page, size: 20 }, signal),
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
        description="Audited COD reconciliation, bank verification, driver earnings and external payout history."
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
          <Button variant={tab === 'agents' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('agents'); setStatusFilter(''); setPage(0); }}>Agent-wise Earnings</Button>
          <Button variant={tab === 'cod' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('cod'); setStatusFilter(''); setPage(0); }}>COD Dues</Button>
          <Button variant={tab === 'banks' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('banks'); setStatusFilter(''); setPage(0); }}>Bank Accounts</Button>
          <Button variant={tab === 'history' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('history'); setStatusFilter(''); setPage(0); }}>Payout History</Button>
        </div>
        <div className="flex flex-wrap gap-2">
          {tab !== 'history' && <input type="search" value={search} onChange={(e) => { setSearch(e.target.value); setPage(0); }} placeholder="Search driver name or phone…" className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm" />}
          {(tab === 'banks' || tab === 'history') && (
          <select value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }} className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm">
            <option value="">All Statuses</option>
            {tab === 'banks' ? <><option value="PENDING">PENDING</option><option value="APPROVED">APPROVED</option><option value="REJECTED">REJECTED</option></> : <><option value="PENDING">PENDING</option><option value="PROCESSING">PROCESSING</option><option value="SUCCESSFUL">SUCCESSFUL</option><option value="FAILED">FAILED</option></>}
          </select>
          )}
        </div>
      </div>

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading payout data…" />}
      {!loading && !error && result.items.length === 0 && (
        <EmptyState icon={Wallet} title="No records found" description={`No ${tab === 'cod' ? 'COD dues' : tab === 'banks' ? 'bank accounts' : tab === 'agents' ? 'agent earnings' : 'payouts'} matched your current filter.`} />
      )}

      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            {tab === 'cod' ? (
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600"><tr><th className="px-4 py-3">Driver</th><th className="px-4 py-3">Collected</th><th className="px-4 py-3">Commission</th><th className="px-4 py-3">Settled</th><th className="px-4 py-3">Outstanding</th><th className="px-4 py-3">COD Access</th><th className="px-4 py-3">Actions</th></tr></thead>
                <tbody className="divide-y divide-slate-200">{result.items.map((d) => <tr key={d.driverId}>
                  <td className="px-4 py-3"><b>{d.driverName}</b><div className="text-xs text-slate-500">{d.phoneMasked}</div></td>
                  <td className="px-4 py-3">{formatCurrencyINR(d.totalCodCollectedInr)}</td><td className="px-4 py-3">{formatCurrencyINR(d.commissionInr)}</td><td className="px-4 py-3">{formatCurrencyINR(d.settledInr)}</td><td className="px-4 py-3 font-semibold">{formatCurrencyINR(d.outstandingInr)}</td>
                  <td className="px-4 py-3"><StatusBadge tone={d.codBlocked ? 'danger' : 'success'}>{d.codBlocked ? 'BLOCKED' : 'ACTIVE'}</StatusBadge>{d.blockReason && <div className="mt-1 max-w-xs text-xs text-slate-500">{d.blockReason}</div>}</td>
                  <td className="px-4 py-3"><div className="flex flex-wrap gap-2"><Button size="sm" variant="outline" onClick={async()=>{const amount=window.prompt('Verified settlement amount (INR)');if(!amount)return;const referenceNumber=window.prompt('Settlement reference number');if(!referenceNumber)return;const reason=window.prompt('Settlement reason / verification details');if(!reason||!window.confirm(`Record ₹${amount} settlement for ${d.driverName}?`))return;try{await adminApi.recordCodSettlement(d.driverId,{amountInr:Number(amount),referenceNumber,reason});await load();}catch(e){setError(formatErrorMessage(e));}}}>Record settlement</Button><Button size="sm" variant="outline" onClick={async()=>{setSettlementDriverName(d.driverName);setSettlementHistory(null);setSettlementOpen(true);setSettlementLoading(true);try{const response=await adminApi.getCodSettlements(d.driverId);setSettlementHistory(response.data||[]);}catch(e){setSettlementHistory([]);setError(formatErrorMessage(e));}finally{setSettlementLoading(false);}}}>History</Button><Button size="sm" variant="outline" onClick={async()=>{const reason=window.prompt(d.codBlocked?'Reason for unblocking COD':'Reason for blocking COD');if(!reason||!window.confirm(`${d.codBlocked?'Unblock':'Block'} COD for ${d.driverName}?`))return;try{await adminApi.setCodAccess(d.driverId,{blocked:!d.codBlocked,reason});await load();}catch(e){setError(formatErrorMessage(e));}}}>{d.codBlocked?'Unblock COD':'Block COD'}</Button></div></td>
                </tr>)}</tbody>
              </table>
            ) : tab === 'banks' ? (
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600"><tr><th className="px-4 py-3">Driver</th><th className="px-4 py-3">Account holder</th><th className="px-4 py-3">Bank</th><th className="px-4 py-3">Masked account</th><th className="px-4 py-3">IFSC</th><th className="px-4 py-3">Status / reason</th><th className="px-4 py-3">Review</th></tr></thead>
                <tbody className="divide-y divide-slate-200">{result.items.map((b) => <tr key={b.driverId}><td className="px-4 py-3"><b>{b.driverName}</b><div className="text-xs text-slate-500">{b.phoneMasked}</div></td><td className="px-4 py-3">{b.accountHolderName}</td><td className="px-4 py-3">{b.bankName}</td><td className="px-4 py-3 font-mono">{b.accountNumberMasked}</td><td className="px-4 py-3 font-mono">{b.ifscCode}</td><td className="px-4 py-3"><StatusBadge tone={b.status==='APPROVED'?'success':b.status==='REJECTED'?'danger':'warning'}>{b.status}</StatusBadge>{b.rejectionReason&&<div className="mt-1 text-xs text-rose-700">{b.rejectionReason}</div>}</td><td className="px-4 py-3"><div className="flex gap-2"><Button size="sm" variant="outline" disabled={b.status==='APPROVED'} onClick={async()=>{if(!window.confirm(`Approve bank account for ${b.driverName}?`))return;try{await adminApi.reviewBankAccount(b.driverId,{status:'APPROVED'});await load();}catch(e){setError(formatErrorMessage(e));}}}>Approve</Button><Button size="sm" variant="outline" disabled={b.status==='REJECTED'} onClick={async()=>{const reason=window.prompt('Required rejection reason');if(!reason)return;try{await adminApi.reviewBankAccount(b.driverId,{status:'REJECTED',reason});await load();}catch(e){setError(formatErrorMessage(e));}}}>Reject</Button></div></td></tr>)}</tbody>
              </table>
            ) : tab === 'agents' ? (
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
                    <th className="px-4 py-3">Payout action</th>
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
                      <td className="px-4 py-3"><Button size="sm" variant="outline" disabled={a.bankVerificationStatus!=='APPROVED'||Number(a.pendingSettlementInr)<=0} onClick={async()=>{const amount=window.prompt(`Payout amount (eligible: ${formatCurrencyINR(a.pendingSettlementInr)})`);if(!amount)return;const referenceNumber=window.prompt('Unique internal payout reference');if(!referenceNumber||!window.confirm(`Create a pending payout record for ${a.agentName}?`))return;try{await adminApi.createPayout({driverId:a.driverId,amountInr:Number(amount),referenceNumber});await load();}catch(e){setError(formatErrorMessage(e));}}}>Create payout record</Button></td>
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
                    <th className="px-4 py-3">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {result.items.map((p) => (
                    <tr key={p.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-mono text-xs font-semibold text-[#0B1F4B]">{p.referenceNumber}</td>
                      <td className="px-4 py-3">{p.driverName || p.agentName}</td>
                      <td className="px-4 py-3 font-mono text-xs text-slate-600">{p.bankAccountMasked} · {p.ifscCode}</td>
                      <td className="px-4 py-3 font-semibold tabular-nums">{formatCurrencyINR(p.amountInr)}</td>
                      <td className="px-4 py-3"><StatusBadge tone={p.status === 'SUCCESSFUL' ? 'success' : p.status === 'FAILED' ? 'danger' : 'warning'}>{p.status}</StatusBadge></td>
                      <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(p.initiatedAt)}</td>
                      <td className="px-4 py-3"><div className="flex flex-wrap gap-1"><Button size="sm" variant="outline" disabled={['SUCCESSFUL','FAILED'].includes(p.status)} onClick={async()=>{const status=window.prompt('Set status: PROCESSING, SUCCESSFUL, or FAILED');if(!status)return;const payload={status:status.toUpperCase()};if(payload.status==='SUCCESSFUL')payload.externalTransferReference=window.prompt('Verified external bank transfer reference')||'';if(payload.status==='FAILED')payload.failureReason=window.prompt('Failure reason')||'';if(!window.confirm(`Update payout ${p.referenceNumber} to ${payload.status}?`))return;try{await adminApi.updateManagedPayout(p.id,payload);await load();}catch(e){setError(formatErrorMessage(e));}}}>Update status</Button></div></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
          <PaginationBar page={page} totalPages={result.totalPages} totalElements={result.totalElements} onPageChange={setPage} />
        </div>
      )}
      {settlementOpen && <div role="dialog" aria-modal="true" className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4"><section className="max-h-[85vh] w-full max-w-2xl overflow-y-auto rounded-xl bg-white p-5 shadow-xl"><div className="flex items-center justify-between"><h2 className="font-semibold text-[#0B1F4B]">COD settlements · {settlementDriverName}</h2><Button variant="outline" size="sm" onClick={()=>setSettlementOpen(false)}>Close</Button></div>{settlementLoading?<LoadingState label="Loading settlement history…"/>:settlementHistory?.length===0?<p className="mt-4 text-sm text-slate-500">No verified settlements recorded.</p>:<div className="mt-4 divide-y rounded-lg border">{settlementHistory?.map((item)=><div key={item.id} className="p-3"><div className="flex flex-wrap justify-between gap-2"><b>{item.referenceNumber} · {formatCurrencyINR(item.amountInr)}</b><span className="text-xs text-slate-500">{formatDateTime(item.settledAt)}</span></div><p className="mt-1 text-sm text-slate-700">{item.reason}</p><p className="mt-1 text-xs text-slate-500">Verified by Admin ID {item.verifiedBy}</p></div>)}</div>}</section></div>}
    </div>
  );
}
