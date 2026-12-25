import { useState } from 'react';
import { Link } from 'react-router-dom';
import { BrandMark } from '@/components/common/BrandMark';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { TextInput } from '@/components/forms/TextInput';
import { useAuth } from '@/hooks/useAuth';
import { ROUTES } from '@/constants/appConstants';

export function RegisterPage() {
  const { signUp, isAuthConfigured } = useAuth();
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [feedback, setFeedback] = useState(null);

  const handleSubmit = async (event) => {
    event.preventDefault();
    setFeedback(null);
    setSubmitting(true);
    try {
      const data = await signUp({ fullName, email, password });
      if (!data.session) {
        setFeedback({
          tone: 'success',
          message: 'Account created. Please check your inbox to verify your email before signing in.',
        });
      } else {
        setFeedback({
          tone: 'success',
          message: 'Account created and signed in.',
        });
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
          Create your PARCEL MITHRA account
        </h1>
        <p className="mt-1.5 text-sm text-slate-600">
          Move Smarter. Deliver Better. Standard signup provisions a customer profile; driver and
          admin roles require trusted approval.
        </p>

        <form onSubmit={handleSubmit} className="mt-6 space-y-4">
          <TextInput
            id="register-name"
            label="Full name"
            placeholder="Kiran Kumar"
            autoComplete="name"
            value={fullName}
            onChange={(e) => setFullName(e.target.value)}
            required
          />
          <TextInput
            id="register-email"
            type="email"
            label="Email address"
            placeholder="you@company.com"
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
          <TextInput
            id="register-password"
            type="password"
            label="Password"
            placeholder="Minimum 8 characters"
            autoComplete="new-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            minLength={8}
            required
          />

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

          <Button type="submit" className="w-full" disabled={submitting}>
            {submitting ? 'Creating account…' : 'Create account'}
          </Button>
        </form>

        <p className="mt-6 text-center text-xs text-slate-600">
          Already registered?{' '}
          <Link to={ROUTES.LOGIN} className="font-semibold text-[#1E6BFF] hover:underline">
            Sign in
          </Link>
        </p>
      </div>
    </div>
  );
}
