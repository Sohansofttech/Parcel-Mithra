import parcelMithraLogo from '@/assets/parcel-mithra-logo.png';
import { cn } from '@/utils/formatters';

export function BrandMark({
  className = '',
  showWordmark = true,
  subtitle = 'PICKED UP. DELIVERED. SIMPLIFIED.',
  tone = 'dark',
  size = 'md',
  markSrc = parcelMithraLogo,
}) {
  const textColor = tone === 'light' ? 'text-white' : 'text-[#0B1F4B]';
  const subColor = tone === 'light' ? 'text-blue-200' : 'text-slate-600';
  const iconSize =
    size === 'sm'
      ? 'h-8 w-8'
      : size === 'lg'
        ? 'h-11 w-11'
        : size === 'header'
          ? 'h-12 w-12 sm:h-16 sm:w-16 object-contain'
          : 'h-9 w-9 sm:h-10 sm:w-10';
  const wordSize =
    size === 'sm'
      ? 'text-sm sm:text-base'
      : size === 'lg'
        ? 'text-lg sm:text-xl'
        : size === 'header'
          ? 'text-base sm:text-lg'
          : 'text-sm sm:text-base lg:text-lg';

  return (
    <div className={cn('inline-flex min-w-0 items-center gap-2.5 sm:gap-3', className)}>
      <img
        src={markSrc}
        alt="PARCEL MITHRA official logo"
        className={cn(iconSize, 'shrink-0 rounded-lg bg-white object-contain')}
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
