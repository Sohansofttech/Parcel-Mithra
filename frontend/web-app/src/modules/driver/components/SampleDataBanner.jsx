import { AlertTriangle } from 'lucide-react';
import { StatusBadge } from '@/components/common/StatusBadge';
import { cn } from '@/utils/formatters';

export function SampleDataBanner({ isSampleData = true, className = '' }) {
  if (!isSampleData) {
    return null;
  }

  return (
    <div
      role="status"
      aria-live="polite"
      className={cn(
        'flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-300 bg-signal-50 px-4 py-2.5 text-xs text-amber-950',
        className
      )}
    >
      <div className="flex items-center gap-2.5">
        <AlertTriangle className="h-4 w-4 shrink-0 text-signal-600" />
        <div>
          <span className="font-semibold">
            SAMPLE DATA — Development Preview Only
          </span>
          <span className="ml-2 text-amber-800">
            Showing local Bengaluru two-wheeler fixtures. Connect the Spring Boot API to load live records.
          </span>
        </div>
      </div>
      <StatusBadge tone="warning">SAMPLE DATA</StatusBadge>
    </div>
  );
}
