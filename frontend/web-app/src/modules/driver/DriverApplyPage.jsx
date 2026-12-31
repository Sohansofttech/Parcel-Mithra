import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ArrowRight,
  Bike,
  CheckCircle2,
  MapPin,
  ShieldCheck,
  UserPlus,
} from 'lucide-react';
import { BrandMark } from '@/components/common/BrandMark';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { TextInput } from '@/components/forms/TextInput';
import {
  BENGALURU_SERVICE_ZONES,
  DRIVER_ROUTES,
  MAX_TWO_WHEELER_PAYLOAD_KG,
  ROLES,
  ROUTES,
} from '@/constants/appConstants';
import { useAuth } from '@/hooks/useAuth';
import {
  validateFullName,
  validateIndianPhone,
} from '@/modules/driver/utils/driverValidators';
import * as driverProfileService from '@/services/driver/driverProfileService';
import { cn, formatErrorMessage } from '@/utils/formatters';

export function DriverApplyPage() {
  const navigate = useNavigate();
  const {
    isAuthenticated,
    isAuthConfigured,
    isCustomerPreview,
    user,
    role,
    loading: authLoading,
    reloadUser,
  } = useAuth();

  const [checkingExisting, setCheckingExisting] = useState(false);
  const [existingDriver, setExistingDriver] = useState(null);

  const [fullName, setFullName] = useState('');
  const [phoneE164, setPhoneE164] = useState('');
  const [operatingCity] = useState('Bengaluru');
  const [preferredLanguage, setPreferredLanguage] = useState('English / Kannada');
  const [serviceAreas, setServiceAreas] = useState(['Indiranagar', 'Koramangala']);
  const [twoWheelerOnlyAccepted, setTwoWheelerOnlyAccepted] = useState(false);

  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState('');

  useEffect(() => {
    if (!user) return;
    setFullName((prev) => prev || user.fullName || '');
    setPhoneE164((prev) => prev || user.phone || '');
  }, [user]);

  useEffect(() => {
    let active = true;
    const hasDriverRole =
      role === ROLES.DRIVER ||
      (Array.isArray(user?.roles) && user.roles.includes(ROLES.DRIVER));

    if (!isAuthenticated || isCustomerPreview || !hasDriverRole) {
      setExistingDriver(null);
      setCheckingExisting(false);
      return undefined;
    }

    setCheckingExisting(true);
    driverProfileService
      .getProfile()
      .then((res) => {
        if (!active) return;
        setExistingDriver(res?.data || null);
      })
      .catch(() => {
        if (!active) return;
        setExistingDriver(null);
      })
      .finally(() => {
        if (active) setCheckingExisting(false);
      });

    return () => {
      active = false;
    };
  }, [isAuthenticated, isCustomerPreview, role, user]);

  const toggleZone = (zone) => {
    setServiceAreas((prev) =>
      prev.includes(zone) ? prev.filter((item) => item !== zone) : [...prev, zone]
    );
  };

  const validate = () => {
    const errors = {};
    const nameErr = validateFullName(fullName);
    if (nameErr) errors.fullName = nameErr;

    const phoneErr = validateIndianPhone(phoneE164, {
      required: true,
      label: 'Mobile number',
    });
    if (phoneErr) errors.phoneE164 = phoneErr;

    if (!twoWheelerOnlyAccepted) {
      errors.twoWheelerOnlyAccepted =
        'Confirm you operate an insured two-wheeler (max 50 kg payload).';
    }

    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setSubmitError('');
    if (!validate()) return;

    setSubmitting(true);
    try {
      await driverProfileService.applyAsDriver({
        fullName,
        phoneE164,
        operatingCity,
        preferredLanguage,
        serviceAreas,
        twoWheelerOnlyAccepted,
      });
      if (typeof reloadUser === 'function') {
        await reloadUser();
      }
      navigate(DRIVER_ROUTES.onboarding, { replace: true });
    } catch (err) {
      setSubmitError(formatErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  if (authLoading || checkingExisting) {
    return <LoadingState label="Checking driver registration status…" />;
  }

  return (
    <div className="min-h-screen bg-slate-50 px-4 py-10 sm:px-6">
      <div className="mx-auto max-w-2xl space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <Link to={ROUTES.HOME}>
            <BrandMark size="sm" subtitle="Two-Wheeler Partner Onboarding" />
          </Link>
          <StatusBadge tone="info">Two-Wheelers Only · Max {MAX_TWO_WHEELER_PAYLOAD_KG} kg</StatusBadge>
        </div>

        {!isAuthenticated || isCustomerPreview ? (
          <section className="rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
            <div className="inline-flex h-11 w-11 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
              <Bike className="h-5 w-5" />
            </div>
            <h1 className="mt-4 font-display text-2xl font-bold text-[#0B1F4B]">
              Register as a Two-Wheeler Driver Partner
            </h1>
            <p className="mt-2 text-sm text-slate-600">
              Deliver local parcels across Bengaluru on your scooter, motorcycle, or electric
              two-wheeler (up to {MAX_TWO_WHEELER_PAYLOAD_KG} kg). Sign in or create an account
              first to start KYC verification.
            </p>

            <ul className="mt-5 space-y-2 rounded-xl border border-slate-200 bg-slate-50 p-4 text-xs text-slate-700">
              <li className="flex items-center gap-2">
                <ShieldCheck className="h-4 w-4 shrink-0 text-emerald-600" />
                <span>Mandatory Driving Licence (MCWG/MCWOG), RC, Insurance, ID &amp; selfie review</span>
              </li>
              <li className="flex items-center gap-2">
                <MapPin className="h-4 w-4 shrink-0 text-brand-600" />
                <span>Choose your preferred Bengaluru service zones and delivery radius</span>
              </li>
            </ul>

            <div className="mt-6 flex flex-wrap gap-3">
              <Link to={`${ROUTES.REGISTER}?intent=driver`}>
                <Button disabled={!isAuthConfigured}>
                  <UserPlus className="h-4 w-4" />
                  Create Account &amp; Apply
                </Button>
              </Link>
              <Link
                to={ROUTES.LOGIN}
                state={{ from: { pathname: ROUTES.DRIVER_APPLY } }}
              >
                <Button variant="outline" disabled={!isAuthConfigured}>
                  Sign In to Apply
                  <ArrowRight className="h-4 w-4" />
                </Button>
              </Link>
            </div>
          </section>
        ) : existingDriver ? (
          <section className="rounded-2xl border border-emerald-200 bg-white p-8 shadow-sm">
            <div className="flex items-start gap-3">
              <CheckCircle2 className="mt-0.5 h-6 w-6 shrink-0 text-emerald-600" />
              <div>
                <h1 className="font-display text-xl font-bold text-[#0B1F4B]">
                  Your Driver Profile is Already Active
                </h1>
                <p className="mt-1 text-sm text-slate-600">
                  Current KYC status: <strong>{existingDriver.kycStatus}</strong> · Duty status:{' '}
                  <strong>{existingDriver.availabilityStatus}</strong>.
                </p>
                <div className="mt-5 flex flex-wrap gap-3">
                  <Link to={DRIVER_ROUTES.onboarding}>
                    <Button size="sm">Open KYC Onboarding</Button>
                  </Link>
                  <Link to={DRIVER_ROUTES.dashboard}>
                    <Button size="sm" variant="outline">Go to Driver Dashboard</Button>
                  </Link>
                </div>
              </div>
            </div>
          </section>
        ) : (
          <form
            onSubmit={handleSubmit}
            noValidate
            className="space-y-5 rounded-2xl border border-slate-200 bg-white p-8 shadow-sm"
          >
            <div>
              <h1 className="font-display text-2xl font-bold text-[#0B1F4B]">
                Register as Two-Wheeler Driver
              </h1>
              <p className="mt-1 text-sm text-slate-600">
                Initialize your Bengaluru rider profile. After this step, you will register your
                two-wheeler and upload KYC documents for admin approval before going online.
              </p>
            </div>

            {submitError && (
              <div
                role="alert"
                className="rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-700"
              >
                {submitError}
              </div>
            )}

            <div className="grid gap-4 sm:grid-cols-2">
              <TextInput
                id="apply-full-name"
                label="Full Name (as on Driving Licence)"
                value={fullName}
                onChange={(e) => {
                  setFullName(e.target.value);
                  setFieldErrors((p) => ({ ...p, fullName: undefined }));
                }}
                error={fieldErrors.fullName}
                placeholder="Karthik Gowda"
                required
              />
              <TextInput
                id="apply-phone"
                label="Mobile Number (+91 E.164)"
                value={phoneE164}
                onChange={(e) => {
                  setPhoneE164(e.target.value);
                  setFieldErrors((p) => ({ ...p, phoneE164: undefined }));
                }}
                error={fieldErrors.phoneE164}
                placeholder="+919845012345"
                required
              />
              <TextInput
                id="apply-city"
                label="Operating City"
                value={operatingCity}
                readOnly
              />
              <TextInput
                id="apply-language"
                label="Preferred Language"
                value={preferredLanguage}
                onChange={(e) => setPreferredLanguage(e.target.value)}
                placeholder="English / Kannada"
              />
            </div>

            <div className="space-y-2">
              <span className="block text-sm font-medium text-slate-700">
                Preferred Bengaluru Service Zones (optional)
              </span>
              <div className="flex flex-wrap gap-2">
                {BENGALURU_SERVICE_ZONES.map((zone) => {
                  const selected = serviceAreas.includes(zone);
                  return (
                    <button
                      key={zone}
                      type="button"
                      onClick={() => toggleZone(zone)}
                      aria-pressed={selected}
                      className={cn(
                        'rounded-full border px-3 py-1.5 text-xs font-medium transition',
                        selected
                          ? 'border-brand-600 bg-brand-600 text-white'
                          : 'border-slate-300 bg-white text-slate-700 hover:bg-slate-50'
                      )}
                    >
                      {zone}
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="space-y-1.5 rounded-xl border border-slate-200 bg-slate-50 p-4">
              <label className="flex items-start gap-2.5 text-xs text-slate-700">
                <input
                  id="apply-two-wheeler-confirm"
                  type="checkbox"
                  checked={twoWheelerOnlyAccepted}
                  onChange={(e) => {
                    setTwoWheelerOnlyAccepted(e.target.checked);
                    setFieldErrors((p) => ({
                      ...p,
                      twoWheelerOnlyAccepted: undefined,
                    }));
                  }}
                  className="mt-0.5 h-4 w-4 rounded border-slate-300 text-brand-600 focus:ring-brand-500"
                />
                <span>
                  I confirm I will deliver using an insured two-wheeler (Scooter, Motorcycle, or
                  Electric Two-Wheeler, max {MAX_TWO_WHEELER_PAYLOAD_KG} kg) and understand I
                  cannot go online until my KYC is approved.
                </span>
              </label>
              {fieldErrors.twoWheelerOnlyAccepted && (
                <p className="text-xs text-rose-600">
                  {fieldErrors.twoWheelerOnlyAccepted}
                </p>
              )}
            </div>

            <div className="flex flex-wrap items-center justify-between gap-3 pt-2">
              <Link
                to={ROUTES.HOME}
                className="text-xs font-medium text-slate-600 hover:underline"
              >
                ← Back to home
              </Link>
              <Button type="submit" disabled={submitting}>
                {submitting ? 'Creating Driver Profile…' : 'Continue to KYC Onboarding'}
                <ArrowRight className="h-4 w-4" />
              </Button>
            </div>
          </form>
        )}
      </div>
    </div>
  );
}
