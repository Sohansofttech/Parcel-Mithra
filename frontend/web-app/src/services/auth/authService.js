import { isSupabaseConfigured, supabase } from './supabaseClient';
import { ROLES } from '@/constants/appConstants';

/**
 * Supabase Auth session boundary (read/refresh/sign-out only).
 * Email/password login and signup have been removed — Parcel Mithra uses
 * Mobile Number + OTP authentication via the Java Spring Boot backend.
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
    phone: session.user.phone || '',
    fullName: session.user.user_metadata?.full_name || session.user.phone || 'User',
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
