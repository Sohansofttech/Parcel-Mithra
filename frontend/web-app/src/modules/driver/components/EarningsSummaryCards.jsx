import { Banknote, IndianRupee, Percent, Sparkles, Wallet } from 'lucide-react';

const inrFormatter = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 2,
});

export function formatInr(amount) {
  return inrFormatter.format(Number(amount) || 0);
}

export function formatSignedInr(amount) {
  const numeric = Number(amount) || 0;
  const formatted = inrFormatter.format(Math.abs(numeric));
  return numeric < 0 ? `-${formatted}` : `+${formatted}`;
}

export function EarningsSummaryCards({ summary }) {
  const data = summary || {
    grossTripPayoutsInr: 0,
    platformCommissionInr: 0,
    bonusesAndAdjustmentsInr: 0,
    netEarningsInr: 0,
    settledInr: 0,
    pendingSettlementInr: 0,
    cashDueInr: 0,
    cashDueLimitInr: 1500,
    cashJobsBlocked: false,
  };

  return (
    <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-6">
      <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
        <div className="flex items-center justify-between text-xs font-medium text-slate-500">
          <span>Gross Trip Payouts</span>
          <IndianRupee className="h-4 w-4 text-brand-600" />
        </div>
        <p className="mt-2 font-display text-xl font-bold text-slate-900 tabular-nums">
          {formatInr(data.grossTripPayoutsInr)}
        </p>
        <p className="mt-1 text-[11px] text-slate-500">Before platform fee</p>
      </div>

      <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
        <div className="flex items-center justify-between text-xs font-medium text-slate-500">
          <span>Platform Commission</span>
          <Percent className="h-4 w-4 text-rose-500" />
        </div>
        <p className="mt-2 font-display text-xl font-bold text-rose-700 tabular-nums">
          {formatInr(data.platformCommissionInr)}
        </p>
        <p className="mt-1 text-[11px] text-slate-500">Ledger fee deductions</p>
      </div>

      <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
        <div className="flex items-center justify-between text-xs font-medium text-slate-500">
          <span>Bonuses &amp; Adjustments</span>
          <Sparkles className="h-4 w-4 text-signal-600" />
        </div>
        <p className="mt-2 font-display text-xl font-bold text-slate-900 tabular-nums">
          {formatInr(data.bonusesAndAdjustmentsInr)}
        </p>
        <p className="mt-1 text-[11px] text-slate-500">Peak incentives &amp; credits</p>
      </div>

      <div className="rounded-xl border border-brand-200 bg-brand-50/60 p-4 shadow-sm">
        <div className="flex items-center justify-between text-xs font-semibold text-brand-900">
          <span>Net Earnings</span>
          <Wallet className="h-4 w-4 text-brand-600" />
        </div>
        <p className="mt-2 font-display text-xl font-bold text-brand-900 tabular-nums">
          {formatInr(data.netEarningsInr)}
        </p>
        <p className="mt-1 text-[11px] text-brand-700">Synced with driver_earnings</p>
      </div>

      <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
        <p className="text-xs font-medium text-slate-500">Settlement Split</p>
        <div className="mt-2 space-y-1 text-xs">
          <div className="flex items-center justify-between gap-2">
            <span className="text-slate-600">Settled</span>
            <span className="font-semibold text-emerald-700 tabular-nums">
              {formatInr(data.settledInr)}
            </span>
          </div>
          <div className="flex items-center justify-between gap-2">
            <span className="text-slate-600">Pending</span>
            <span className="font-semibold text-signal-600 tabular-nums">
              {formatInr(data.pendingSettlementInr)}
            </span>
          </div>
        </div>
      </div>

      <div className="rounded-xl border border-amber-200 bg-signal-50/60 p-4 shadow-sm">
        <div className="flex items-center justify-between text-xs font-medium text-amber-900">
          <span>Cash Commission Due</span>
          <Banknote className="h-4 w-4 text-signal-600" />
        </div>
        <p className="mt-2 font-display text-xl font-bold text-amber-950 tabular-nums">
          {formatInr(data.cashDueInr)}
        </p>
        <p className="mt-1 text-[11px] text-amber-800">
          {data.cashJobsBlocked
            ? 'COD paused — limit reached'
            : `Limit: ${formatInr(data.cashDueLimitInr || 1500)}`}
        </p>
      </div>
    </div>
  );
}
