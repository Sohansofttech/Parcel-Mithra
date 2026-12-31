import { useEffect, useState } from 'react';
import { Landmark, ShieldCheck, Star, User } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { TextInput } from '@/components/forms/TextInput';
import { KYC_STATUS } from '@/constants/appConstants';
import { useDriverPortal } from '@/modules/driver/context/DriverPortalContext';
import {
  AvailabilityStatusBadge,
  KycStatusBadge,
} from '@/modules/driver/components/DriverStatusBadges';
import {
  DriverApiErrorBanner,
  DriverLoadingState,
} from '@/modules/driver/components/DriverStateFeedback';
import {
  maskBankAccountNumber,
  normalizeAlphaNumeric,
  validateBankAccountNumber,
  validateIfscCode,
  validateUpiId,
} from '@/modules/driver/utils/driverValidators';
import * as driverProfileService from '@/services/driver/driverProfileService';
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

  const [bankValues, setBankValues] = useState({
    accountHolderName: '',
    bankName: '',
    accountNumber: '',
    ifscCode: '',
    upiId: '',
  });
  const [bankErrors, setBankErrors] = useState({});
  const [savingBank, setSavingBank] = useState(false);
  const [bankSaveError, setBankSaveError] = useState(null);
  const [bankSaveSuccess, setBankSaveSuccess] = useState(null);

  const [reviews, setReviews] = useState([]);

  useEffect(() => {
    if (profile) {
      setFormValues({
        fullName: profile.fullName || '',
        phoneE164: profile.phoneE164 || '',
        emergencyContact: profile.emergencyContact || '',
        operatingCity: profile.operatingCity || 'Bengaluru',
        preferredLanguage: profile.preferredLanguage || 'English / Kannada',
      });
      setBankValues({
        accountHolderName:
          profile.bankDetails?.accountHolderName || profile.fullName || '',
        bankName: profile.bankDetails?.bankName || '',
        accountNumber: profile.bankDetails?.accountNumberMasked || '',
        ifscCode: profile.bankDetails?.ifscCode || '',
        upiId: profile.bankDetails?.upiId || '',
      });
    }
  }, [profile]);

  useEffect(() => {
    let active = true;
    driverProfileService
      .getDriverReviews()
      .then((res) => {
        if (active && Array.isArray(res?.data)) {
          setReviews(res.data);
        }
      })
      .catch(() => {
        // Non-blocking reviews fetch
      });
    return () => {
      active = false;
    };
  }, []);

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

  const handleBankChange = (field) => (event) => {
    const value = event.target.value;
    setBankValues((prev) => ({ ...prev, [field]: value }));
    setBankErrors((prev) => ({ ...prev, [field]: undefined }));
    setBankSaveError(null);
    setBankSaveSuccess(null);
  };

  const handleBankSubmit = async (event) => {
    event.preventDefault();
    setBankSaveError(null);
    setBankSaveSuccess(null);

    const nextErrors = {};
    if (!bankValues.accountHolderName.trim()) {
      nextErrors.accountHolderName = 'Account holder name is required.';
    }
    if (!bankValues.bankName.trim()) {
      nextErrors.bankName = 'Bank name is required.';
    }
    const acctErr = validateBankAccountNumber(bankValues.accountNumber);
    if (acctErr) nextErrors.accountNumber = acctErr;
    const ifscErr = validateIfscCode(bankValues.ifscCode);
    if (ifscErr) nextErrors.ifscCode = ifscErr;
    const upiErr = validateUpiId(bankValues.upiId);
    if (upiErr) nextErrors.upiId = upiErr;

    if (Object.keys(nextErrors).length > 0) {
      setBankErrors(nextErrors);
      return;
    }

    setSavingBank(true);
    try {
      await driverProfileService.updateBankDetails({
        accountHolderName: bankValues.accountHolderName.trim(),
        bankName: bankValues.bankName.trim(),
        accountNumberMasked: maskBankAccountNumber(bankValues.accountNumber),
        ifscCode: normalizeAlphaNumeric(bankValues.ifscCode),
        upiId: bankValues.upiId.trim(),
      });
      await refreshProfile();
      setBankSaveSuccess(
        'Bank payout details updated and queued for verification.'
      );
    } catch (err) {
      setBankSaveError(formatErrorMessage(err));
    } finally {
      setSavingBank(false);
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

      {/* Bank & Weekly Payout Details + Customer Reviews */}
      <div className="grid gap-6 lg:grid-cols-3">
        <form
          onSubmit={handleBankSubmit}
          noValidate
          className="space-y-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm lg:col-span-2"
        >
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <Landmark className="h-4 w-4 text-brand-600" />
              <h3 className="font-display text-base font-bold text-slate-900">
                Bank &amp; Weekly Payout Details
              </h3>
            </div>
            <div className="flex items-center gap-2">
              <span className="text-xs text-slate-500">Verification:</span>
              <KycStatusBadge
                status={
                  profile?.bankDetails?.verificationStatus ||
                  KYC_STATUS.NOT_SUBMITTED
                }
              />
            </div>
          </div>
          {profile?.bankDetails?.verificationStatus === KYC_STATUS.PENDING && (
            <p className="rounded-lg border border-amber-200 bg-signal-50 px-3 py-2 text-xs text-amber-950">
              Your payout bank account is pending operations verification. Weekly bank settlements begin once approved.
            </p>
          )}
          {(profile?.bankDetails?.verificationStatus === KYC_STATUS.REJECTED || profile?.bankDetails?.rejectionReason) && (
            <p className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-800">
              {profile?.bankDetails?.rejectionReason
                ? `Bank account review feedback: ${profile.bankDetails.rejectionReason}. Update the details and resubmit for review.`
                : 'Bank verification was rejected. Please verify your account number and IFSC code and save again.'}
            </p>
          )}

          <div className="grid gap-4 sm:grid-cols-2">
            <TextInput
              id="bank-holder-name"
              label="Account Holder Name"
              value={bankValues.accountHolderName}
              onChange={handleBankChange('accountHolderName')}
              error={bankErrors.accountHolderName}
              required
            />
            <TextInput
              id="bank-name"
              label="Bank Name"
              value={bankValues.bankName}
              onChange={handleBankChange('bankName')}
              error={bankErrors.bankName}
              required
            />
            <TextInput
              id="bank-account-number"
              label="Account Number"
              value={bankValues.accountNumber}
              onChange={handleBankChange('accountNumber')}
              error={bankErrors.accountNumber}
              helperText="Masked automatically after saving"
              required
            />
            <TextInput
              id="bank-ifsc-code"
              label="IFSC Code"
              value={bankValues.ifscCode}
              onChange={handleBankChange('ifscCode')}
              error={bankErrors.ifscCode}
              placeholder="HDFC0001234"
              required
            />
            <div className="sm:col-span-2">
              <TextInput
                id="bank-upi-id"
                label="UPI ID (Optional)"
                value={bankValues.upiId}
                onChange={handleBankChange('upiId')}
                error={bankErrors.upiId}
                placeholder="karthik.gowda@okhdfcbank"
              />
            </div>
          </div>

          {bankSaveError && (
            <div
              role="alert"
              className="rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-700"
            >
              {bankSaveError}
            </div>
          )}

          {bankSaveSuccess && (
            <div
              role="status"
              className="rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-xs text-emerald-800"
            >
              {bankSaveSuccess}
            </div>
          )}

          <div className="flex justify-end pt-1">
            <Button type="submit" disabled={savingBank || isOffline}>
              {savingBank ? 'Saving Bank Details…' : 'Save Bank Details'}
            </Button>
          </div>
        </form>

        <section className="space-y-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
            <Star className="h-4 w-4 text-signal-500" />
            <h3 className="font-display text-base font-bold text-slate-900">
              Customer Ratings
            </h3>
          </div>
          {reviews.length === 0 ? (
            <p className="text-xs text-slate-500">
              Customer delivery ratings and comments will appear here.
            </p>
          ) : (
            <ul className="space-y-3">
              {reviews.map((review) => (
                <li
                  key={review.id}
                  className="rounded-lg border border-slate-100 bg-slate-50 p-3 text-xs"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono font-semibold text-slate-700">
                      {review.bookingNumber}
                    </span>
                    <span className="font-semibold text-signal-600">
                      {review.rating} ★
                    </span>
                  </div>
                  {review.comment && (
                    <p className="mt-1.5 text-slate-600">{review.comment}</p>
                  )}
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </div>
  );
}
