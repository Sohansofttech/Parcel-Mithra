import { createClient } from '@supabase/supabase-js';
import { ROLES } from '@/constants/appConstants';

/**
 * Supabase Auth integration boundary.
 * Credentials are read from public VITE_* variables only.
 * Never store or reference Supabase service-role keys in the frontend.
 */
export const authConfig = Object.freeze({
  supabaseUrl: import.meta.env.VITE_SUPABASE_URL || '',
  supabaseAnonKey: import.meta.env.VITE_SUPABASE_ANON_KEY || '',
  get isConfigured() {
    return Boolean(this.supabaseUrl && this.supabaseAnonKey);
  },
});

let supabaseClient = null;

export function getSupabaseClient() {
  if (!authConfig.isConfigured) {
    return null;
  }
  if (!supabaseClient) {
    supabaseClient = createClient(authConfig.supabaseUrl, authConfig.supabaseAnonKey, {
      auth: {
        persistSession: true,
        autoRefreshToken: true,
        detectSessionInUrl: true,
      },
    });
  }
  return supabaseClient;
}

export function notImplementedAuthError(action) {
  return new Error(
    `Auth action "${action}" is unavailable. Configure VITE_SUPABASE_URL and VITE_SUPABASE_ANON_KEY.`
  );
}

export function extractRoleFromSession(session) {
  const rawRole = session?.user?.app_metadata?.role;
  if (typeof rawRole === 'string') {
    const normalized = rawRole.trim().toUpperCase();
    if (Object.values(ROLES).includes(normalized)) {
      return normalized;
    }
  }
  return null;
}

export const authService = {
  async signIn(email, password) {
    const client = getSupabaseClient();
    if (!client) throw notImplementedAuthError('signIn');

    const { data, error } = await client.auth.signInWithPassword({ email, password });
    if (error) {
      throw new Error(error.message || 'Unable to sign in.');
    }
    return { user: data.user, session: data.session };
  },

  async signUp({ fullName, email, password }) {
    const client = getSupabaseClient();
    if (!client) throw notImplementedAuthError('signUp');

    const { data, error } = await client.auth.signUp({
      email,
      password,
      options: {
        data: {
          full_name: fullName,
        },
      },
    });
    if (error) {
      throw new Error(error.message || 'Unable to create account.');
    }
    return {
      user: data.user,
      session: data.session,
      emailConfirmationRequired: Boolean(data.user && !data.session),
    };
  },

  async signOut() {
    const client = getSupabaseClient();
    if (!client) return;
    const { error } = await client.auth.signOut();
    if (error) {
      throw new Error(error.message || 'Unable to sign out.');
    }
  },

  async getSession() {
    const client = getSupabaseClient();
    if (!client) return null;
    const { data, error } = await client.auth.getSession();
    if (error) {
      throw new Error(error.message || 'Unable to restore session.');
    }
    return data.session;
  },

  async refreshSession() {
    const client = getSupabaseClient();
    if (!client) return null;
    const { data, error } = await client.auth.refreshSession();
    if (error) {
      throw new Error(error.message || 'Unable to refresh session.');
    }
    return data.session;
  },

  onAuthStateChange(callback) {
    const client = getSupabaseClient();
    if (!client) {
      return { unsubscribe: () => {} };
    }
    const { data } = client.auth.onAuthStateChange((event, session) => {
      callback(event, session);
    });
    return data.subscription;
  },
};
