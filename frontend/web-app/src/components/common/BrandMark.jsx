import movoraMark from '@/assets/movora-mark.svg';
import { cn } from '@/utils/formatters';

export function BrandMark({
  className = '',
  showWordmark = true,
  subtitle = 'Smart Urban Logistics',
  tone = 'dark',
  size = 'md',
}) {
  const textColor = tone === 'light' ? 'text-white' : 'text-brand-900';
  const subColor = tone === 'light' ? 'text-slate-300' : 'text-slate-500';
  const iconSize = size === 'sm' ? 'h-8 w-8' : size === 'lg' ? 'h-11 w-11' : 'h-9 w-9';
  const wordSize = size === 'sm' ? 'text-base' : size === 'lg' ? 'text-xl' : 'text-lg';

  return (
    <div className={cn('inline-flex items-center gap-2.5', className)}>
      <img
        src={movoraMark}
        alt="MOVORA logo mark"
        className={cn(iconSize, 'shrink-0 rounded-xl shadow-sm')}
      />
      {showWordmark && (
        <div className="leading-none">
          <span className={cn('font-display font-extrabold tracking-[0.06em]', wordSize, textColor)}>
            MOVORA
          </span>
          {subtitle && (
            <span
              className={cn(
                'mt-0.5 block text-[10px] font-semibold uppercase tracking-[0.14em]',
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
