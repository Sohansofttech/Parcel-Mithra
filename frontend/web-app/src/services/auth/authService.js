import { isSupabaseConfigured, supabase } from './supabaseClient';
import { ROLES } from '@/constants/appConstants';

/**
 * Supabase Auth integration boundary.
 * Credentials are read from public VITE_* variables only.
 * Never store or reference Supabase service-role keys in the frontend.
 */
export const authConfig = Object.freeze({
  supabaseUrl: import.meta.env.VITE_SUPABASE_URL || '',
  hasPublishableKey: Boolean(
    import.meta.env.VITE_SUPABASE_PUBLISHABLE_KEY || import.meta.env.VITE_SUPABASE_ANON_KEY
  ),
  get isConfigured() {
    return isSupabaseConfigured;
  },
});

function requireClient() {
  if (!supabase) {
    throw new Error(
      'Supabase Auth is not configured. Set VITE_SUPABASE_URL and VITE_SUPABASE_PUBLISHABLE_KEY in .env.'
    );
  }
  return supabase;
}

/**
 * Reads the authoritative role strictly from server-controlled app_metadata.role.
 * Never trusts user-editable user_metadata for privileged role assignment.
 */
export function extractRoleFromSession(session) {
  const rawRole = session?.user?.app_metadata?.role;
  if (typeof rawRole !== 'string') return null;
  const normalized = rawRole.trim().toUpperCase();
  return Object.values(ROLES).includes(normalized) ? normalized : null;
}

export function mapSessionUser(session) {
  if (!session?.user) return null;
  return {
    id: session.user.id,
    email: session.user.email || '',
    fullName: session.user.user_metadata?.full_name || session.user.email || 'User',
    emailVerified: Boolean(session.user.email_confirmed_at),
    role: extractRoleFromSession(session),
  };
}

export async function getActiveSession() {
  if (!supabase) return null;
  const { data, error } = await supabase.auth.getSession();
  if (error) throw error;
  return data.session;
}

export function onAuthStateChange(callback) {
  if (!supabase) return { unsubscribe: () => {} };
  const { data } = supabase.auth.onAuthStateChange((event, session) => {
    callback(session, event);
  });
  return { unsubscribe: () => data.subscription.unsubscribe() };
}

export async function signInWithEmail({ email, password }) {
  const client = requireClient();
  const { data, error } = await client.auth.signInWithPassword({ email, password });
  if (error) throw new Error(error.message || 'Unable to sign in with the provided credentials.');
  return data;
}

export function getAuthRedirectBase() {
  const configured = String(import.meta.env.VITE_AUTH_REDIRECT_URL || '').trim().replace(/\/+$/, '');
  if (configured) return configured;
  if (typeof window !== 'undefined' && window.location?.origin) {
    return window.location.origin;
  }
  return 'http://localhost:5173';
}

export async function signUpWithEmail({ fullName, email, password }) {
  const client = requireClient();
  const redirectBase = getAuthRedirectBase();
  // Never pass a privileged role from client signup. Server-side trigger/process assigns CUSTOMER.
  const { data, error } = await client.auth.signUp({
    email,
    password,
    options: {
      data: { full_name: fullName },
      emailRedirectTo: `${redirectBase}/auth/callback`,
    },
  });
  if (error) throw new Error(error.message || 'Unable to create your account.');
  return data;
}

export async function requestPasswordReset(email) {
  const client = requireClient();
  const redirectBase = getAuthRedirectBase();
  const { error } = await client.auth.resetPasswordForEmail(email, {
    redirectTo: `${redirectBase}/auth/login`,
  });
  if (error) throw new Error(error.message || 'Unable to send password reset email.');
}

export async function updateUserPassword(newPassword) {
  const client = requireClient();
  const { data, error } = await client.auth.updateUser({ password: newPassword });
  if (error) throw new Error(error.message || 'Unable to update password.');
  return data;
}

export async function signOutSession() {
  if (!supabase) return;
  const { error } = await supabase.auth.signOut();
  if (error) throw new Error(error.message || 'Unable to sign out cleanly.');
}

export async function refreshSession() {
  const client = requireClient();
  const { data, error } = await client.auth.refreshSession();
  if (error) throw new Error(error.message || 'Session refresh failed. Please sign in again.');
  return data.session;
}

export const authService = {
  async signIn(email, password) {
    return signInWithEmail({ email, password });
  },

  async signUp({ fullName, email, password }) {
    const data = await signUpWithEmail({ fullName, email, password });
    return {
      ...data,
      emailConfirmationRequired: Boolean(data.user && !data.session),
    };
  },

  async signOut() {
    return signOutSession();
  },

  async getSession() {
    return getActiveSession();
  },

  async refreshSession() {
    return refreshSession();
  },

  onAuthStateChange(callback) {
    return onAuthStateChange((session, event) => callback(event, session));
  },
};
