import { EmptyState } from '@/components/feedback/EmptyState';
import { StatusBadge } from '@/components/common/StatusBadge';

export function ModulePlaceholderPage({ icon, title, description, plannedEndpoint }) {
  return (
    <div className="space-y-6">
      <div>
        <h2 className="font-display text-2xl font-bold text-slate-900">{title}</h2>
        <p className="mt-1 text-sm text-slate-600">{description}</p>
      </div>

      <EmptyState
        icon={icon}
        title="Module reserved for upcoming phase"
        description="This placeholder intentionally contains no fake bookings, mock payments, or simulated tracking data."
        action={
          plannedEndpoint ? (
            <StatusBadge tone="info">Planned API: {plannedEndpoint}</StatusBadge>
          ) : null
        }
      />
    </div>
  );
}
