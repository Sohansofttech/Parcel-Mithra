import parcelMithraMark from '@/assets/parcel-mithra-mark.svg';
import { cn } from '@/utils/formatters';

export function BrandMark({
  className = '',
  showWordmark = true,
  subtitle = 'SMART LOGISTICS & DELIVERY',
  tone = 'dark',
  size = 'md',
  markSrc = parcelMithraMark,
}) {
  const textColor = tone === 'light' ? 'text-white' : 'text-[#0B1F4B]';
  const subColor = tone === 'light' ? 'text-blue-200' : 'text-slate-600';
  const iconSize =
    size === 'sm'
      ? 'h-8 w-8'
      : size === 'lg'
        ? 'h-11 w-11'
        : size === 'header'
          ? 'h-[60px] w-[60px] sm:h-[80px] sm:w-[80px] object-contain'
          : 'h-9 w-9 sm:h-10 sm:w-10';
  const wordSize =
    size === 'sm'
      ? 'text-sm sm:text-base'
      : size === 'lg'
        ? 'text-lg sm:text-xl'
        : 'text-sm sm:text-base lg:text-lg';

  return (
    <div className={cn('inline-flex min-w-0 items-center gap-2 sm:gap-2.5', className)}>
      <img
        src={markSrc}
        alt="PARCEL MITHRA logo mark"
        className={cn(iconSize, 'shrink-0 rounded-xl shadow-sm')}
      />
      {showWordmark && (
        <div className="min-w-0 leading-none">
          <span
            className={cn(
              'block whitespace-nowrap font-display font-extrabold tracking-[0.04em]',
              wordSize,
              textColor
            )}
          >
            PARCEL MITHRA
          </span>
          {subtitle && (
            <span
              className={cn(
                'mt-0.5 hidden whitespace-nowrap text-[9.5px] font-semibold uppercase tracking-[0.11em] sm:block',
                subColor
              )}
            >
              {subtitle}
            </span>
          )}
        </div>
      )}
    </div>
  );
}
