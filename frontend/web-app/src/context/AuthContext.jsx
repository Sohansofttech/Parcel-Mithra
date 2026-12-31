import { createContext, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import apiClient, {
  registerAccessTokenGetter,
  registerTokenRefresher,
  registerUnauthorizedHandler,
} from '@/services/api/apiClient';
import {
  authConfig,
  getActiveSession,
  mapSessionUser,
  onAuthStateChange,
  refreshSession as refreshSupabaseSession,
  signOutSession,
} from '@/services/auth/authService';
import {
  logoutMobileOtpSession,
  readStoredOtpSession,
  refreshMobileOtpSession,
  verifyMobileOtp,
  writeStoredOtpSession,
} from '@/services/auth/otpAuthService';
import {
  DEMO_CUSTOMER_USER,
  isCustomerPreviewDismissed,
  isCustomerPreviewEnabled,
  setCustomerPreviewDismissed,
} from '@/utils/customerPreview';

export const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const customerPreviewEnabled = isCustomerPreviewEnabled();
  const [previewDismissed, setPreviewDismissed] = useState(() => isCustomerPreviewDismissed());
  const [session, setSession] = useState(null);
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(
    !(customerPreviewEnabled && !isCustomerPreviewDismissed())
  );
  const [authError, setAuthError] = useState(null);

  const accessToken = session?.access_token || null;
  const accessTokenRef = useRef(accessToken);
  accessTokenRef.current = accessToken;

  useEffect(() => {
    registerAccessTokenGetter(async () => {
      const otpSession = readStoredOtpSession();
      if (otpSession?.access_token) {
        accessTokenRef.current = otpSession.access_token;
        return otpSession.access_token;
      }
      if (authConfig.isConfigured) {
        let currentSession = await getActiveSession();
        const expiresAtMs = currentSession?.expires_at ? currentSession.expires_at * 1000 : 0;
        if (currentSession?.refresh_token && expiresAtMs && expiresAtMs <= Date.now() + 30_000) {
          try {
            currentSession = await refreshSupabaseSession();
          } catch {
            // Fall back to existing session token; response interceptor will handle 401.
          }
        }
        const currentToken = currentSession?.access_token || null;
        accessTokenRef.current = currentToken;
        return currentToken;
      }
      return accessTokenRef.current || null;
    });
    return () => registerAccessTokenGetter(() => null);
  }, []);

  const applySession = useCallback(async (nextSession) => {
    accessTokenRef.current = nextSession?.access_token || null;
    setSession(nextSession);
    if (!nextSession) {
      setUser(null);
      return null;
    }
    if (nextSession.provider === 'mobile_otp') {
      setUser(nextSession.user);
      return nextSession.user;
    }
    const mapped = mapSessionUser(nextSession);
    if (!mapped || !nextSession?.access_token) {
      setUser(mapped);
      return mapped;
    }
    try {
      const { data } = await apiClient.get('/auth/me', {
        headers: { Authorization: `Bearer ${nextSession.access_token}` },
      });
      const me = data?.data ?? data;
      const resolvedUser = {
        ...mapped,
        id: me?.id || mapped.id,
        email: me?.email || mapped.email,
        fullName: me?.fullName || mapped.fullName,
        phone: me?.phone || null,
        role: me?.primaryRole || mapped.role,
        roles: me?.roles || (mapped.role ? [mapped.role] : []),
      };
      setUser(resolvedUser);
      return resolvedUser;
    } catch {
      setUser(mapped);
      return mapped;
    }
  }, []);

  useEffect(() => {
    let active = true;

    async function restore() {
      try {
        const storedOtp = readStoredOtpSession();
        if (storedOtp?.access_token) {
          if (active) await applySession(storedOtp);
          return;
        }
        if (authConfig.isConfigured) {
          const initialSession = await getActiveSession();
          if (active) await applySession(initialSession);
        }
      } catch (err) {
        if (active) setAuthError(err.message || 'Unable to restore session.');
      } finally {
        if (active) setLoading(false);
      }
    }

    restore();

    const subscription = authConfig.isConfigured
      ? onAuthStateChange((nextSession) => {
          if (!active || readStoredOtpSession()) return;
          applySession(nextSession);
          setAuthError(null);
        })
      : null;

    return () => {
      active = false;
      subscription?.unsubscribe?.();
    };
  }, [applySession]);

  const verifyOtpAndSignIn = useCallback(
    async ({ phone, otp, challengeId, requestedPortal, fullName }) => {
      setAuthError(null);
      const nextSession = await verifyMobileOtp({ phone, otp, challengeId, requestedPortal, fullName });
      setCustomerPreviewDismissed(true);
      setPreviewDismissed(true);
      return applySession(nextSession);
    },
    [applySession]
  );

  const refresh = useCallback(async () => {
    if (readStoredOtpSession()?.refresh_token) {
      const refreshed = await refreshMobileOtpSession();
      await applySession(refreshed);
      return refreshed;
    }
    if (authConfig.isConfigured) {
      const next = await refreshSupabaseSession();
      await applySession(next);
      return next;
    }
    return null;
  }, [applySession]);

  const reloadUser = useCallback(async () => {
    const current = await getActiveSession().catch(() => null);
    if (current?.access_token) {
      return applySession(current);
    }
    return applySession(session);
  }, [applySession, session]);

  useEffect(() => {
    registerTokenRefresher(refresh);
    registerUnauthorizedHandler((authFailure) => {
      // Endpoint-level authorization failures and transient backend failures do
      // not invalidate a successfully hydrated OTP session. The API client only
      // signals this handler for a rejected bearer token / refresh credential.
      if (authFailure?.response?.status !== 401) return;
      writeStoredOtpSession(null);
      accessTokenRef.current = null;
      setSession(null);
      setUser(null);
    });
    return () => {
      registerTokenRefresher(null);
      registerUnauthorizedHandler(null);
    };
  }, [refresh]);

  const signOut = useCallback(async () => {
    setCustomerPreviewDismissed(true);
    setPreviewDismissed(true);
    try {
      if (readStoredOtpSession()) {
        await logoutMobileOtpSession();
      } else if (authConfig.isConfigured) {
        await signOutSession();
      }
    } finally {
      writeStoredOtpSession(null);
      await applySession(null);
      setAuthError(null);
    }
  }, [applySession]);

  const isPreviewSession = customerPreviewEnabled && !previewDismissed && !session && !user;
  const effectiveUser = isPreviewSession ? DEMO_CUSTOMER_USER : user;

  const value = useMemo(
    () => ({
      session,
      user: effectiveUser,
      accessToken,
      role: effectiveUser?.role || null,
      isAuthenticated: Boolean((user && accessToken) || isPreviewSession),
      isCustomerPreview: isPreviewSession,
      isAuthConfigured: true,
      loading,
      authError,
      setLoading,
      verifyOtpAndSignIn,
      refresh,
      refreshSession: refresh,
      reloadUser,
      signOut,
    }),
    [
      session,
      effectiveUser,
      user,
      isPreviewSession,
      accessToken,
      loading,
      authError,
      verifyOtpAndSignIn,
      refresh,
      reloadUser,
      signOut,
    ]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
