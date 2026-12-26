import { Link } from 'react-router-dom';
import { AlertCircle, ChevronLeft, ChevronRight, Info, Lock, RefreshCw } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { IS_DEV_DIRECT_PORTAL_MODE, LOCAL_DEMO_MODE, ROUTES } from '@/constants/appConstants';

export function LocalDemoBanner({ moduleName = 'this module' }) {
  if (!LOCAL_DEMO_MODE) return null;
  return (
    <div
      role="status"
      className="flex flex-wrap items-start gap-2.5 rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-xs text-[#0B1F4B]"
    >
      <Info className="mt-0.5 h-4 w-4 shrink-0 text-[#1E6BFF]" />
      <div>
        <p className="font-semibold">
          LOCAL DEMO MODE · Read-only preview (protected backend data hidden)
        </p>
        <p className="mt-0.5 text-slate-700">
          Real sensitive records in {moduleName} stay protected by Spring Security and Supabase
          RLS. No mock API success responses or real PII are exposed. Set{' '}
          <code className="rounded bg-white px-1 py-0.5 font-mono text-[11px]">
            VITE_AUTH_REQUIRED=true
          </code>{' '}
          and sign in as a <code className="font-mono text-[11px]">SUPER_ADMIN</code> to view live
          protected records and perform actions.
        </p>
      </div>
    </div>
  );
}

export function ApiErrorBanner({ message, onRetry }) {
  if (!message) return null;
  const isAuthError =
    /protected backend data|authentication required|access denied|sign in/i.test(message);

  if (isAuthError) {
    return (
      <div
        role="alert"
        className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3.5 text-sm text-amber-900"
      >
        <div className="flex items-start gap-2.5">
          <Lock className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" />
          <div>
            <p className="font-semibold">{message}</p>
            <p className="mt-0.5 text-xs text-amber-800">
              {IS_DEV_DIRECT_PORTAL_MODE
                ? 'To manage Customers, Drivers, Two-Wheelers, Bookings, KYC, Zones, Categories, Support, Notifications, and Settings, configure Supabase Auth in frontend/web-app/.env, set VITE_AUTH_REQUIRED=true, and sign in as a SUPER_ADMIN.'
                : 'Sign in with an active SUPER_ADMIN account provisioned in public.user_roles.'}
            </p>
          </div>
        </div>
        <div className="flex shrink-0 items-center gap-2">
          {!IS_DEV_DIRECT_PORTAL_MODE && (
            <Link to={ROUTES.LOGIN}>
              <Button size="sm">Sign in</Button>
            </Link>
          )}
          {onRetry && (
            <Button variant="outline" size="sm" onClick={onRetry}>
              <RefreshCw className="h-3.5 w-3.5" />
              Retry
            </Button>
          )}
        </div>
      </div>
    );
  }

  return (
    <div
      role="alert"
      className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800"
    >
      <div className="flex items-center gap-2">
        <AlertCircle className="h-4 w-4 shrink-0" />
        <span>{message}</span>
      </div>
      {onRetry && (
        <Button variant="outline" size="sm" onClick={onRetry}>
          <RefreshCw className="h-3.5 w-3.5" />
          Retry
        </Button>
      )}
    </div>
  );
}

export function KpiCard({ label, value, icon: Icon, note, tone = 'default' }) {
  const toneStyles = {
    default: 'bg-[#EFF5FF] text-[#1E6BFF]',
    success: 'bg-emerald-50 text-emerald-700',
    warning: 'bg-amber-50 text-amber-700',
    danger: 'bg-rose-50 text-rose-700',
  };

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-start justify-between gap-3">
        <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">{label}</p>
        {Icon && (
          <span
            className={`inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-lg ${toneStyles[tone] || toneStyles.default}`}
          >
            <Icon className="h-4 w-4" />
          </span>
        )}
      </div>
      <p className="mt-2 font-display text-2xl font-bold text-[#0B1F4B] tabular-nums">{value}</p>
      {note && <p className="mt-1 text-xs text-slate-500">{note}</p>}
    </div>
  );
}

export function PaginationBar({ page, totalPages, totalElements, onPageChange }) {
  if (totalElements === 0 && totalPages <= 1) return null;
  return (
    <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 bg-white px-4 py-3 text-xs text-slate-600">
      <span className="tabular-nums">
        Page {page + 1} of {Math.max(1, totalPages)} · {totalElements} records
      </span>
      <div className="flex items-center gap-2">
        <Button
          variant="outline"
          size="sm"
          disabled={page <= 0}
          onClick={() => onPageChange(page - 1)}
        >
          <ChevronLeft className="h-3.5 w-3.5" />
          Prev
        </Button>
        <Button
          variant="outline"
          size="sm"
          disabled={page + 1 >= totalPages}
          onClick={() => onPageChange(page + 1)}
        >
          Next
          <ChevronRight className="h-3.5 w-3.5" />
        </Button>
      </div>
    </div>
  );
}

export function PageHeader({ title, description, actions }) {
  return (
    <div className="flex flex-wrap items-start justify-between gap-4">
      <div>
        <h2 className="font-display text-2xl font-bold text-[#0B1F4B]">{title}</h2>
        {description && <p className="mt-1 text-sm text-slate-600">{description}</p>}
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
    </div>
  );
}

export function ReasonModal({
  open,
  title,
  description,
  confirmLabel = 'Confirm',
  requireReason = true,
  submitting = false,
  onCancel,
  onConfirm,
}) {
  if (!open) return null;

  const handleSubmit = (event) => {
    event.preventDefault();
    const formData = new FormData(event.currentTarget);
    const reason = String(formData.get('reason') || '').trim();
    if (requireReason && reason.length < 5) return;
    onConfirm(reason);
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4"
    >
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-xl"
      >
        <h3 className="font-display text-lg font-bold text-[#0B1F4B]">{title}</h3>
        {description && <p className="mt-1.5 text-sm text-slate-600">{description}</p>}
        <div className="mt-4">
          <label htmlFor="modal-reason" className="block text-sm font-medium text-slate-700">
            {requireReason ? 'Reason (required, min 5 characters)' : 'Notes (optional)'}
          </label>
          <textarea
            id="modal-reason"
            name="reason"
            rows={3}
            required={requireReason}
            minLength={requireReason ? 5 : 0}
            maxLength={500}
            placeholder={requireReason ? 'Provide clear audit reason…' : 'Optional review notes…'}
            className="mt-1.5 block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-[#1E6BFF] focus:outline-none focus:ring-2 focus:ring-[#1E6BFF]/20"
          />
        </div>
        <div className="mt-5 flex justify-end gap-2">
          <Button variant="outline" size="sm" onClick={onCancel} disabled={submitting}>
            Cancel
          </Button>
          <Button type="submit" size="sm" disabled={submitting}>
            {submitting ? 'Saving…' : confirmLabel}
          </Button>
        </div>
      </form>
    </div>
  );
}
