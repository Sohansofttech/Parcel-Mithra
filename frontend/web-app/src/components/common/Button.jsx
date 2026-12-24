import { cn } from '@/utils/formatters';

const VARIANTS = {
  primary: 'bg-brand-600 text-white shadow-sm hover:bg-brand-700 focus-visible:ring-brand-500',
  secondary: 'bg-brand-900 text-white shadow-sm hover:bg-brand-800 focus-visible:ring-brand-700',
  outline: 'border border-slate-300 bg-white text-brand-900 hover:bg-slate-50 focus-visible:ring-brand-400',
  ghost: 'text-slate-700 hover:bg-slate-100 hover:text-brand-900 focus-visible:ring-brand-400',
};

const SIZES = {
  sm: 'px-3 py-1.5 text-sm',
  md: 'px-4 py-2.5 text-sm',
  lg: 'px-5 py-3 text-base',
};

export function Button({
  variant = 'primary',
  size = 'md',
  className = '',
  type = 'button',
  ...props
}) {
  return (
    <button
      type={type}
      className={cn(
        'inline-flex items-center justify-center gap-2 rounded-lg font-medium transition focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-50',
        VARIANTS[variant] || VARIANTS.primary,
        SIZES[size] || SIZES.md,
        className
      )}
      {...props}
    />
  );
}
