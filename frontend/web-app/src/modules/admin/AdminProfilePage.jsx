import { useNavigate } from 'react-router-dom';
import { LogOut, RefreshCw, ShieldCheck } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { useAuth } from '@/hooks/useAuth';
import { IS_DEV_DIRECT_PORTAL_MODE, ROUTES } from '@/constants/appConstants';
import { PageHeader } from './components/AdminUi';

export function AdminProfilePage() {
  const { user, role, isAuthConfigured, isAuthenticated, signOut, refresh } = useAuth();
  const navigate = useNavigate();

  const handleSignOut = async () => {
    await signOut();
    navigate(IS_DEV_DIRECT_PORTAL_MODE ? ROUTES.HOME : ROUTES.LOGIN, { replace: true });
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Profile & Session Security"
        description={
          IS_DEV_DIRECT_PORTAL_MODE
            ? 'Direct local-development portal navigation is active. Backend APIs remain protected by Spring Security.'
            : 'Inspect your authenticated role claim, Supabase session state, and sign-out controls.'
        }
      />

      <div className="grid gap-6 md:grid-cols-2">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center gap-2 text-[#0B1F4B]">
            <ShieldCheck className="h-5 w-5 text-[#1E6BFF]" />
            <h3 className="font-display text-base font-bold">Account Identity</h3>
          </div>
          <dl className="mt-4 space-y-3 text-sm">
            <div>
              <dt className="text-xs font-medium text-slate-500">Full name</dt>
              <dd className="font-semibold text-slate-900">
                {user?.fullName || (IS_DEV_DIRECT_PORTAL_MODE ? 'Local dev preview (no session)' : 'Not signed in')}
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Mobile Phone (OTP Identity)</dt>
              <dd className="text-slate-900">{user?.phone || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Email</dt>
              <dd className="text-slate-900">{user?.email || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Authoritative Role (app_metadata)</dt>
              <dd className="mt-1">
                <StatusBadge tone={role === 'SUPER_ADMIN' ? 'success' : IS_DEV_DIRECT_PORTAL_MODE ? 'info' : 'warning'}>
                  {role || (IS_DEV_DIRECT_PORTAL_MODE ? 'DEV_PREVIEW' : 'NONE')}
                </StatusBadge>
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Frontend Navigation Mode</dt>
              <dd className="mt-1">
                <StatusBadge tone={IS_DEV_DIRECT_PORTAL_MODE ? 'info' : isAuthConfigured ? 'success' : 'warning'}>
                  {IS_DEV_DIRECT_PORTAL_MODE
                    ? 'DEV_DIRECT_PORTAL_MODE'
                    : isAuthConfigured
                      ? 'AUTH_CONFIGURED'
                      : 'NOT_CONFIGURED'}
                </StatusBadge>
              </dd>
            </div>
          </dl>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="font-display text-base font-bold text-[#0B1F4B]">Session Controls</h3>
          <p className="mt-1.5 text-sm text-slate-600">
            Access tokens are validated server-side by Spring Security (Mobile OTP HS256 JWT and
            Supabase Auth ES256 JWKS). Frontend route guards are strictly UX conveniences.
          </p>
          <div className="mt-6 flex flex-wrap gap-3">
            <Button
              variant="outline"
              size="sm"
              disabled={!isAuthenticated}
              onClick={() => refresh()}
            >
              <RefreshCw className="h-3.5 w-3.5" />
              Refresh Session Token
            </Button>
            <Button
              variant="secondary"
              size="sm"
              disabled={!isAuthenticated}
              onClick={handleSignOut}
            >
              <LogOut className="h-3.5 w-3.5" />
              Sign Out
            </Button>
          </div>
        </div>
      </div>
    </div>
  );
}
