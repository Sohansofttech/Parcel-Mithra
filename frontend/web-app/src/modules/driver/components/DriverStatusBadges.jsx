import { StatusBadge } from '@/components/common/StatusBadge';
import { DRIVER_AVAILABILITY, KYC_STATUS } from '@/constants/appConstants';

const AVAILABILITY_META = {
  [DRIVER_AVAILABILITY.ONLINE]: {
    tone: 'success',
    label: 'Online · Ready',
    dotClass: 'bg-emerald-500',
  },
  [DRIVER_AVAILABILITY.ON_TRIP]: {
    tone: 'info',
    label: 'On Trip',
    dotClass: 'bg-brand-600',
  },
  [DRIVER_AVAILABILITY.OFFLINE]: {
    tone: 'neutral',
    label: 'Offline',
    dotClass: 'bg-slate-400',
  },
};

const KYC_META = {
  [KYC_STATUS.APPROVED]: {
    tone: 'success',
    label: 'KYC Approved',
  },
  [KYC_STATUS.PENDING]: {
    tone: 'warning',
    label: 'KYC Pending Review',
  },
  [KYC_STATUS.REJECTED]: {
    tone: 'danger',
    label: 'KYC Rejected',
  },
  [KYC_STATUS.NOT_SUBMITTED]: {
    tone: 'neutral',
    label: 'KYC Not Submitted',
  },
};

export function AvailabilityStatusBadge({
  status = DRIVER_AVAILABILITY.OFFLINE,
  kycStatus,
}) {
  const effectiveStatus =
    kycStatus &&
    kycStatus !== KYC_STATUS.APPROVED &&
    status === DRIVER_AVAILABILITY.ONLINE
      ? DRIVER_AVAILABILITY.OFFLINE
      : status;
  const meta =
    AVAILABILITY_META[effectiveStatus] ||
    AVAILABILITY_META[DRIVER_AVAILABILITY.OFFLINE];
  return (
    <StatusBadge tone={meta.tone}>
      <span className={`h-1.5 w-1.5 rounded-full ${meta.dotClass}`} />
      {meta.label}
    </StatusBadge>
  );
}

export function KycStatusBadge({ status = KYC_STATUS.NOT_SUBMITTED }) {
  const meta = KYC_META[status] || KYC_META[KYC_STATUS.NOT_SUBMITTED];
  return <StatusBadge tone={meta.tone}>{meta.label}</StatusBadge>;
}
