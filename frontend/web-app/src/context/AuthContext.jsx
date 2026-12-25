import { createContext, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { registerAccessTokenGetter, registerTokenRefresher } from '@/services/api/apiClient';
import {
  authConfig,
  getActiveSession,
  mapSessionUser,
  onAuthStateChange,
  refreshSession,
  requestPasswordReset,
  signInWithEmail,
  signOutSession,
  signUpWithEmail,
  updateUserPassword,
} from '@/services/auth/authService';

export const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [session, setSession] = useState(null);
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(authConfig.isConfigured);
  const [authError, setAuthError] = useState(null);
  const [passwordRecovery, setPasswordRecovery] = useState(false);

  const accessToken = session?.access_token || null;
  const accessTokenRef = useRef(accessToken);
  accessTokenRef.current = accessToken;

  useEffect(() => {
    // Resolve the current Supabase session for each protected API request. The
    // in-memory context value can lag behind Supabase's automatic token refresh.
    registerAccessTokenGetter(async () => {
      const currentSession = await getActiveSession();
      const currentToken = currentSession?.access_token || null;
      accessTokenRef.current = currentToken;
      return currentToken;
    });
    return () => registerAccessTokenGetter(() => null);
  }, []);

  const applySession = useCallback((nextSession) => {
    accessTokenRef.current = nextSession?.access_token || null;
    setSession(nextSession);
    const mapped = mapSessionUser(nextSession);
    setUser(mapped);
    return mapped;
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
    const next = await refreshSession();
    applySession(next);
    return next;
  }, [applySession]);

  useEffect(() => {
    if (!authConfig.isConfigured) {
      registerTokenRefresher(null);
      return undefined;
    }
    registerTokenRefresher(refresh);
    return () => registerTokenRefresher(null);
  }, [refresh]);

  const signOut = useCallback(async () => {
    try {
      await signOutSession();
    } finally {
      applySession(null);
      setAuthError(null);
    }
  }, [applySession]);

  const value = useMemo(
    () => ({
      session,
      user,
      accessToken,
      role: user?.role || null,
      isAuthenticated: Boolean(user && accessToken),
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
      signOut,
    }),
    [
      session,
      user,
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
