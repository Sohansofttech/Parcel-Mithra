import { formatCurrencyINR, formatNumber } from '@/utils/formatters';

function formatShortDate(raw) {
  const value = String(raw || '');
  if (!value) return '';
  if (/^\d{4}-\d{2}-\d{2}/.test(value)) {
    const [, m, d] = value.split('-');
    return `${d}/${m}`;
  }
  return value.slice(-5);
}

/**
 * Lightweight, responsive SVG chart components with zero extra dependencies.
 */
export function MiniBarChart({
  data = [],
  valueKey,
  labelKey = 'label',
  color = '#1E6BFF',
  formatValue = formatNumber,
  height = 188,
  emptyMessage = 'No records are available for the selected date range.',
}) {
  if (!data.length) {
    return (
      <div className="flex h-[188px] items-center justify-center rounded-lg border border-dashed border-slate-200 bg-slate-50/70 px-6 text-center text-xs text-slate-500">
        {emptyMessage}
      </div>
    );
  }
  const shown = data.slice(-14);
  const values = shown.map((d) => Number(d[valueKey] || 0));
  const maxVal = Math.max(1, ...values);
  const hasNonZero = values.some((v) => v > 0);
  const axisTicks = hasNonZero ? [maxVal, Math.round(maxVal / 2), 0] : [0];

  return (
    <div className="w-full min-w-0">
      <div className="relative flex gap-2.5" style={{ height }}>
        {/* Subtle Y-axis labels */}
        <div className="flex w-12 shrink-0 flex-col justify-between pb-6 pt-1 text-right text-[10px] font-medium text-slate-400 tabular-nums">
          {axisTicks.map((tick, idx) => (
            <span key={`${tick}-${idx}`} className="truncate leading-none">
              {formatValue === formatCurrencyINR && tick >= 1000
                ? `₹${(tick / 1000).toFixed(tick % 1000 === 0 ? 0 : 1)}k`
                : formatValue(tick)}
            </span>
          ))}
        </div>

        <div className="relative flex min-w-0 flex-1 flex-col">
          {/* Horizontal gridlines */}
          <div className="pointer-events-none absolute inset-x-0 bottom-6 top-1 flex flex-col justify-between">
            {[0, 1, 2, 3].map((line) => (
              <div key={line} className="w-full border-t border-dashed border-slate-200/80" />
            ))}
          </div>

          {/* Bars */}
          <div className="relative z-10 flex flex-1 items-end gap-1.5 pb-6 pt-1 sm:gap-2">
            {shown.map((d, idx) => {
              const val = Number(d[valueKey] || 0);
              const pct = val > 0 ? Math.max(4, (val / maxVal) * 100) : 2;
              const barColor = val > 0 ? color : '#E2E8F0';
              return (
                <div
                  key={`${d[labelKey]}-${idx}`}
                  className="group relative flex h-full min-w-0 flex-1 items-end justify-center"
                >
                  <span className="pointer-events-none absolute -top-1 left-1/2 z-20 hidden -translate-x-1/2 whitespace-nowrap rounded-md bg-[#0B1F4B] px-1.5 py-0.5 text-[10px] font-semibold text-white shadow-sm group-hover:block tabular-nums">
                    {formatValue(val)}
                  </span>
                  <div
                    title={`${d[labelKey]}: ${formatValue(val)}`}
                    className="w-full max-w-[30px] rounded-t-md transition-opacity duration-150 group-hover:opacity-80"
                    style={{ height: `${pct}%`, backgroundColor: barColor }}
                  />
                </div>
              );
            })}
          </div>

          {/* Crisp non-overlapping X-axis date ticks */}
          <div className="pointer-events-none absolute inset-x-0 bottom-0 flex items-center justify-between text-[10px] font-medium text-slate-400">
            <span className="whitespace-nowrap">{formatShortDate(shown[0]?.[labelKey])}</span>
            {shown.length > 2 && (
              <span className="whitespace-nowrap">
                {formatShortDate(shown[Math.floor((shown.length - 1) / 2)]?.[labelKey])}
              </span>
            )}
            {shown.length > 1 && (
              <span className="whitespace-nowrap">{formatShortDate(shown[shown.length - 1]?.[labelKey])}</span>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}

export function DualLineSparkChart({ data = [], height = 188 }) {
  if (!data.length) {
    return (
      <div className="flex h-[188px] items-center justify-center rounded-lg border border-dashed border-slate-200 bg-slate-50/70 px-6 text-center text-xs text-slate-500">
        No booking trend records are available for the selected date range.
      </div>
    );
  }
  const width = 560;
  const padLeft = 36;
  const padRight = 14;
  const padTop = 14;
  const padBottom = 26;
  const innerW = width - padLeft - padRight;
  const innerH = height - padTop - padBottom;
  const maxVal = Math.max(
    1,
    ...data.map((d) =>
      Math.max(Number(d.bookings || 0), Number(d.completed || 0), Number(d.cancelled || 0))
    )
  );
  const stepX = data.length > 1 ? innerW / (data.length - 1) : innerW;

  const pointFor = (key, d, i) => {
    const x = padLeft + (data.length > 1 ? i * stepX : innerW / 2);
    const y = padTop + innerH - (Number(d[key] || 0) / maxVal) * innerH;
    return [x, y];
  };

  const pathFor = (key) =>
    data
      .map((d, i) => {
        const [x, y] = pointFor(key, d, i);
        return `${i === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`;
      })
      .join(' ');

  const areaFor = (key) => {
    if (data.length === 0) return '';
    const line = pathFor(key);
    const [lastX] = pointFor(key, data[data.length - 1], data.length - 1);
    const [firstX] = pointFor(key, data[0], 0);
    const baseY = padTop + innerH;
    return `${line} L${lastX.toFixed(1)},${baseY.toFixed(1)} L${firstX.toFixed(1)},${baseY.toFixed(1)} Z`;
  };

  const labelIndices =
    data.length <= 2
      ? data.map((_, i) => i)
      : [0, Math.floor((data.length - 1) / 2), data.length - 1];

  const totalBookings = data.reduce((sum, d) => sum + Number(d.bookings || 0), 0);
  const totalCompleted = data.reduce((sum, d) => sum + Number(d.completed || 0), 0);
  const totalCancelled = data.reduce((sum, d) => sum + Number(d.cancelled || 0), 0);

  return (
    <div className="w-full min-w-0">
      <svg
        viewBox={`0 0 ${width} ${height}`}
        className="h-auto w-full"
        role="img"
        aria-label="Booking activity chart"
      >
        <defs>
          <linearGradient id="pmBookingsArea" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#1E6BFF" stopOpacity="0.14" />
            <stop offset="100%" stopColor="#1E6BFF" stopOpacity="0.01" />
          </linearGradient>
        </defs>

        {[0, 0.5, 1].map((t) => {
          const y = padTop + innerH * t;
          const tickVal = Math.round(maxVal * (1 - t));
          return (
            <g key={t}>
              <line
                x1={padLeft}
                y1={y}
                x2={width - padRight}
                y2={y}
                stroke="#E2E8F0"
                strokeDasharray={t === 1 ? undefined : '3 3'}
              />
              <text
                x={padLeft - 8}
                y={y + 3}
                textAnchor="end"
                fontSize="10"
                fill="#94A3B8"
                fontFamily="Inter, system-ui, sans-serif"
              >
                {tickVal}
              </text>
            </g>
          );
        })}

        <path d={areaFor('bookings')} fill="url(#pmBookingsArea)" />
        <path d={pathFor('bookings')} fill="none" stroke="#1E6BFF" strokeWidth="2.25" strokeLinejoin="round" strokeLinecap="round" />
        <path d={pathFor('completed')} fill="none" stroke="#10B981" strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />
        <path d={pathFor('cancelled')} fill="none" stroke="#EF4444" strokeWidth="1.75" strokeDasharray="4 3" strokeLinejoin="round" strokeLinecap="round" />

        {labelIndices.map((idx) => {
          const [x] = pointFor('bookings', data[idx], idx);
          return (
            <text
              key={`${idx}-${data[idx]?.label}`}
              x={x}
              y={height - 6}
              textAnchor={idx === 0 ? 'start' : idx === data.length - 1 ? 'end' : 'middle'}
              fontSize="10"
              fill="#94A3B8"
              fontFamily="Inter, system-ui, sans-serif"
            >
              {formatShortDate(data[idx]?.label)}
            </text>
          );
        })}
      </svg>

      <div className="mt-3 flex flex-wrap items-center gap-x-5 gap-y-2 border-t border-slate-100 pt-3 text-xs text-slate-600">
        <span className="inline-flex items-center gap-1.5">
          <span className="h-2 w-2 rounded-full bg-[#1E6BFF]" />
          Total Bookings <strong className="font-semibold text-[#0B1F4B] tabular-nums">{formatNumber(totalBookings)}</strong>
        </span>
        <span className="inline-flex items-center gap-1.5">
          <span className="h-2 w-2 rounded-full bg-emerald-500" />
          Completed <strong className="font-semibold text-[#0B1F4B] tabular-nums">{formatNumber(totalCompleted)}</strong>
        </span>
        <span className="inline-flex items-center gap-1.5">
          <span className="h-2 w-2 rounded-full bg-rose-500" />
          Cancelled <strong className="font-semibold text-[#0B1F4B] tabular-nums">{formatNumber(totalCancelled)}</strong>
        </span>
      </div>
    </div>
  );
}

export function StatusDistributionBars({ items = [] }) {
  if (!items.length) {
    return (
      <div className="flex h-[188px] items-center justify-center rounded-lg border border-dashed border-slate-200 bg-slate-50/70 px-6 text-center text-xs text-slate-500">
        No booking status records are available yet.
      </div>
    );
  }
  const total = Math.max(1, items.reduce((sum, i) => sum + Number(i.count || 0), 0));
  const styleFor = (status) => {
    if (/COMPLETED/.test(status)) return { bar: 'bg-emerald-500', dot: 'bg-emerald-500' };
    if (/CANCELLED|EXPIRED/.test(status)) return { bar: 'bg-rose-500', dot: 'bg-rose-500' };
    if (/IN_TRANSIT|LOADING|ARRIVED/.test(status)) return { bar: 'bg-[#1E6BFF]', dot: 'bg-[#1E6BFF]' };
    if (/ASSIGNED/.test(status)) return { bar: 'bg-[#0B1F4B]', dot: 'bg-[#0B1F4B]' };
    return { bar: 'bg-amber-500', dot: 'bg-amber-500' };
  };

  return (
    <div className="space-y-3">
      {items.map((item) => {
        const count = Number(item.count || 0);
        const pct = Math.round((count / total) * 100);
        const s = styleFor(item.status || '');
        return (
          <div key={item.status} className="space-y-1.5">
            <div className="flex items-center justify-between gap-2 text-xs">
              <span className="inline-flex min-w-0 items-center gap-2 font-medium text-slate-700">
                <span className={`h-2 w-2 shrink-0 rounded-full ${s.dot}`} />
                <span className="truncate">{String(item.status || '').replace(/_/g, ' ')}</span>
              </span>
              <span className="shrink-0 font-semibold text-[#0B1F4B] tabular-nums">
                {formatNumber(count)}{' '}
                <span className="font-normal text-slate-400">({pct}%)</span>
              </span>
            </div>
            <div className="h-2 w-full overflow-hidden rounded-full bg-slate-100">
              <div
                className={`h-full rounded-full transition-all duration-300 ${s.bar}`}
                style={{ width: `${count > 0 ? Math.max(3, pct) : 0}%` }}
              />
            </div>
          </div>
        );
      })}
    </div>
  );
}

export function RevenueBarChart({ data = [] }) {
  return (
    <MiniBarChart
      data={data}
      valueKey="revenueInr"
      color="#0B1F4B"
      formatValue={formatCurrencyINR}
      emptyMessage="No verified revenue records are available for the selected date range."
    />
  );
}
