import { createContext, useCallback, useEffect, useMemo, useState } from 'react';
import { registerAccessTokenGetter } from '@/services/api/apiClient';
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
} from '@/services/auth/authService';

export const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [session, setSession] = useState(null);
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(authConfig.isConfigured);
  const [authError, setAuthError] = useState(null);

  const accessToken = session?.access_token || null;

  useEffect(() => {
    registerAccessTokenGetter(() => accessToken);
  }, [accessToken]);

  useEffect(() => {
    if (!authConfig.isConfigured) {
      setLoading(false);
      return undefined;
    }

    let active = true;

    getActiveSession()
      .then((initialSession) => {
        if (!active) return;
        setSession(initialSession);
        setUser(mapSessionUser(initialSession));
      })
      .catch((err) => {
        if (!active) return;
        setAuthError(err.message || 'Unable to restore session.');
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    const subscription = onAuthStateChange((nextSession) => {
      if (!active) return;
      setSession(nextSession);
      setUser(mapSessionUser(nextSession));
      setAuthError(null);
    });

    return () => {
      active = false;
      subscription.unsubscribe();
    };
  }, []);

  const signIn = useCallback(async (email, password) => {
    setAuthError(null);
    const data = await signInWithEmail({ email, password });
    setSession(data.session);
    const mapped = mapSessionUser(data.session);
    setUser(mapped);
    return mapped;
  }, []);

  const signUp = useCallback(async ({ fullName, email, password }) => {
    setAuthError(null);
    const data = await signUpWithEmail({ fullName, email, password });
    if (data.session) {
      setSession(data.session);
      setUser(mapSessionUser(data.session));
    }
    return data;
  }, []);

  const sendPasswordReset = useCallback(async (email) => {
    setAuthError(null);
    return requestPasswordReset(email);
  }, []);

  const refresh = useCallback(async () => {
    const next = await refreshSession();
    setSession(next);
    setUser(mapSessionUser(next));
    return next;
  }, []);

  const signOut = useCallback(async () => {
    try {
      await signOutSession();
    } finally {
      setSession(null);
      setUser(null);
      setAuthError(null);
    }
  }, []);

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
      setLoading,
      signIn,
      signUp,
      sendPasswordReset,
      refresh,
      signOut,
    }),
    [session, user, accessToken, loading, authError, signIn, signUp, sendPasswordReset, refresh, signOut]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
