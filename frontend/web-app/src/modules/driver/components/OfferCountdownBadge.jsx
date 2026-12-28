import { useEffect, useRef, useState } from 'react';
import { Clock } from 'lucide-react';
import { StatusBadge } from '@/components/common/StatusBadge';

function computeRemainingSeconds(expiresAt) {
  if (!expiresAt) return 0;
  const targetMs = new Date(expiresAt).getTime();
  if (Number.isNaN(targetMs)) return 0;
  return Math.max(0, Math.floor((targetMs - Date.now()) / 1000));
}

function formatMmSs(totalSeconds) {
  const mins = Math.floor(totalSeconds / 60);
  const secs = totalSeconds % 60;
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
}

export function OfferCountdownBadge({
  expiresAt,
  offerStatus = 'AVAILABLE',
  onExpire,
}) {
  const [remainingSeconds, setRemainingSeconds] = useState(() =>
    computeRemainingSeconds(expiresAt)
  );
  const expiredFiredRef = useRef(false);
  const onExpireRef = useRef(onExpire);

  useEffect(() => {
    onExpireRef.current = onExpire;
  }, [onExpire]);

  useEffect(() => {
    expiredFiredRef.current = false;
    const initial = computeRemainingSeconds(expiresAt);
    setRemainingSeconds(initial);

    if (offerStatus !== 'AVAILABLE') {
      return undefined;
    }

    if (initial <= 0) {
      if (!expiredFiredRef.current) {
        expiredFiredRef.current = true;
        onExpireRef.current?.();
      }
      return undefined;
    }

    const intervalId = setInterval(() => {
      const next = computeRemainingSeconds(expiresAt);
      setRemainingSeconds(next);

      if (next <= 0) {
        clearInterval(intervalId);
        if (!expiredFiredRef.current) {
          expiredFiredRef.current = true;
          onExpireRef.current?.();
        }
      }
    }, 1000);

    return () => clearInterval(intervalId);
  }, [expiresAt, offerStatus]);

  if (offerStatus === 'ACCEPTED') {
    return <StatusBadge tone="success">Accepted</StatusBadge>;
  }

  if (offerStatus === 'DECLINED') {
    return <StatusBadge tone="neutral">Declined</StatusBadge>;
  }

  const isExpired = offerStatus === 'EXPIRED' || remainingSeconds <= 0;
  const tone = isExpired
    ? 'danger'
    : remainingSeconds < 30
      ? 'danger'
      : remainingSeconds < 60
        ? 'warning'
        : 'info';

  return (
    <StatusBadge tone={tone} className="tabular-nums">
      <Clock className="h-3 w-3" />
      {isExpired ? '00:00 · Expired' : `Expires in ${formatMmSs(remainingSeconds)}`}
    </StatusBadge>
  );
}
