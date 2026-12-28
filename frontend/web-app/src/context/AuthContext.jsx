import { createContext, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import apiClient, {
  registerAccessTokenGetter,
  registerUnauthorizedHandler,
} from '@/services/api/apiClient';
import {
  authConfig,
  authService,
  extractRoleFromSession,
} from '@/services/auth/authService';

export const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [accessToken, setAccessToken] = useState(null);
  const [loading, setLoading] = useState(authConfig.isConfigured);
  const tokenRef = useRef(null);

  const syncToken = useCallback((token) => {
    tokenRef.current = token || null;
    setAccessToken(token || null);
  }, []);

  useEffect(() => {
    registerAccessTokenGetter(() => tokenRef.current);
  }, []);

  const hydrateIdentity = useCallback(async (session) => {
    if (!session?.access_token) {
      syncToken(null);
      setUser(null);
      return null;
    }

    syncToken(session.access_token);
    const jwtRole = extractRoleFromSession(session);

    try {
      const { data } = await apiClient.get('/auth/me', {
        headers: { Authorization: `Bearer ${session.access_token}` },
      });
      const me = data?.data ?? data;
      const resolvedUser = {
        id: me?.id || session.user?.id,
        email: me?.email || session.user?.email,
        fullName: me?.fullName || session.user?.user_metadata?.full_name || null,
        phone: me?.phone || null,
        role: me?.primaryRole || jwtRole,
        roles: me?.roles || (jwtRole ? [jwtRole] : []),
      };
      setUser(resolvedUser);
      return resolvedUser;
    } catch {
      const fallbackUser = {
        id: session.user?.id,
        email: session.user?.email,
        fullName: session.user?.user_metadata?.full_name || null,
        role: jwtRole,
        roles: jwtRole ? [jwtRole] : [],
      };
      setUser(fallbackUser);
      return fallbackUser;
    }
  }, [syncToken]);

  const signOut = useCallback(async () => {
    try {
      await authService.signOut();
    } finally {
      syncToken(null);
      setUser(null);
    }
  }, [syncToken]);

  useEffect(() => {
    registerUnauthorizedHandler(() => {
      syncToken(null);
      setUser(null);
    });
  }, [syncToken]);

  useEffect(() => {
    if (!authConfig.isConfigured) {
      setLoading(false);
      return undefined;
    }

    let active = true;
    authService
      .getSession()
      .then((session) => {
        if (active) return hydrateIdentity(session);
        return null;
      })
      .catch(() => {
        if (active) {
          syncToken(null);
          setUser(null);
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    const subscription = authService.onAuthStateChange((_event, session) => {
      if (!active) return;
      hydrateIdentity(session);
    });

    return () => {
      active = false;
      subscription?.unsubscribe?.();
    };
  }, [hydrateIdentity, syncToken]);

  const signIn = useCallback(
    async (email, password) => {
      const { session } = await authService.signIn(email, password);
      return hydrateIdentity(session);
    },
    [hydrateIdentity]
  );

  const signUp = useCallback(
    async ({ fullName, email, password }) => {
      const res = await authService.signUp({ fullName, email, password });
      if (res.session) {
        await hydrateIdentity(res.session);
      }
      return res;
    },
    [hydrateIdentity]
  );

  const refreshSession = useCallback(async () => {
    const session = await authService.refreshSession();
    return hydrateIdentity(session);
  }, [hydrateIdentity]);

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
      refreshSession,
    }),
    [user, accessToken, loading, signIn, signUp, signOut, refreshSession]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
