import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { BrandMark } from '@/components/common/BrandMark';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { TextInput } from '@/components/forms/TextInput';
import { useAuth } from '@/hooks/useAuth';
import { getPortalRouteForRole, ROUTES } from '@/constants/appConstants';

export function LoginPage() {
  const { signIn, sendPasswordReset, completePasswordReset, passwordRecovery, isAuthConfigured } =
    useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [mode, setMode] = useState('login');
  const [submitting, setSubmitting] = useState(false);
  const [feedback, setFeedback] = useState(null);

  useEffect(() => {
    if (passwordRecovery) {
      setMode('update');
      setFeedback({
        tone: 'success',
        message: 'Recovery link verified. Enter a new password for your account.',
      });
    } else if (location.state?.emailConfirmed) {
      setFeedback({
        tone: 'success',
        message: 'Email confirmed! You can now sign in with your credentials.',
      });
    }
  }, [passwordRecovery, location.state]);

  const handleSubmit = async (event) => {
    event.preventDefault();
    setFeedback(null);
    setSubmitting(true);
    try {
      if (mode === 'update') {
        if (password.length < 8) {
          throw new Error('New password must be at least 8 characters.');
        }
        if (password !== confirmPassword) {
          throw new Error('Passwords do not match.');
        }
        await completePasswordReset(password);
        setPassword('');
        setConfirmPassword('');
        setMode('login');
        setFeedback({
          tone: 'success',
          message: 'Password updated successfully. Sign in with your new password.',
        });
      } else if (mode === 'reset') {
        await sendPasswordReset(email);
        setFeedback({
          tone: 'success',
          message: 'If an account exists for this email, a password reset link has been sent.',
        });
      } else {
        const signedInUser = await signIn(email.trim(), password);
        const redirectFrom = location.state?.from?.pathname;
        const target = redirectFrom || getPortalRouteForRole(signedInUser?.role);
        navigate(target, { replace: true });
      }
    } catch (err) {
      setFeedback({ tone: 'error', message: err.message });
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 p-6">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
        <div className="flex items-center justify-between gap-2">
          <Link to={ROUTES.HOME}>
            <BrandMark size="sm" />
          </Link>
          <StatusBadge tone={isAuthConfigured ? 'success' : 'warning'}>
            {isAuthConfigured ? 'Auth Ready' : 'Not Configured'}
          </StatusBadge>
        </div>

        <h1 className="mt-6 font-display text-2xl font-bold text-[#0B1F4B]">
          {mode === 'update'
            ? 'Set a new password'
            : mode === 'reset'
              ? 'Reset your password'
              : 'Sign in to PARCEL MITHRA'}
        </h1>
        <p className="mt-1.5 text-sm text-slate-600">
          {mode === 'update'
            ? 'Choose a strong password with at least 8 characters.'
            : mode === 'reset'
              ? 'Enter your registered email to receive a password recovery link.'
              : 'Smart Logistics & Delivery Platform — authenticated via Supabase Auth and verified by Spring Boot JWT.'}
        </p>

        <form onSubmit={handleSubmit} className="mt-6 space-y-4">
          {mode !== 'update' && (
            <TextInput
              id="login-email"
              type="email"
              label="Work or personal email"
              placeholder="you@company.com"
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
            />
          )}
          {(mode === 'login' || mode === 'update') && (
            <TextInput
              id="login-password"
              type="password"
              label={mode === 'update' ? 'New password' : 'Password'}
              placeholder={mode === 'update' ? 'Minimum 8 characters' : 'Enter password'}
              autoComplete={mode === 'update' ? 'new-password' : 'current-password'}
              minLength={mode === 'update' ? 8 : undefined}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
          )}
          {mode === 'update' && (
            <TextInput
              id="login-confirm-password"
              type="password"
              label="Confirm new password"
              placeholder="Re-enter new password"
              autoComplete="new-password"
              minLength={8}
              value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)}
              required
            />
          )}

          {feedback && (
            <div
              role="alert"
              className={
                feedback.tone === 'success'
                  ? 'rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-xs text-emerald-800'
                  : 'rounded-lg border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-xs text-amber-800'
              }
            >
              {feedback.message}
            </div>
          )}

          <Button type="submit" className="w-full" disabled={submitting || !isAuthConfigured}>
            {submitting
              ? 'Please wait…'
              : mode === 'update'
                ? 'Update password'
                : mode === 'reset'
                  ? 'Send reset link'
                  : 'Sign in'}
          </Button>
        </form>

        {mode !== 'update' && (
          <div className="mt-4 text-center">
            <button
              type="button"
              onClick={() => {
                setFeedback(null);
                setMode(mode === 'reset' ? 'login' : 'reset');
              }}
              className="text-xs font-medium text-[#1E6BFF] hover:underline"
            >
              {mode === 'reset' ? 'Back to sign in' : 'Forgot password?'}
            </button>
          </div>
        )}

        <p className="mt-6 text-center text-xs text-slate-600">
          New to PARCEL MITHRA?{' '}
          <Link to={ROUTES.REGISTER} className="font-semibold text-[#1E6BFF] hover:underline">
            Create an account
          </Link>
        </p>
      </div>
    </div>
  );
}
