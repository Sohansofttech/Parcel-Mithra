import { Link } from 'react-router-dom';
import { Bike, ShieldOff } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { ROLES, ROUTES } from '@/constants/appConstants';
import { useAuth } from '@/hooks/useAuth';

export function UnauthorizedPage() {
  const { role } = useAuth();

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
        <div className="mt-6 flex flex-wrap justify-center gap-3">
          {role === ROLES.CUSTOMER && (
            <Link to={ROUTES.DRIVER_APPLY}>
              <Button variant="outline">
                <Bike className="h-4 w-4" />
                Register as Two-Wheeler Driver
              </Button>
            </Link>
          )}
          <Link to={ROUTES.HOME}>
            <Button>Return home</Button>
          </Link>
        </div>
      </div>
    </div>
  );
}
