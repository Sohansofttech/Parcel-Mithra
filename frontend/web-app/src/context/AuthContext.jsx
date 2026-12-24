import { createContext, useCallback, useEffect, useMemo, useState } from 'react';
import { registerAccessTokenGetter } from '@/services/api/apiClient';
import { authConfig, notImplementedAuthError } from '@/services/auth/authService';

export const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [accessToken, setAccessToken] = useState(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    registerAccessTokenGetter(() => accessToken);
  }, [accessToken]);

  const signIn = useCallback(async () => {
    throw notImplementedAuthError('signIn');
  }, []);

  const signUp = useCallback(async () => {
    throw notImplementedAuthError('signUp');
  }, []);

  const signOut = useCallback(async () => {
    setUser(null);
    setAccessToken(null);
  }, []);

  const value = useMemo(
    () => ({
      user,
      role: user?.role || null,
      isAuthenticated: Boolean(user && accessToken),
      isAuthConfigured: authConfig.isConfigured,
      loading,
      setLoading,
      signIn,
      signUp,
      signOut,
    }),
    [user, accessToken, loading, signIn, signUp, signOut]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
