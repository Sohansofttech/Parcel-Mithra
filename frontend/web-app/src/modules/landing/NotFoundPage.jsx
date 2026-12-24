import { Link } from 'react-router-dom';
import { Compass } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { ROUTES } from '@/constants/appConstants';

export function NotFoundPage() {
  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 p-6">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-sm">
        <div className="mx-auto mb-4 inline-flex h-12 w-12 items-center justify-center rounded-xl bg-slate-100 text-slate-600">
          <Compass className="h-6 w-6" />
        </div>
        <h1 className="font-display text-xl font-bold text-brand-900">Page not found</h1>
        <p className="mt-2 text-sm text-slate-600">
          The route you requested does not exist in this PARCEL MITHRA workspace.
        </p>
        <Link to={ROUTES.HOME} className="mt-6 inline-block">
          <Button>Go to home</Button>
        </Link>
      </div>
    </div>
  );
}
