import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '@/hooks/useAuth';
import { LoadingState } from '@/components/feedback/LoadingState';
import {
  IS_DEV_DIRECT_PORTAL_MODE,
  LOCAL_ADMIN_DASHBOARD_PREVIEW,
  LOCAL_CUSTOMER_DEMO_MODE,
  ROLES,
  ROUTES,
} from '@/constants/appConstants';
import { isCustomerPreviewDismissed, isCustomerPreviewEnabled } from '@/utils/customerPreview';

/**
 * Role-based route guard.
 * - During temporary local-development direct navigation (`IS_DEV_DIRECT_PORTAL_MODE`),
 *   portals render directly without login screens or auth redirects.
 * - `LOCAL_ADMIN_DASHBOARD_PREVIEW` opens only the Super Admin dashboard and customer preview
 *   routes on localhost; privileged operations still require backend authentication.
 *   This mode is always disabled in production builds (`import.meta.env.PROD`).
 * - `isCustomerPreview` (`VITE_CUSTOMER_PREVIEW=true` + `import.meta.env.DEV === true`)
 *   permits read-only visual preview of CUSTOMER routes only.
 * - When auth is enabled (production builds or `VITE_AUTH_REQUIRED=true`),
 *   unauthenticated users redirect to `/auth/login` and mismatched roles to `/unauthorized`.
 * Backend APIs remain protected by Spring Security regardless of frontend route guards.
 */
export function ProtectedRoute({ allowedRoles = [], children }) {
  const { isAuthenticated, isAuthConfigured, isCustomerPreview, role, user, loading } = useAuth();
  const location = useLocation();

  const isLocalAdminDashboardPreview =
    LOCAL_ADMIN_DASHBOARD_PREVIEW &&
    [ROUTES.SUPER_ADMIN_DASHBOARD, ROUTES.SUPER_ADMIN_CUSTOMERS].includes(location.pathname);

  const isDevCustomerPreview =
    isCustomerPreviewEnabled() &&
    !isCustomerPreviewDismissed() &&
    isCustomerPreview &&
    allowedRoles.includes(ROLES.CUSTOMER);

  const isLocalCustomerDemo =
    !isAuthenticated &&
    LOCAL_CUSTOMER_DEMO_MODE &&
    !isCustomerPreviewDismissed() &&
    allowedRoles.includes(ROLES.CUSTOMER);

  if (IS_DEV_DIRECT_PORTAL_MODE || isLocalAdminDashboardPreview || isDevCustomerPreview || isLocalCustomerDemo) {
    return children;
  }

  if (loading) {
    return <LoadingState label="Verifying session…" />;
  }

  if (!isAuthConfigured) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50 p-6">
        <div className="w-full max-w-md rounded-2xl border border-amber-200 bg-white p-8 text-center shadow-sm">
          <h1 className="font-display text-xl font-bold text-[#0B1F4B]">
            Authentication configuration required
          </h1>
          <p className="mt-2 text-sm text-slate-600">
            Set <code className="rounded bg-slate-100 px-1 py-0.5 font-mono text-xs">VITE_SUPABASE_URL</code>{' '}
            and{' '}
            <code className="rounded bg-slate-100 px-1 py-0.5 font-mono text-xs">
              VITE_SUPABASE_PUBLISHABLE_KEY
            </code>{' '}
            in <code className="rounded bg-slate-100 px-1 py-0.5 font-mono text-xs">frontend/web-app/.env</code>{' '}
            and restart Vite to sign in.
          </p>
        </div>
      </div>
    );
  }

  if (!isAuthenticated) {
    return <Navigate to={ROUTES.LOGIN} state={{ from: location }} replace />;
  }

  const effectiveRoles =
    Array.isArray(user?.roles) && user.roles.length > 0
      ? user.roles
      : role
        ? [role]
        : [];

  if (allowedRoles.length > 0 && !allowedRoles.some((allowed) => effectiveRoles.includes(allowed))) {
    return <Navigate to={ROUTES.UNAUTHORIZED} replace />;
  }

  return children;
}
