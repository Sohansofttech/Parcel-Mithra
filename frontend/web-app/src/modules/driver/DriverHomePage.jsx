import { Navigation, ShieldAlert } from 'lucide-react';
import { EmptyState } from '@/components/feedback/EmptyState';

export function DriverHomePage() {
  return (
    <div className="space-y-6">
      <div className="grid gap-4 sm:grid-cols-3">
        {[
          { label: 'Duty Status', value: 'OFFLINE', note: 'PUT /api/v1/drivers/availability' },
          { label: 'Today’s Trips', value: '—', note: 'No live trip feed wired yet' },
          { label: 'Verified Earnings', value: '—', note: 'Synced from driver_earnings ledger' },
        ].map((card) => (
          <div key={card.label} className="rounded-xl border border-slate-200 bg-white p-5">
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{card.label}</p>
            <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
              {card.value}
            </p>
            <p className="mt-1 text-xs text-slate-500">{card.note}</p>
          </div>
        ))}
      </div>

      <EmptyState
        icon={Navigation}
        title="PARCEL MITHRA driver partner workspace ready"
        description="Driver onboarding, KYC verification, duty availability toggles, and live GPS publishing will be implemented in the next phase."
        action={
          <div className="inline-flex items-center gap-2 rounded-lg bg-slate-100 px-3 py-1.5 text-xs text-slate-600">
            <ShieldAlert className="h-3.5 w-3.5" />
            Protected by DRIVER role on backend
          </div>
        }
      />
    </div>
  );
}
