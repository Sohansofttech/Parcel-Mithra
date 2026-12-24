import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '@/hooks/useAuth';
import { LoadingState } from '@/components/feedback/LoadingState';
import { ROUTES } from '@/constants/appConstants';

/**
 * Role-based route guard.
 * When Supabase Auth is configured (VITE_SUPABASE_URL & VITE_SUPABASE_ANON_KEY),
 * unauthenticated users are redirected to login and mismatched roles to /unauthorized.
 * During initial foundation preview (auth not yet configured), portal shells render
 * with an explicit foundation notice so layouts can be inspected safely.
 */
export function ProtectedRoute({ allowedRoles = [], children }) {
  const { isAuthenticated, isAuthConfigured, role, loading } = useAuth();
  const location = useLocation();

  if (loading) {
    return <LoadingState label="Verifying session…" />;
  }

  if (!isAuthConfigured) {
    return children;
  }

  if (!isAuthenticated) {
    return <Navigate to={ROUTES.LOGIN} state={{ from: location }} replace />;
  }

  if (allowedRoles.length > 0 && !allowedRoles.includes(role)) {
    return <Navigate to={ROUTES.UNAUTHORIZED} replace />;
  }

  return children;
}
