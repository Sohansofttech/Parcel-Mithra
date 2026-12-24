import { useState } from 'react';
import { Link } from 'react-router-dom';
import { BrandMark } from '@/components/common/BrandMark';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { TextInput } from '@/components/forms/TextInput';
import { useAuth } from '@/hooks/useAuth';
import { ROUTES } from '@/constants/appConstants';

export function LoginPage() {
  const { signIn, isAuthConfigured } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [feedback, setFeedback] = useState(null);

  const handleSubmit = async (event) => {
    event.preventDefault();
    setFeedback(null);
    try {
      await signIn(email, password);
    } catch (err) {
      setFeedback(err.message);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 p-6">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
        <div className="flex items-center justify-between">
          <Link to={ROUTES.HOME}>
            <BrandMark />
          </Link>
          <StatusBadge tone={isAuthConfigured ? 'success' : 'warning'}>
            {isAuthConfigured ? 'Auth Ready' : 'Not Wired'}
          </StatusBadge>
        </div>

        <h1 className="mt-6 font-display text-2xl font-bold text-[#0B1F4B]">Sign in to PARCEL MITHRA</h1>
        <p className="mt-1.5 text-sm text-slate-500">
          Smart Logistics &amp; Delivery Platform — connected to Supabase Auth and Spring Boot JWT validation.
        </p>

        <form onSubmit={handleSubmit} className="mt-6 space-y-4">
          <TextInput
            id="login-email"
            type="email"
            label="Work or personal email"
            placeholder="you@company.com"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
          <TextInput
            id="login-password"
            type="password"
            label="Password"
            placeholder="Enter password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />

          {feedback && (
            <div className="rounded-lg border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-xs text-amber-800">
              {feedback}
            </div>
          )}

          <Button type="submit" className="w-full">
            Sign in
          </Button>
        </form>

        <p className="mt-6 text-center text-xs text-slate-500">
          New to PARCEL MITHRA?{' '}
          <Link to={ROUTES.REGISTER} className="font-semibold text-brand-600 hover:underline">
            Create an account
          </Link>
        </p>
      </div>
    </div>
  );
}
