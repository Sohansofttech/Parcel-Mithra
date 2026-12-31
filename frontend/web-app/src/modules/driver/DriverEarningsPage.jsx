import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  Banknote,
  CheckCircle2,
  Landmark,
  ShieldCheck,
  Wallet,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { DRIVER_ROUTES, EARNING_ENTRY_TYPE, KYC_STATUS } from '@/constants/appConstants';
import { useDriverPortal } from '@/modules/driver/context/DriverPortalContext';
import { KycStatusBadge } from '@/modules/driver/components/DriverStatusBadges';
import {
  EarningsSummaryCards,
  formatInr,
  formatSignedInr,
} from '@/modules/driver/components/EarningsSummaryCards';
import { TripHistoryList } from '@/modules/driver/components/TripHistoryList';
import {
  DriverApiErrorBanner,
  DriverLoadingState,
} from '@/modules/driver/components/DriverStateFeedback';
import * as driverEarningsService from '@/services/driver/driverEarningsService';
import * as driverJobService from '@/services/driver/driverJobService';
import * as driverSupportService from '@/services/driver/driverSupportService';
import { cn, formatErrorMessage } from '@/utils/formatters';

const PERIOD_OPTIONS = [
  { key: 'today', label: 'Today' },
  { key: 'week', label: 'This Week' },
  { key: 'month', label: 'This Month' },
  { key: 'all', label: 'All Time' },
];

const ENTRY_TYPE_TONE = {
  [EARNING_ENTRY_TYPE.TRIP_PAYOUT]: 'success',
  [EARNING_ENTRY_TYPE.BONUS]: 'info',
  [EARNING_ENTRY_TYPE.ADJUSTMENT]: 'info',
  [EARNING_ENTRY_TYPE.PLATFORM_COMMISSION]: 'neutral',
  [EARNING_ENTRY_TYPE.PENALTY]: 'danger',
  [EARNING_ENTRY_TYPE.WITHDRAWAL]: 'warning',
};

