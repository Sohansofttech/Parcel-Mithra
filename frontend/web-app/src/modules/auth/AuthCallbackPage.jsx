import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { AlertCircle, CheckCircle2, Loader2 } from 'lucide-react';
import { BrandMark } from '@/components/common/BrandMark';
import { Button } from '@/components/common/Button';
import { getPortalRouteForRole, ROUTES } from '@/constants/appConstants';
import { extractRoleFromSession, getActiveSession, onAuthStateChange } from '@/services/auth/authService';
import { supabase } from '@/services/auth/supabaseClient';

function parseCallbackError(location) {
  const searchParams = new URLSearchParams(location.search || '');
  const hashParams = new URLSearchParams((location.hash || '').replace(/^#/, ''));
  return (
    searchParams.get('error_description') ||
    hashParams.get('error_description') ||
    searchParams.get('error') ||
    hashParams.get('error') ||
    ''
  );
}

export function AuthCallbackPage() {
  const location = useLocation();
  const navigate = useNavigate();
  const [status, setStatus] = useState('verifying');
  const [errorMessage, setErrorMessage] = useState('');

  useEffect(() => {
    let active = true;
    let fallbackTimer = null;

    const urlError = parseCallbackError(location);
    if (urlError) {
      setStatus('error');
      setErrorMessage(urlError);
      return undefined;
    }

    const navigateForSession = (session) => {
      if (!active) return;
      if (session?.access_token) {
        setStatus('verified');
        const postAuthRedirect =
          typeof sessionStorage !== 'undefined'
            ? sessionStorage.getItem('pmPostAuthRedirect')
            : null;
        if (postAuthRedirect) {
          sessionStorage.removeItem('pmPostAuthRedirect');
        }
        if (postAuthRedirect === ROUTES.DRIVER_APPLY) {
          navigate(ROUTES.DRIVER_APPLY, { replace: true });
          return;
        }
        const role = extractRoleFromSession(session);
        const target = role ? getPortalRouteForRole(role) : ROUTES.HOME;
        navigate(target, { replace: true });
      }
    };

    const subscription = onAuthStateChange((session, event) => {
      if (!active) return;
      if (session?.access_token && (event === 'SIGNED_IN' || event === 'INITIAL_SESSION' || event === 'TOKEN_REFRESHED')) {
        navigateForSession(session);
      }
    });

    async function completeCallback() {
      try {
        const searchParams = new URLSearchParams(location.search || '');
        const code = searchParams.get('code');

        let session = await getActiveSession();
        if (!session && code && supabase) {
          const { data, error } = await supabase.auth.exchangeCodeForSession(code);
          if (error) {
            throw error;
          }
          session = data?.session || null;
        }

        if (!active) return;
        if (session?.access_token) {
          navigateForSession(session);
          return;
        }

        // Wait briefly for Supabase detectSessionInUrl hash processing before redirecting to login
        fallbackTimer = setTimeout(async () => {
          if (!active) return;
          const retried = await getActiveSession().catch(() => null);
          if (!active) return;
          if (retried?.access_token) {
            navigateForSession(retried);
          } else {
            setStatus('verified');
            navigate(ROUTES.LOGIN, {
              replace: true,
              state: { emailConfirmed: true },
            });
          }
        }, 800);
      } catch (err) {
        if (!active) return;
        setStatus('error');
        setErrorMessage(err?.message || 'Unable to verify your email confirmation link.');
      }
    }

    completeCallback();

    return () => {
      active = false;
      if (fallbackTimer) clearTimeout(fallbackTimer);
      subscription?.unsubscribe?.();
    };
  }, [location, navigate]);

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 p-6">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-sm">
        <div className="flex justify-center">
          <Link to={ROUTES.HOME}>
            <BrandMark size="sm" />
          </Link>
        </div>

        {status === 'verifying' && (
          <div className="mt-6 space-y-3">
            <Loader2 className="mx-auto h-8 w-8 animate-spin text-brand-600" />
            <h1 className="font-display text-xl font-bold text-slate-900">
              Confirming your email…
            </h1>
            <p className="text-sm text-slate-600">
              Please wait while we verify your Supabase authentication session.
            </p>
          </div>
        )}

        {status === 'verified' && (
          <div className="mt-6 space-y-3">
            <CheckCircle2 className="mx-auto h-8 w-8 text-emerald-600" />
            <h1 className="font-display text-xl font-bold text-slate-900">
              Email confirmed
            </h1>
            <p className="text-sm text-slate-600">Redirecting you to Parcel Mithra…</p>
          </div>
        )}

        {status === 'error' && (
          <div className="mt-6 space-y-4">
            <AlertCircle className="mx-auto h-8 w-8 text-rose-600" />
            <h1 className="font-display text-xl font-bold text-slate-900">
              Verification failed
            </h1>
            <p className="rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-800">
              {errorMessage}
            </p>
            <div className="flex justify-center gap-3 pt-1">
              <Link to={ROUTES.LOGIN}>
                <Button size="sm">Go to Sign in</Button>
              </Link>
              <Link to={ROUTES.HOME}>
                <Button size="sm" variant="outline">
                  Back to Home
                </Button>
              </Link>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
