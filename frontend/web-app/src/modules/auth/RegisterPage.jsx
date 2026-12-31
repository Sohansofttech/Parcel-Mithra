import { Link, useSearchParams } from 'react-router-dom';
import { ArrowRight, Bike, ShieldCheck } from 'lucide-react';
import { BrandMark } from '@/components/common/BrandMark';
import { Button } from '@/components/common/Button';
import { ROUTES } from '@/constants/appConstants';

export function RegisterPage() {
  const [searchParams] = useSearchParams();
  const isDriverIntent = searchParams.get('intent') === 'driver';

  return (
    <div className="flex min-h-screen items-center justify-center bg-gradient-to-br from-slate-50 via-blue-50/40 to-slate-100 p-4 sm:p-6">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-xl sm:p-8">
        <Link to={ROUTES.HOME}>
          <BrandMark size="md" subtitle="GET STARTED" />
        </Link>

        <h1 className="mt-6 font-display text-2xl font-bold text-[#0B1F4B]">
          {isDriverIntent ? 'Register as a Driver Partner' : 'No passwords needed'}
        </h1>
        <p className="mt-2 text-sm text-slate-600">
          {isDriverIntent ? (
            <>
              Verify your mobile number via <strong>Mobile OTP</strong> first, then continue directly
              to your Two-Wheeler Driver application and Bengaluru KYC verification.
            </>
          ) : (
            <>
              Parcel Mithra uses secure <strong>Mobile OTP verification</strong>. Enter your mobile
              number on the sign-in screen to automatically create a customer account or access your
              assigned Partner / Admin portal.
            </>
          )}
        </p>

        <div className="mt-5 space-y-2.5 rounded-xl border border-slate-100 bg-slate-50 p-4 text-xs text-slate-600">
          <div className="flex items-start gap-2.5">
            <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-blue-700" />
            <span>Protected by Google reCAPTCHA v3 and Fast2SMS Smart OTP.</span>
          </div>
          <div className="flex items-start gap-2.5">
            <Bike className="mt-0.5 h-4 w-4 shrink-0 text-blue-700" />
            <span>
              Want to ride as a two-wheeler partner? Verify your number first, then apply and
              submit KYC &amp; vehicle documents for approval.
            </span>
          </div>
        </div>

        <Link
          to={ROUTES.LOGIN}
          state={
            isDriverIntent
              ? { from: { pathname: ROUTES.DRIVER_APPLY }, intent: 'driver' }
              : undefined
          }
          className="mt-6 block"
        >
          <Button className="w-full">
            Continue with Mobile OTP
            <ArrowRight className="h-4 w-4" />
          </Button>
        </Link>
      </div>
    </div>
  );
}
