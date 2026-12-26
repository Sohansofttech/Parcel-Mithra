import { Check, CircleDot } from 'lucide-react';
import {
  TRIP_STAGES,
  getStageIndex,
} from '@/modules/driver/utils/tripStateMachine';
import { cn } from '@/utils/formatters';

function formatStageTime(isoString) {
  if (!isoString) return null;
  const parsed = new Date(isoString);
  if (Number.isNaN(parsed.getTime())) return null;
  return parsed.toLocaleTimeString('en-IN', {
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function TripProgressStepper({
  currentStatus,
  stageTimestamps = {},
}) {
  const currentIndex = getStageIndex(currentStatus);

  return (
    <ol aria-label="Trip progress" className="space-y-3">
      {TRIP_STAGES.map((stage, index) => {
        const isCompleted =
          index < currentIndex ||
          (currentIndex === TRIP_STAGES.length - 1 &&
            index === TRIP_STAGES.length - 1);
        const isCurrent = index === currentIndex && !isCompleted;
        const timestamp = formatStageTime(stageTimestamps[stage.timestampKey]);

        return (
          <li
            key={stage.key}
            className={cn(
              'flex items-start gap-3 rounded-lg border px-3.5 py-2.5 transition',
              isCurrent
                ? 'border-brand-300 bg-brand-50/60'
                : isCompleted
                  ? 'border-emerald-200 bg-emerald-50/40'
                  : 'border-slate-200 bg-white'
            )}
          >
            <div
              className={cn(
                'mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-xs font-bold',
                isCompleted
                  ? 'bg-emerald-600 text-white'
                  : isCurrent
                    ? 'bg-brand-600 text-white'
                    : 'bg-slate-100 text-slate-500'
              )}
            >
              {isCompleted ? (
                <Check className="h-3.5 w-3.5" />
              ) : isCurrent ? (
                <CircleDot className="h-3.5 w-3.5" />
              ) : (
                index + 1
              )}
            </div>

            <div className="min-w-0 flex-1">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <p
                  className={cn(
                    'text-sm font-semibold',
                    isCurrent
                      ? 'text-brand-900'
                      : isCompleted
                        ? 'text-emerald-900'
                        : 'text-slate-600'
                  )}
                >
                  {stage.label}
                </p>
                {timestamp && (
                  <span className="text-[11px] font-medium text-slate-500 tabular-nums">
                    {timestamp}
                  </span>
                )}
              </div>
              <p className="text-xs text-slate-500">{stage.description}</p>
            </div>
          </li>
        );
      })}
    </ol>
  );
}
