import { Link } from 'react-router-dom';
import { ShieldOff } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { ROUTES } from '@/constants/appConstants';

export function UnauthorizedPage() {
  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 p-6">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-sm">
        <div className="mx-auto mb-4 inline-flex h-12 w-12 items-center justify-center rounded-xl bg-amber-50 text-signal-600">
          <ShieldOff className="h-6 w-6" />
        </div>
        <h1 className="font-display text-xl font-bold text-brand-900">Access restricted</h1>
        <p className="mt-2 text-sm text-slate-600">
          Your PARCEL MITHRA account role does not have permission to open this portal.
        </p>
        <Link to={ROUTES.HOME} className="mt-6 inline-block">
          <Button>Return home</Button>
        </Link>
      </div>
    </div>
  );
}
