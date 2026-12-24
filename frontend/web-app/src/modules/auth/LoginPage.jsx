import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { Eye, EyeOff, Lock, ShieldCheck } from 'lucide-react';
import { BrandMark } from '@/components/common/BrandMark';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { TextInput } from '@/components/forms/TextInput';
import { useAuth } from '@/hooks/useAuth';
import { ROLES, ROUTES } from '@/constants/appConstants';

const ROLE_HOME = {
  [ROLES.CUSTOMER]: ROUTES.CUSTOMER,
  [ROLES.DRIVER]: ROUTES.DRIVER,
  [ROLES.SUPER_ADMIN]: ROUTES.ADMIN,
};

export function LoginPage() {
  const { signIn, isAuthConfigured } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [feedback, setFeedback] = useState(null);

  const validate = () => {
    const errors = {};
    const trimmedEmail = email.trim();
    if (!trimmedEmail) {
      errors.email = 'Email address is required.';
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      errors.email = 'Enter a valid email address.';
    }
    if (!password) {
      errors.password = 'Password is required.';
    } else if (password.length < 6) {
      errors.password = 'Password must be at least 6 characters.';
    }
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setFeedback(null);
    if (!validate()) return;

    setSubmitting(true);
    try {
      const result = await signIn(email.trim(), password);
      const target =
        location.state?.from?.pathname ||
        ROLE_HOME[result?.role] ||
        ROUTES.HOME;
      navigate(target, { replace: true });
    } catch (err) {
      setFeedback(err.message || 'Unable to sign in. Please verify your credentials.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 p-6">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
        <div className="flex items-center justify-between">
          <Link to={ROUTES.HOME} aria-label="Parcel Mithra Home">
            <BrandMark />
          </Link>
          <StatusBadge tone={isAuthConfigured ? 'success' : 'warning'}>
            {isAuthConfigured ? 'Auth Ready' : 'Not Wired'}
          </StatusBadge>
        </div>

        <h1 className="mt-6 font-display text-2xl font-bold text-brand-900">
          Sign in to Parcel Mithra
        </h1>
        <p className="mt-1.5 text-sm text-slate-500">
          Smart Urban Logistics &amp; Transportation Platform — connected to Supabase Auth and Spring Boot JWT validation.
        </p>

        {!isAuthConfigured && (
          <div className="mt-4 flex items-start gap-2.5 rounded-xl border border-brand-200 bg-brand-50/70 px-3.5 py-3 text-xs text-brand-900">
            <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-brand-600" />
            <div>
              <p className="font-semibold">Supabase Auth not configured yet</p>
              <p className="mt-0.5 text-brand-800/80">
                Set <code className="rounded bg-white px-1 py-0.5 font-mono">VITE_SUPABASE_URL</code> and{' '}
                <code className="rounded bg-white px-1 py-0.5 font-mono">VITE_SUPABASE_ANON_KEY</code> to enable live sign-in. You can still{' '}
                <Link to={ROUTES.HOME} className="font-semibold underline">
                  preview portals
                </Link>{' '}
                in foundation mode.
              </p>
            </div>
          </div>
        )}

        <form onSubmit={handleSubmit} noValidate className="mt-6 space-y-4">
          <TextInput
            id="login-email"
            type="email"
            label="Work or personal email"
            placeholder="you@company.com"
            autoComplete="email"
            value={email}
            onChange={(e) => {
              setEmail(e.target.value);
              if (fieldErrors.email) setFieldErrors((prev) => ({ ...prev, email: '' }));
            }}
            error={fieldErrors.email}
            disabled={submitting}
            required
          />

          <div className="space-y-1.5">
            <div className="flex items-center justify-between">
              <label htmlFor="login-password" className="block text-sm font-medium text-slate-700">
                Password
              </label>
              <button
                type="button"
                onClick={() => setShowPassword((prev) => !prev)}
                className="inline-flex items-center gap-1 text-xs font-medium text-slate-500 hover:text-brand-700"
              >
                {showPassword ? <EyeOff className="h-3.5 w-3.5" /> : <Eye className="h-3.5 w-3.5" />}
                {showPassword ? 'Hide' : 'Show'}
              </button>
            </div>
            <input
              id="login-password"
              type={showPassword ? 'text' : 'password'}
              autoComplete="current-password"
              placeholder="Enter password"
              value={password}
              onChange={(e) => {
                setPassword(e.target.value);
                if (fieldErrors.password) setFieldErrors((prev) => ({ ...prev, password: '' }));
              }}
              disabled={submitting}
              required
              className={`block w-full rounded-lg border bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 transition focus:outline-none focus:ring-2 disabled:bg-slate-100 ${
                fieldErrors.password
                  ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-500/20'
                  : 'border-slate-300 focus:border-brand-500 focus:ring-brand-500/20'
              }`}
            />
            {fieldErrors.password && <p className="text-xs text-rose-600">{fieldErrors.password}</p>}
          </div>

          {feedback && (
            <div
              role="alert"
              className="rounded-lg border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-xs text-amber-800"
            >
              {feedback}
            </div>
          )}

          <Button type="submit" className="w-full" disabled={submitting}>
            <Lock className="h-4 w-4" />
            {submitting ? 'Signing in…' : 'Sign in'}
          </Button>
        </form>

        <p className="mt-6 text-center text-xs text-slate-500">
          New to Parcel Mithra?{' '}
          <Link to={ROUTES.REGISTER} className="font-semibold text-brand-600 hover:underline">
            Create an account
          </Link>
        </p>
      </div>
    </div>
  );
}
