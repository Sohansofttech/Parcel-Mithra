import { BarChart3 } from 'lucide-react';
import { EmptyState } from '@/components/feedback/EmptyState';

export function AdminHomePage() {
  return (
    <div className="space-y-6">
      <div className="grid gap-4 sm:grid-cols-4">
        {[
          { label: 'Active Bookings', value: '—', note: 'GET /api/v1/admin/bookings' },
          { label: 'Verified Drivers', value: '—', note: 'GET /api/v1/admin/drivers' },
          { label: 'Pending KYC', value: '—', note: 'Supabase Storage docs' },
          { label: 'Gross Revenue', value: '—', note: 'Verified payments ledger' },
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
        icon={BarChart3}
        title="PARCEL MITHRA operations console ready"
        description="Connect Supabase PostgreSQL and SUPER_ADMIN JWT claims to enable live fleet dispatch monitoring, fare rule controls, and driver verification."
      />
    </div>
  );
}
