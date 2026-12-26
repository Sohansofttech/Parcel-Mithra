import { useEffect, useState } from 'react';
import { ShieldCheck, User } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { TextInput } from '@/components/forms/TextInput';
import { useDriverPortal } from '@/modules/driver/context/DriverPortalContext';
import {
  AvailabilityStatusBadge,
  KycStatusBadge,
} from '@/modules/driver/components/DriverStatusBadges';
import {
  DriverApiErrorBanner,
  DriverLoadingState,
} from '@/modules/driver/components/DriverStateFeedback';
import { formatErrorMessage } from '@/utils/formatters';

const INDIAN_PHONE_REGEX = /^\+91[6-9]\d{9}$/;

const LANGUAGE_OPTIONS = [
  'English / Kannada',
  'Kannada',
  'English',
  'Hindi',
  'Tamil',
  'Telugu',
];

function validateProfileForm(values) {
  const errors = {};

  if (!values.fullName || values.fullName.trim().length < 2) {
    errors.fullName = 'Full name must be at least 2 characters.';
  }

  if (!values.phoneE164 || !INDIAN_PHONE_REGEX.test(values.phoneE164.trim())) {
    errors.phoneE164 = 'Use Indian E.164 format (+91 followed by 10 digits).';
  }

  if (values.emergencyContact && values.emergencyContact.trim()) {
    const cleanEmergency = values.emergencyContact.trim();
    if (!INDIAN_PHONE_REGEX.test(cleanEmergency)) {
      errors.emergencyContact =
        'Emergency contact must use +91XXXXXXXXXX format.';
    } else if (cleanEmergency === values.phoneE164.trim()) {
      errors.emergencyContact =
        'Emergency contact must differ from your primary phone number.';
    }
  }

  if (!values.operatingCity || values.operatingCity.trim() !== 'Bengaluru') {
    errors.operatingCity = 'Two-wheeler driver operations currently support Bengaluru only.';
  }

  return errors;
}