function formatDateTime(isoString) {
  if (!isoString) return null;
  const parsed = new Date(isoString);
  if (Number.isNaN(parsed.getTime())) return isoString;
  return parsed.toLocaleString('en-IN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  });
}

export function DriverEarningsPage() {
  const { profile, isOffline } = useDriverPortal();
  const [activeTab, setActiveTab] = useState('LEDGER');
  const [period, setPeriod] = useState('all');

  const [summary, setSummary] = useState(null);
  const [ledger, setLedger] = useState([]);
  const [tripHistory, setTripHistory] = useState([]);
  const [payouts, setPayouts] = useState([]);
  const [codOverview, setCodOverview] = useState(null);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [showSettlePanel, setShowSettlePanel] = useState(false);
  const [settlementRef, setSettlementRef] = useState('');
  const [submittingSettle, setSubmittingSettle] = useState(false);
  const [settleError, setSettleError] = useState(null);
  const [settleTicket, setSettleTicket] = useState(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [summaryRes, ledgerRes, historyRes, payoutsRes, codRes] = await Promise.all([
        driverEarningsService.getEarningsSummary({ period }),
        driverEarningsService.listEarningsLedger({ period }),
        driverJobService.getTripHistory(),
        driverEarningsService.listPayouts(),
        driverEarningsService.getCodOverview(),
      ]);

      setSummary(summaryRes.data);
      setLedger(Array.isArray(ledgerRes.data) ? ledgerRes.data : []);
      setTripHistory(Array.isArray(historyRes.data) ? historyRes.data : []);
      setPayouts(Array.isArray(payoutsRes.data) ? payoutsRes.data : []);
      setCodOverview(codRes.data || null);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, [period]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const cashDueInr = Number(summary?.cashDueInr ?? profile?.cashDueInr ?? 0);
  const cashDueLimitInr = Number(summary?.cashDueLimitInr ?? profile?.cashDueLimitInr ?? 1500);
  const cashJobsBlocked = Boolean(summary?.cashJobsBlocked ?? profile?.cashJobsBlocked);
  const cashRatioPct = cashDueLimitInr > 0
    ? Math.min(100, Math.round((cashDueInr / cashDueLimitInr) * 100))
    : 0;
  const bankDetails = profile?.bankDetails || null;
  const bankVerificationStatus = bankDetails?.verificationStatus || KYC_STATUS.NOT_SUBMITTED;

  const handleRequestCashSettlement = async (event) => {
    event.preventDefault();
    setSettleError(null);
    setSubmittingSettle(true);
    try {
      const cleanRef = settlementRef.trim();
      const res = await driverSupportService.createSupportTicket({
        category: 'PAYOUT_OR_CASH',
        subject: `COD cash commission settlement (${formatInr(cashDueInr)})`,
        description: cleanRef
          ? `Requesting verification and clearance of COD cash commission due (${formatInr(cashDueInr)}). Transfer/UTR reference: ${cleanRef}.`
          : `Requesting operations instructions/link to settle COD cash commission due (${formatInr(cashDueInr)}).`,
      });
      setSettleTicket(res.data);
      setShowSettlePanel(false);
      setSettlementRef('');
    } catch (err) {
      setSettleError(formatErrorMessage(err));
    } finally {
      setSubmittingSettle(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="font-display text-2xl font-bold text-slate-900">
            Earnings &amp; Trip History
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            Append-only payout ledger synchronized with driver_earnings and completed two-wheeler trips.
          </p>
        </div>

        {/* Period Filter */}
        <div
          role="group"
          aria-label="Earnings period filter"
          className="inline-flex rounded-lg border border-slate-200 bg-white p-1"
        >
          {PERIOD_OPTIONS.map((opt) => (
            <button
              key={opt.key}
              type="button"
              onClick={() => setPeriod(opt.key)}
              aria-pressed={period === opt.key}
              className={cn(
                'rounded-md px-3 py-1.5 text-xs font-semibold transition',
                period === opt.key
                  ? 'bg-brand-600 text-white'
                  : 'text-slate-600 hover:text-slate-900'
              )}
            >
              {opt.label}
            </button>
          ))}
        </div>
      </div>

      {error && (
        <DriverApiErrorBanner
          error={error}
          title="Unable to load earnings and trip history"
          onRetry={loadData}
        />
      )}

      {loading ? (
        <DriverLoadingState label="Loading earnings ledger and trip history…" />
      ) : (
        <>
          <EarningsSummaryCards summary={summary} />

          {/* Cash-on-Delivery Settlement & Unblock Card */}
          {(cashDueInr > 0 || cashJobsBlocked) && (
            <section
              aria-label="Cash-on-delivery commission settlement"
              className={cn(
                'rounded-xl border p-5 shadow-sm',
                cashJobsBlocked
                  ? 'border-rose-200 bg-rose-50/70'
                  : 'border-amber-200 bg-signal-50/70'
              )}
            >
              <div className="flex flex-wrap items-start justify-between gap-4">
                <div className="space-y-1.5">
                  <div className="flex flex-wrap items-center gap-2">
                    {cashJobsBlocked ? (
                      <AlertTriangle className="h-4 w-4 text-rose-600" />
                    ) : (
                      <Banknote className="h-4 w-4 text-signal-600" />
                    )}
                    <h3 className="font-display text-sm font-bold text-slate-900">
                      {cashJobsBlocked
                        ? 'COD Orders Paused — Settle Cash Commission Due'
                        : 'Cash Commission Balance'}
                    </h3>
                    <StatusBadge tone={cashJobsBlocked ? 'danger' : 'warning'}>
                      {cashJobsBlocked ? 'COD Blocked' : `${cashRatioPct}% of limit`}
                    </StatusBadge>
                  </div>
                  <p className="text-xs text-slate-700">
                    {cashJobsBlocked
                      ? 'Your unpaid Cash-on-Delivery platform commission reached the limit. Settle your cash balance with operations to resume receiving COD offers.'
                      : 'Platform commission from Cash-on-Delivery trips is tracked here. Settle before reaching the limit to keep COD offers active.'}
                  </p>
                  <div className="h-2 w-full max-w-sm overflow-hidden rounded-full bg-white/80 ring-1 ring-slate-200">
                    <div
                      className={cn(
                        'h-full rounded-full transition-all',
                        cashJobsBlocked ? 'bg-rose-600' : 'bg-signal-500'
                      )}
                      style={{ width: `${cashRatioPct}%` }}
                    />
                  </div>
                </div>

                <Button
                  type="button"
                  size="sm"
                  variant={cashJobsBlocked ? 'primary' : 'outline'}
                  disabled={isOffline}
                  onClick={() => {
                    setShowSettlePanel((prev) => !prev);
                    setSettleError(null);
                  }}
                >
                  {showSettlePanel ? 'Hide Settlement Form' : 'Settle Cash Due'}
                </Button>
              </div>

              {settleTicket && (
                <div
                  role="status"
                  className="mt-4 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-xs text-emerald-950"
                >
                  <div className="flex items-center gap-2">
                    <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
                    <span>
                      Settlement request <strong>{settleTicket.ticketNumber}</strong> logged with operations. Cash ledger updates once verified.
                    </span>
                  </div>
                  <Link
                    to={DRIVER_ROUTES.support}
                    className="font-semibold text-brand-700 hover:underline"
                  >
                    View Ticket →
                  </Link>
                </div>
              )}

              {showSettlePanel && (
                <form
                  onSubmit={handleRequestCashSettlement}
                  className="mt-4 space-y-3 rounded-xl border border-slate-200 bg-white p-4 text-xs"
                >
                  <p className="font-semibold text-slate-900">
                    Request Cash Commission Settlement ({formatInr(cashDueInr)})
                  </p>
                  <p className="text-slate-600">
                    Online self-pay checkout for COD commission requires the Shared Backend Razorpay settlement module. In the meantime, submit your bank/UPI transfer UTR or request a hub/operations clearance link below.
                  </p>
                  <div>
                    <label
                      htmlFor="cod-settlement-utr"
                      className="block font-medium text-slate-700"
                    >
                      UPI / Bank Transfer UTR Reference (Optional)
                    </label>
                    <input
                      id="cod-settlement-utr"
                      type="text"
                      value={settlementRef}
                      onChange={(e) => setSettlementRef(e.target.value)}
                      placeholder="e.g. UTR436512890123 (leave blank to request payment link)"
                      className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-xs text-slate-900 focus:border-brand-500 focus:outline-none"
                    />
                  </div>
                  {settleError && (
                    <p role="alert" className="text-rose-700">
                      {settleError}
                    </p>
                  )}
                  <div className="flex flex-wrap justify-end gap-2">
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      onClick={() => setShowSettlePanel(false)}
                    >
                      Cancel
                    </Button>
                    <Button type="submit" size="sm" disabled={submittingSettle || isOffline}>
                      {submittingSettle ? 'Submitting…' : 'Submit Settlement Request'}
                    </Button>
                  </div>
                </form>
              )}
            </section>
          )}

          {/* Payout Bank Verification Strip */}
          <section
            aria-label="Payout bank verification status"
            className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 bg-white px-4 py-3 text-xs shadow-sm"
          >
            <div className="flex flex-wrap items-center gap-2.5">
              <ShieldCheck className="h-4 w-4 shrink-0 text-brand-600" />
              <span className="font-semibold text-slate-900">Payout Bank Account:</span>
              {bankDetails ? (
                <span className="text-slate-700">
                  {bankDetails.bankName} · {bankDetails.accountNumberMasked} ({bankDetails.ifscCode})
                </span>
              ) : (
                <span className="text-slate-500">No payout bank account saved yet</span>
              )}
              <KycStatusBadge status={bankVerificationStatus} />
            </div>
            <Link
              to={DRIVER_ROUTES.profile}
              className="font-semibold text-brand-700 hover:underline"
            >
              {bankDetails ? 'Manage Bank Details →' : 'Add Bank Account →'}
            </Link>
          </section>

          {/* View Tabs */}
          <div className="flex flex-wrap gap-2 border-b border-slate-200 pb-3">
            {[
              { key: 'LEDGER', label: `Earnings Ledger (${ledger.length})` },
              { key: 'HISTORY', label: `Trip History (${tripHistory.length})` },
              { key: 'PAYOUTS', label: `Bank Payouts (${payouts.length})` },
              { key: 'COD', label: 'COD settlements' },
            ].map((tab) => (
              <button
                key={tab.key}
                type="button"
                onClick={() => setActiveTab(tab.key)}
                className={cn(
                  'rounded-lg px-4 py-2 text-xs font-semibold transition',
                  activeTab === tab.key
                    ? 'bg-brand-600 text-white shadow-sm'
                    : 'border border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                )}
              >
                {tab.label}
              </button>
            ))}
          </div>

          {activeTab === 'LEDGER' ? (
            ledger.length === 0 ? (
              <EmptyState
                icon={Wallet}
                title="No ledger entries for this period"
                description="Completed two-wheeler payouts, bonuses, and settlements will appear here."
              />
            ) : (
              <>
                {/* Desktop Table */}
                <div className="hidden overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm md:block">
                  <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
                    <thead className="bg-slate-50 text-[11px] font-semibold uppercase tracking-wide text-slate-500">
                      <tr>
                        <th className="px-4 py-3">Date</th>
                        <th className="px-4 py-3">Entry Type</th>
                        <th className="px-4 py-3">Booking</th>
                        <th className="px-4 py-3">Description</th>
                        <th className="px-4 py-3">Settlement</th>
                        <th className="px-4 py-3 text-right">Amount (INR)</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {ledger.map((entry) => {
                        const positive = Number(entry.amountInr) >= 0;
                        return (
                          <tr key={entry.id} className="hover:bg-slate-50/70">
                            <td className="whitespace-nowrap px-4 py-3 text-slate-600">
                              {formatDateTime(entry.createdAt)}
                            </td>
                            <td className="whitespace-nowrap px-4 py-3">
                              <StatusBadge
                                tone={ENTRY_TYPE_TONE[entry.entryType] || 'neutral'}
                              >
                                {entry.entryType}
                              </StatusBadge>
                            </td>
                            <td className="whitespace-nowrap px-4 py-3 font-mono">
                              {entry.bookingNumber ? (
                                <Link
                                  to={DRIVER_ROUTES.requests}
                                  className="font-semibold text-brand-700 hover:underline"
                                >
                                  {entry.bookingNumber}
                                </Link>
                              ) : (
                                <span className="text-slate-400">—</span>
                              )}
                            </td>
                            <td className="px-4 py-3 text-slate-700">
                              {entry.description}
                            </td>
                            <td className="whitespace-nowrap px-4 py-3">
                              {entry.settledAt ? (
                                <StatusBadge tone="success">Settled</StatusBadge>
                              ) : (
                                <StatusBadge tone="warning">Pending</StatusBadge>
                              )}
                            </td>
                            <td
                              className={cn(
                                'whitespace-nowrap px-4 py-3 text-right font-semibold tabular-nums',
                                positive ? 'text-emerald-700' : 'text-rose-700'
                              )}
                            >
                              {formatSignedInr(entry.amountInr)}
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>

                {/* Mobile Cards */}
                <ul className="space-y-3 md:hidden">
                  {ledger.map((entry) => {
                    const positive = Number(entry.amountInr) >= 0;
                    return (
                      <li
                        key={entry.id}
                        className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm"
                      >
                        <div className="flex items-start justify-between gap-2">
                          <div className="space-y-1">
                            <StatusBadge
                              tone={ENTRY_TYPE_TONE[entry.entryType] || 'neutral'}
                            >
                              {entry.entryType}
                            </StatusBadge>
                            <p className="text-xs font-medium text-slate-900">
                              {entry.description}
                            </p>
                          </div>
                          <span
                            className={cn(
                              'font-display text-base font-bold tabular-nums',
                              positive ? 'text-emerald-700' : 'text-rose-700'
                            )}
                          >
                            {formatSignedInr(entry.amountInr)}
                          </span>
                        </div>
                        <div className="mt-2.5 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-2 text-[11px] text-slate-500">
                          <span>{formatDateTime(entry.createdAt)}</span>
                          <div className="flex items-center gap-2">
                            {entry.bookingNumber && (
                              <span className="font-mono font-semibold text-brand-700">
                                {entry.bookingNumber}
                              </span>
                            )}
                            <StatusBadge
                              tone={entry.settledAt ? 'success' : 'warning'}
                            >
                              {entry.settledAt ? 'Settled' : 'Pending'}
                            </StatusBadge>
                          </div>
                        </div>
                      </li>
                    );
                  })}
                </ul>
              </>
            )
          ) : activeTab === 'HISTORY' ? (
            <TripHistoryList trips={tripHistory} />
          ) : activeTab === 'COD' ? (
            <div className="space-y-4">
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
                <div className="rounded-xl border bg-white p-4"><p className="text-xs text-slate-500">COD collected</p><b>{formatInr(codOverview?.summary?.totalCodCollectedInr || 0)}</b></div>
                <div className="rounded-xl border bg-white p-4"><p className="text-xs text-slate-500">Commission due</p><b>{formatInr(codOverview?.summary?.commissionInr || 0)}</b></div>
                <div className="rounded-xl border bg-white p-4"><p className="text-xs text-slate-500">Outstanding</p><b>{formatInr(codOverview?.summary?.outstandingInr || 0)}</b></div>
                <div className="rounded-xl border bg-white p-4"><p className="text-xs text-slate-500">COD access</p><StatusBadge tone={codOverview?.summary?.codBlocked ? 'danger' : 'success'}>{codOverview?.summary?.codBlocked ? 'BLOCKED' : 'ACTIVE'}</StatusBadge>{codOverview?.summary?.blockReason && <p className="mt-1 text-xs text-rose-700">{codOverview.summary.blockReason}</p>}</div>
              </div>
              <div className="rounded-xl border border-slate-200 bg-white p-4">
                <h3 className="mb-3 font-semibold">COD collection history</h3>
                {codOverview?.collections?.length ? <ul className="divide-y">{codOverview.collections.map((row) => <li key={row.bookingId} className="flex justify-between gap-3 py-2 text-sm"><span>{row.bookingNumber} · {formatDateTime(row.collectedAt)}</span><b>{formatInr(row.amountInr)}</b></li>)}</ul> : <p className="text-sm text-slate-500">No COD collections recorded.</p>}
                <h3 className="mb-2 mt-5 font-semibold">Verified settlements</h3>
                {codOverview?.settlements?.length ? <ul className="divide-y">{codOverview.settlements.map((row) => <li key={row.id} className="flex flex-wrap justify-between gap-2 py-2 text-sm"><span>{row.referenceNumber} · {row.reason} · {formatDateTime(row.settledAt)}</span><b>{formatInr(row.amountInr)}</b></li>)}</ul> : <p className="text-sm text-slate-500">No settlements recorded.</p>}
              </div>
            </div>
          ) : payouts.length === 0 ? (
            <EmptyState
              icon={Landmark}
              title="No bank payouts yet"
              description="Weekly bank transfers to your verified account will appear here once settled."
            />
          ) : (
            <ul className="space-y-3">
              {payouts.map((payout) => (
                <li
                  key={payout.id}
                  className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm"
                >
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-xs font-semibold text-slate-800">
                        {payout.referenceNumber}
                      </span>
                      <StatusBadge
                        tone={payout.status === 'PROCESSED' ? 'success' : 'warning'}
                      >
                        {payout.status}
                      </StatusBadge>
                    </div>
                    <p className="text-xs text-slate-600">
                      Bank: {payout.bankAccountMasked} ({payout.ifscCode})
                    </p>
                    <p className="text-[11px] text-slate-400">
                      Settled: {formatDateTime(payout.settledAt || payout.initiatedAt)}
                    </p>
                  </div>
                  <span className="font-display text-lg font-bold text-emerald-700 tabular-nums">
                    {formatInr(payout.amountInr)}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </div>
  );
}
