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

export function notImplementedAuthError(action) {
  return new Error(
    `Auth action "${action}" is not connected yet. Configure Supabase Auth credentials to enable it.`
  );
}