export function DriverProfilePage() {
  const {
    profile,
    loading,
    error,
    isOffline,
    refreshProfile,
    updateProfile,
  } = useDriverPortal();

  const [formValues, setFormValues] = useState({
    fullName: '',
    phoneE164: '',
    emergencyContact: '',
    operatingCity: 'Bengaluru',
    preferredLanguage: 'English / Kannada',
  });
  const [fieldErrors, setFieldErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState(null);
  const [saveSuccess, setSaveSuccess] = useState(null);

  useEffect(() => {
    if (profile) {
      setFormValues({
        fullName: profile.fullName || '',
        phoneE164: profile.phoneE164 || '',
        emergencyContact: profile.emergencyContact || '',
        operatingCity: profile.operatingCity || 'Bengaluru',
        preferredLanguage: profile.preferredLanguage || 'English / Kannada',
      });
    }
  }, [profile]);

  if (loading && !profile) {
    return <DriverLoadingState label="Loading driver profile…" />;
  }

  if (error && !profile) {
    return (
      <DriverApiErrorBanner
        error={error}
        title="Unable to load driver profile"
        onRetry={refreshProfile}
      />
    );
  }

  const handleFieldChange = (field) => (event) => {
    const value = event.target.value;
    setFormValues((prev) => ({ ...prev, [field]: value }));
    setFieldErrors((prev) => ({ ...prev, [field]: undefined }));
    setSaveSuccess(null);
    setSaveError(null);
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setSaveError(null);
    setSaveSuccess(null);

    const errors = validateProfileForm(formValues);
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    setSaving(true);
    try {
      await updateProfile(formValues);
      setSaveSuccess('Driver profile details updated.');
    } catch (err) {
      setSaveError(formatErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="font-display text-2xl font-bold text-slate-900">
          Driver Profile
        </h2>
        <p className="mt-1 text-sm text-slate-600">
          Manage your contact details while keeping server-verified compliance records read-only.
        </p>
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        {/* Editable Personal Form */}
        <form
          onSubmit={handleSubmit}
          noValidate
          className="space-y-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm lg:col-span-2"
        >
          <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
            <User className="h-4 w-4 text-brand-600" />
            <h3 className="font-display text-base font-bold text-slate-900">
              Personal &amp; Contact Details
            </h3>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <TextInput
              id="driver-full-name"
              label="Full Name"
              value={formValues.fullName}
              onChange={handleFieldChange('fullName')}
              error={fieldErrors.fullName}
              placeholder="Karthik Gowda"
              required
            />

            <TextInput
              id="driver-phone"
              label="Primary Phone (E.164)"
              value={formValues.phoneE164}
              onChange={handleFieldChange('phoneE164')}
              error={fieldErrors.phoneE164}
              placeholder="+919845012345"
              helperText="Format: +91XXXXXXXXXX"
              required
            />

            <TextInput
              id="driver-emergency-contact"
              label="Emergency Contact"
              value={formValues.emergencyContact}
              onChange={handleFieldChange('emergencyContact')}
              error={fieldErrors.emergencyContact}
              placeholder="+919845099887"
            />

            <TextInput
              id="driver-operating-city"
              label="Operating City"
              value={formValues.operatingCity}
              onChange={handleFieldChange('operatingCity')}
              error={fieldErrors.operatingCity}
              readOnly
              helperText="Active two-wheeler service city"
            />

            <div className="space-y-1.5 sm:col-span-2">
              <label
                htmlFor="driver-preferred-language"
                className="block text-sm font-medium text-slate-700"
              >
                Preferred Language
              </label>
              <select
                id="driver-preferred-language"
                value={formValues.preferredLanguage}
                onChange={handleFieldChange('preferredLanguage')}
                className="block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
              >
                {LANGUAGE_OPTIONS.map((lang) => (
                  <option key={lang} value={lang}>
                    {lang}
                  </option>
                ))}
              </select>
            </div>
          </div>

          {saveError && (
            <div
              role="alert"
              className="rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-700"
            >
              {saveError}
            </div>
          )}

          {saveSuccess && (
            <div
              role="status"
              className="rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-xs text-emerald-800"
            >
              {saveSuccess}
            </div>
          )}

          <div className="flex justify-end pt-2">
            <Button type="submit" disabled={saving || isOffline}>
              {saving ? 'Saving Changes…' : 'Save Profile'}
            </Button>
          </div>
        </form>

        {/* Read-only Server-Controlled Status */}
        <aside className="space-y-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
            <ShieldCheck className="h-4 w-4 text-brand-600" />
            <h3 className="font-display text-base font-bold text-slate-900">
              Verified Account Record
            </h3>
          </div>
          <p className="text-xs text-slate-500">
            These fields are controlled by Supabase Auth and the Spring Boot backend.
          </p>

          <dl className="space-y-3 text-sm">
            <div className="flex items-center justify-between gap-2">
              <dt className="text-slate-500">Role</dt>
              <dd className="font-mono text-xs font-semibold text-slate-800">
                {profile?.role || 'DRIVER'}
              </dd>
            </div>
            <div className="flex items-center justify-between gap-2">
              <dt className="text-slate-500">Account Status</dt>
              <dd className="font-medium text-slate-900">
                {profile?.accountStatus || 'ACTIVE'}
              </dd>
            </div>
            <div className="flex items-center justify-between gap-2">
              <dt className="text-slate-500">Duty Status</dt>
              <dd>
                <AvailabilityStatusBadge status={profile?.availabilityStatus} />
              </dd>
            </div>
            <div className="flex items-center justify-between gap-2">
              <dt className="text-slate-500">KYC Status</dt>
              <dd>
                <KycStatusBadge status={profile?.kycStatus} />
              </dd>
            </div>
            <div className="flex items-center justify-between gap-2">
              <dt className="text-slate-500">Rating Average</dt>
              <dd className="font-semibold text-slate-900 tabular-nums">
                {Number(profile?.ratingAvg ?? 0).toFixed(2)} ★
              </dd>
            </div>
            <div className="flex items-center justify-between gap-2">
              <dt className="text-slate-500">Completed Trips</dt>
              <dd className="font-semibold text-slate-900 tabular-nums">
                {profile?.completedTripsCount ?? 0}
              </dd>
            </div>
            <div className="border-t border-slate-100 pt-3">
              <dt className="text-xs text-slate-500">Driving Licence</dt>
              <dd className="mt-0.5 font-mono text-xs font-medium text-slate-800">
                {profile?.licenseNumber || 'Not submitted'}
              </dd>
              {profile?.licenseExpiryDate && (
                <dd className="mt-0.5 text-xs text-slate-500">
                  Valid until {profile.licenseExpiryDate}
                </dd>
              )}
            </div>
          </dl>
        </aside>
      </div>
    </div>
  );
}
