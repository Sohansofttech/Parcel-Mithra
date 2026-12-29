import { CheckCircle2, Circle } from 'lucide-react';
import { BOOKING_STATUS } from '@/constants/appConstants';
import { StatusBadge } from '@/components/common/StatusBadge';
import { cn } from '@/utils/formatters';

export const SHIPMENT_STAGES = Object.freeze([
  { key: 'RECEIVED', label: 'Booking Received' },
  { key: 'ASSIGNED', label: 'Agent Assigned' },
  { key: 'PICKED_UP', label: 'Pickup Completed' },
  { key: 'IN_TRANSIT', label: 'In Transit' },
  { key: 'DELIVERED', label: 'Delivered' },
]);

const STATUS_TO_STAGE_INDEX = Object.freeze({
  [BOOKING_STATUS.REQUESTED]: 0,
  [BOOKING_STATUS.SEARCHING_DRIVER]: 0,
  [BOOKING_STATUS.DRIVER_ASSIGNED]: 1,
  [BOOKING_STATUS.DRIVER_ARRIVED_PICKUP]: 1,
  [BOOKING_STATUS.LOADING]: 2,
  [BOOKING_STATUS.IN_TRANSIT]: 3,
  [BOOKING_STATUS.ARRIVED_DROP]: 3,
  [BOOKING_STATUS.COMPLETED]: 4,
});

export function getShipmentStageIndex(status) {
  if (!status || !(status in STATUS_TO_STAGE_INDEX)) {
    return -1;
  }
  return STATUS_TO_STAGE_INDEX[status];
}

export function ShipmentProgress({ status }) {
  const activeStage = getShipmentStageIndex(status);

  if (activeStage < 0) {
    const isTerminalNegative =
      status === BOOKING_STATUS.EXPIRED || String(status || '').startsWith('CANCELLED_');
    return (
      <div className="flex items-center justify-between gap-3 rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-xs text-slate-600">
        <span>Shipment progress unavailable for current status</span>
        <StatusBadge tone={isTerminalNegative ? 'danger' : 'neutral'}>
          {status || 'UNKNOWN'}
        </StatusBadge>
      </div>
    );
  }

  return (
    <ol aria-label="Shipment progress" className="grid grid-cols-2 gap-2 sm:grid-cols-5">
      {SHIPMENT_STAGES.map((stage, index) => {
        const isDone = index <= activeStage;
        const isCurrent = index === activeStage;
        return (
          <li
            key={stage.key}
            className={cn(
              'flex items-center gap-2 rounded-lg border px-2.5 py-2 text-xs font-medium',
              isCurrent
                ? 'border-brand-300 bg-brand-50 text-brand-800'
                : isDone
                  ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                  : 'border-slate-200 bg-slate-50 text-slate-500'
            )}
          >
            {isDone ? (
              <CheckCircle2 className="h-3.5 w-3.5 shrink-0" />
            ) : (
              <Circle className="h-3.5 w-3.5 shrink-0 text-slate-400" />
            )}
            <span className="truncate">{stage.label}</span>
          </li>
        );
      })}
    </ol>
  );
}
