import { Info } from 'lucide-react';
import { StatusBadge } from '@/components/common/StatusBadge';

/**
 * Explicitly indicates when a view is backed by local demo state because
 * the corresponding Spring Boot endpoint is not yet available.
 */
export function DemoDataBanner({ endpoint, className = '' }) {
  return (
    <div
      role="status"
      className={`flex flex-wrap items-center justify-between gap-3 rounded-xl border border-amber-200 bg-amber-50/80 px-4 py-3 text-xs text-amber-900 ${className}`}
    >
      <div className="flex items-center gap-2.5">
        <Info className="h-4 w-4 shrink-0 text-amber-600" />
        <span>
          <strong>Local Demo State:</strong> Backend endpoint{' '}
          {endpoint ? <code className="rounded bg-amber-100 px-1.5 py-0.5 font-mono">{endpoint}</code> : 'is'}{' '}
          not connected yet. Changes are stored locally in your browser for UI verification.
        </span>
      </div>
      <StatusBadge tone="warning">Demo Fallback</StatusBadge>
    </div>
  );
}
