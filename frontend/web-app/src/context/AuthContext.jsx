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
  requestPasswordReset,
  signInWithEmail,
  signOutSession,
  signUpWithEmail,
  updateUserPassword,
} from '@/services/auth/authService';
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
    authConfig.isConfigured && !(customerPreviewEnabled && !isCustomerPreviewDismissed())
  );
  const [authError, setAuthError] = useState(null);
  const [passwordRecovery, setPasswordRecovery] = useState(false);

  const accessToken = session?.access_token || null;
  const accessTokenRef = useRef(accessToken);
  accessTokenRef.current = accessToken;

  useEffect(() => {
    registerAccessTokenGetter(async () => {
      const currentSession = await getActiveSession();
      const currentToken = currentSession?.access_token || null;
      accessTokenRef.current = currentToken;
      return currentToken;
    });
    return () => registerAccessTokenGetter(() => null);
  }, []);

  const applySession = useCallback(async (nextSession) => {
    accessTokenRef.current = nextSession?.access_token || null;
    setSession(nextSession);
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
    if (!authConfig.isConfigured) {
      setLoading(false);
      return undefined;
    }

    let active = true;

    getActiveSession()
      .then((initialSession) => {
        if (!active) return;
        applySession(initialSession);
      })
      .catch((err) => {
        if (!active) return;
        setAuthError(err.message || 'Unable to restore session.');
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    const subscription = onAuthStateChange((nextSession, event) => {
      if (!active) return;
      applySession(nextSession);
      setAuthError(null);
      if (event === 'PASSWORD_RECOVERY') {
        setPasswordRecovery(true);
      } else if (event === 'SIGNED_OUT') {
        setPasswordRecovery(false);
      }
    });

    return () => {
      active = false;
      subscription.unsubscribe();
    };
  }, [applySession]);

  const signIn = useCallback(async (email, password) => {
    setAuthError(null);
    const data = await signInWithEmail({ email, password });
    return applySession(data.session);
  }, [applySession]);

  const signUp = useCallback(async ({ fullName, email, password }) => {
    setAuthError(null);
    const data = await signUpWithEmail({ fullName, email, password });
    if (data.session) {
      applySession(data.session);
    }
    return data;
  }, [applySession]);

  const sendPasswordReset = useCallback(async (email) => {
    setAuthError(null);
    return requestPasswordReset(email);
  }, []);

  const completePasswordReset = useCallback(async (newPassword) => {
    setAuthError(null);
    const data = await updateUserPassword(newPassword);
    setPasswordRecovery(false);
    return data;
  }, []);

  const refresh = useCallback(async () => {
    const next = await refreshSupabaseSession();
    await applySession(next);
    return next;
  }, [applySession]);

  useEffect(() => {
    if (!authConfig.isConfigured) {
      registerTokenRefresher(null);
      registerUnauthorizedHandler(null);
      return undefined;
    }
    registerTokenRefresher(refresh);
    registerUnauthorizedHandler(() => {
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
      await signOutSession();
    } finally {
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
      isAuthConfigured: authConfig.isConfigured,
      loading,
      authError,
      passwordRecovery,
      setLoading,
      signIn,
      signUp,
      sendPasswordReset,
      completePasswordReset,
      refresh,
      refreshSession: refresh,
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
      passwordRecovery,
      signIn,
      signUp,
      sendPasswordReset,
      completePasswordReset,
      refresh,
      signOut,
    ]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
