import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertCircle,
  Bike,
  CheckCircle2,
  Clock,
  FileCheck2,
  ShieldAlert,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { TextInput } from '@/components/forms/TextInput';
import { DRIVER_ROUTES, KYC_STATUS } from '@/constants/appConstants';
import { useDriverPortal } from '@/modules/driver/context/DriverPortalContext';
import { DocumentUploadCard } from '@/modules/driver/components/DocumentUploadCard';
import { KycStatusBadge } from '@/modules/driver/components/DriverStatusBadges';
import {
  DriverApiErrorBanner,
  DriverLoadingState,
} from '@/modules/driver/components/DriverStateFeedback';
import {
  REQUIRE_DOCUMENT_UPLOADS,
  maskBankAccountNumber,
  maskGovernmentId,
  normalizeAlphaNumeric,
  validateOnboardingForm,
} from '@/modules/driver/utils/driverValidators';
import * as driverOnboardingService from '@/services/driver/driverOnboardingService';
import * as driverVehicleService from '@/services/driver/driverVehicleService';
import { cn, formatErrorMessage } from '@/utils/formatters';

const DOCUMENT_DEFINITIONS = [
  {
    type: 'identityProof',
    title: 'Identity Proof (Front / Back)',
    description: 'Aadhaar, Voter ID, or Passport showing full name and photo.',
    required: true,
    accept: 'image/jpeg,image/png,application/pdf',
    capture: 'environment',
  },
  {
    type: 'drivingLicense',
    title: 'Driving Licence (MCWG / MCWOG)',
    description: 'Valid Indian two-wheeler driving licence.',
    required: true,
    accept: 'image/jpeg,image/png,application/pdf',
    capture: 'environment',
  },
  {
    type: 'vehicleRc',
    title: 'Vehicle Registration Certificate (RC)',
    description: 'Two-wheeler RC matching the registered plate number.',
    required: true,
    accept: 'image/jpeg,image/png,application/pdf',
    capture: 'environment',
  },
  {
    type: 'insurance',
    title: 'Motor Insurance Policy',
    description: 'Active third-party or comprehensive two-wheeler policy.',
    required: true,
    accept: 'image/jpeg,image/png,application/pdf',
  },
  {
    type: 'selfie',
    title: 'Driver Verification Selfie',
    description: 'Clear front-facing photo for rider identity verification.',
    required: true,
    accept: 'image/jpeg,image/png',
    capture: 'user',
  },
  {
    type: 'panCard',
    title: 'PAN Card',
    description: 'Used for driver payout TDS & settlement records.',
    required: false,
    accept: 'image/jpeg,image/png,application/pdf',
  },
  {
    type: 'pucCertificate',
    title: 'PUC / EV Exemption Certificate',
    description: 'Emission certificate or EV exemption note for Bengaluru.',
    required: false,
    accept: 'image/jpeg,image/png,application/pdf',
  },
  {
    type: 'bankProof',
    title: 'Bank Passbook / Cancelled Cheque',
    description: 'Shows account holder name, account number, and IFSC for weekly payouts.',
    required: true,
    accept: 'image/jpeg,image/png,application/pdf',
    capture: 'environment',
  },
];

function KycReviewBanner({ kycStatus, rejectionReason, submittedAt }) {
  const styles = {
    [KYC_STATUS.APPROVED]: {
      container: 'border-emerald-200 bg-emerald-50 text-emerald-950',
      icon: CheckCircle2,
      iconClass: 'text-emerald-600',
      title: 'KYC Approved by Operations',
      subtitle:
        'Your compliance records are verified. You can toggle ONLINE on the dashboard.',
    },
    [KYC_STATUS.PENDING]: {
      container: 'border-amber-200 bg-signal-50 text-amber-950',
      icon: Clock,
      iconClass: 'text-signal-600',
      title: 'KYC Review Pending',
      subtitle:
        'Documents have been submitted for backend/admin review. You cannot go ONLINE until approved.',
    },
    [KYC_STATUS.REJECTED]: {
      container: 'border-rose-200 bg-rose-50 text-rose-950',
      icon: AlertCircle,
      iconClass: 'text-rose-600',
      title: 'KYC Rejected — Action Required',
      subtitle:
        rejectionReason ||
        'One or more documents were rejected during review. Re-upload corrected files and resubmit.',
    },
    [KYC_STATUS.NOT_SUBMITTED]: {
      container: 'border-slate-200 bg-white text-slate-900',
      icon: ShieldAlert,
      iconClass: 'text-brand-600',
      title: 'Complete Driver Onboarding',
      subtitle:
        'Upload your required two-wheeler and identity documents and submit for KYC verification.',
    },
  };

  const meta = styles[kycStatus] || styles[KYC_STATUS.NOT_SUBMITTED];
  const Icon = meta.icon;

  return (
    <div
      role="status"
      className={cn(
        'flex flex-wrap items-start justify-between gap-3 rounded-xl border p-4 shadow-sm',
        meta.container
      )}
    >
      <div className="flex items-start gap-3">
        <Icon className={cn('mt-0.5 h-5 w-5 shrink-0', meta.iconClass)} />
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h3 className="font-display text-sm font-bold">{meta.title}</h3>
            <KycStatusBadge status={kycStatus} />
          </div>
          <p className="mt-1 text-xs opacity-90">{meta.subtitle}</p>
          {submittedAt && (
            <p className="mt-1 text-[11px] opacity-75">
              Last submitted: {new Date(submittedAt).toLocaleString('en-IN')}
            </p>
          )}
        </div>
      </div>
    </div>
  );
}

export function DriverOnboardingPage() {
  const { profile, isOffline, refreshProfile } = useDriverPortal();

  const [onboarding, setOnboarding] = useState(null);
  const [vehicle, setVehicle] = useState(undefined);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [formValues, setFormValues] = useState({
    fullName: '',
    phoneE164: '',
    operatingCity: 'Bengaluru',
    governmentIdType: 'AADHAAR',
    governmentIdNumber: '',
    licenseNumber: '',
    licenseExpiryDate: '',
    licenseClass: 'MCWG',
    bankAccountHolder: '',
    bankName: '',
    bankAccountNumber: '',
    bankIfscCode: '',
    bankUpiId: '',
    declarationAccepted: false,
  });

  const [fieldErrors, setFieldErrors] = useState({});
  const [uploadingMap, setUploadingMap] = useState({});
  const [uploadErrorMap, setUploadErrorMap] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState(null);
  const [submitSuccess, setSubmitSuccess] = useState(null);

  const loadOnboarding = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [response, vehicleRes] = await Promise.all([
        driverOnboardingService.getOnboardingStatus(),
        driverVehicleService.getVehicle().catch(() => ({ data: null })),
      ]);
      setOnboarding(response.data);
      setVehicle(vehicleRes?.data || null);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadOnboarding();
  }, [loadOnboarding]);

  useEffect(() => {
    if (!onboarding && !profile) return;
    setFormValues((prev) => ({
      ...prev,
      fullName: profile?.fullName || prev.fullName,
      phoneE164: profile?.phoneE164 || prev.phoneE164,
      operatingCity: profile?.operatingCity || 'Bengaluru',
      governmentIdType: onboarding?.governmentIdType || prev.governmentIdType,
      governmentIdNumber:
        onboarding?.governmentIdMasked || prev.governmentIdNumber,
      licenseNumber:
        onboarding?.licenseNumber || profile?.licenseNumber || prev.licenseNumber,
      licenseExpiryDate:
        onboarding?.licenseExpiryDate ||
        profile?.licenseExpiryDate ||
        prev.licenseExpiryDate,
      licenseClass: onboarding?.licenseClass || prev.licenseClass,
      bankAccountHolder:
        onboarding?.bankAccountHolder ||
        profile?.bankDetails?.accountHolderName ||
        profile?.fullName ||
        prev.bankAccountHolder,
      bankName:
        onboarding?.bankName || profile?.bankDetails?.bankName || prev.bankName,
      bankAccountNumber:
        onboarding?.bankAccountMasked ||
        profile?.bankDetails?.accountNumberMasked ||
        prev.bankAccountNumber,
      bankIfscCode:
        onboarding?.bankIfscCode ||
        profile?.bankDetails?.ifscCode ||
        prev.bankIfscCode,
      bankUpiId:
        onboarding?.bankUpiId || profile?.bankDetails?.upiId || prev.bankUpiId,
    }));
  }, [onboarding, profile]);

  const handleFieldChange = (field) => (event) => {
    const value =
      event.target.type === 'checkbox'
        ? event.target.checked
        : event.target.value;
    setFormValues((prev) => ({ ...prev, [field]: value }));
    setFieldErrors((prev) => ({ ...prev, [field]: undefined }));
    setSubmitError(null);
    setSubmitSuccess(null);
  };

  const handleDocumentUpload = async (documentType, file) => {
    setUploadingMap((prev) => ({ ...prev, [documentType]: true }));
    setUploadErrorMap((prev) => ({ ...prev, [documentType]: null }));
    setFieldErrors((prev) => ({ ...prev, documents: undefined }));

    try {
      const response = await driverOnboardingService.uploadDocument(
        documentType,
        file
      );
      setOnboarding((prev) => ({
        ...prev,
        documents: {
          ...(prev?.documents || {}),
          [documentType]: response.data,
        },
      }));
    } catch (err) {
      setUploadErrorMap((prev) => ({
        ...prev,
        [documentType]: formatErrorMessage(err),
      }));
    } finally {
      setUploadingMap((prev) => ({ ...prev, [documentType]: false }));
    }
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setSubmitError(null);
    setSubmitSuccess(null);

    const documents = onboarding?.documents || {};
    const { isValid, errors } = validateOnboardingForm(formValues, documents);
    if (!isValid) {
      setFieldErrors(errors);
      return;
    }

    setSubmitting(true);
    try {
      const response = await driverOnboardingService.submitOnboarding({
        governmentIdType: formValues.governmentIdType,
        governmentIdMasked: maskGovernmentId(
          formValues.governmentIdType,
          formValues.governmentIdNumber
        ),
        licenseNumber: normalizeAlphaNumeric(formValues.licenseNumber),
        licenseExpiryDate: formValues.licenseExpiryDate,
        licenseClass: formValues.licenseClass,
        bankAccountHolder: formValues.bankAccountHolder.trim(),
        bankName: formValues.bankName.trim(),
        bankAccountMasked: maskBankAccountNumber(formValues.bankAccountNumber),
        bankIfscCode: normalizeAlphaNumeric(formValues.bankIfscCode),
        bankUpiId: formValues.bankUpiId.trim(),
        declarationAccepted: formValues.declarationAccepted,
      });

      setOnboarding(response.data);
      await refreshProfile();
      setSubmitSuccess(
        'Onboarding application submitted. KYC status is now PENDING review by operations.'
      );
    } catch (err) {
      setSubmitError(formatErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  if (loading && !onboarding) {
    return <DriverLoadingState label="Loading driver onboarding status…" />;
  }

  if (error && !onboarding) {
    return (
      <DriverApiErrorBanner
        error={error}
        title="Unable to load onboarding details"
        onRetry={loadOnboarding}
      />
    );
  }

  const documents = onboarding?.documents || {};

  return (
    <div className="space-y-6">
      <div>
        <h2 className="font-display text-2xl font-bold text-slate-900">
          Driver Onboarding &amp; KYC
        </h2>
        <p className="mt-1 text-sm text-slate-600">
          Submit your Bengaluru two-wheeler compliance records. Verification is reviewed strictly by authorized operations/admin staff.
        </p>
      </div>

      <KycReviewBanner
        kycStatus={onboarding?.kycStatus || profile?.kycStatus}
        rejectionReason={onboarding?.rejectionReason}
        submittedAt={onboarding?.submittedAt}
      />

      <form onSubmit={handleSubmit} noValidate className="space-y-6">
        {/* Section A: Personal & Identity */}
        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="font-display text-base font-bold text-slate-900">
            1. Personal &amp; Government Identity
          </h3>
          <p className="mt-1 text-xs text-slate-500">
            Identity numbers are masked client-side and verified server-side.
          </p>

          <div className="mt-4 grid gap-4 sm:grid-cols-2">
            <TextInput
              id="onb-full-name"
              label="Full Name (as on Licence)"
              value={formValues.fullName}
              onChange={handleFieldChange('fullName')}
              error={fieldErrors.fullName}
              required
            />
            <TextInput
              id="onb-phone"
              label="Phone Number (E.164)"
              value={formValues.phoneE164}
              onChange={handleFieldChange('phoneE164')}
              error={fieldErrors.phoneE164}
              placeholder="+919845012345"
              required
            />
            <TextInput
              id="onb-city"
              label="Operating City"
              value={formValues.operatingCity}
              onChange={handleFieldChange('operatingCity')}
              error={fieldErrors.operatingCity}
              readOnly
            />

            <div className="space-y-1.5">
              <label
                htmlFor="onb-gov-id-type"
                className="block text-sm font-medium text-slate-700"
              >
                Government ID Type
              </label>
              <select
                id="onb-gov-id-type"
                value={formValues.governmentIdType}
                onChange={handleFieldChange('governmentIdType')}
                className="block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
              >
                <option value="AADHAAR">Aadhaar Card</option>
                <option value="PAN">PAN Card</option>
                <option value="VOTER_ID">Voter ID</option>
              </select>
            </div>

            <div className="sm:col-span-2">
              <TextInput
                id="onb-gov-id-number"
                label="Government ID Number"
                value={formValues.governmentIdNumber}
                onChange={handleFieldChange('governmentIdNumber')}
                error={fieldErrors.governmentIdNumber}
                placeholder="12-digit Aadhaar (masked as XXXX-XXXX-1234) or PAN/Voter ID"
                required
              />
            </div>
          </div>
        </section>

        {/* Section B: Driving Licence */}
        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="font-display text-base font-bold text-slate-900">
            2. Two-Wheeler Driving Licence
          </h3>
          <div className="mt-4 grid gap-4 sm:grid-cols-3">
            <TextInput
              id="onb-dl-number"
              label="Driving Licence Number"
              value={formValues.licenseNumber}
              onChange={handleFieldChange('licenseNumber')}
              error={fieldErrors.licenseNumber}
              placeholder="KA0320210045812"
              required
            />
            <TextInput
              id="onb-dl-expiry"
              type="date"
              label="Licence Expiry Date"
              value={formValues.licenseExpiryDate}
              onChange={handleFieldChange('licenseExpiryDate')}
              error={fieldErrors.licenseExpiryDate}
              required
            />
            <div className="space-y-1.5">
              <label
                htmlFor="onb-dl-class"
                className="block text-sm font-medium text-slate-700"
              >
                Vehicle Class
              </label>
              <select
                id="onb-dl-class"
                value={formValues.licenseClass}
                onChange={handleFieldChange('licenseClass')}
                className="block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
              >
                <option value="MCWG">MCWG (Motorcycle with Gear)</option>
                <option value="MCWOG">MCWOG (Scooter / Gearless)</option>
              </select>
              {fieldErrors.licenseClass && (
                <p className="text-xs text-rose-600">{fieldErrors.licenseClass}</p>
              )}
            </div>
          </div>
        </section>

        {/* Section C: Bank & Weekly Payout Details */}
        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="font-display text-base font-bold text-slate-900">
            3. Bank &amp; Weekly Payout Details
          </h3>
          <p className="mt-1 text-xs text-slate-500">
            Weekly driver settlements are transferred to this verified bank account. Account digits are masked after submission.
          </p>
          <div className="mt-4 grid gap-4 sm:grid-cols-2">
            <TextInput
              id="onb-bank-holder"
              label="Account Holder Name"
              value={formValues.bankAccountHolder}
              onChange={handleFieldChange('bankAccountHolder')}
              error={fieldErrors.bankAccountHolder}
              placeholder="Karthik Gowda"
              required
            />
            <TextInput
              id="onb-bank-name"
              label="Bank Name"
              value={formValues.bankName}
              onChange={handleFieldChange('bankName')}
              error={fieldErrors.bankName}
              placeholder="HDFC Bank"
              required
            />
            <TextInput
              id="onb-bank-account"
              label="Bank Account Number"
              value={formValues.bankAccountNumber}
              onChange={handleFieldChange('bankAccountNumber')}
              error={fieldErrors.bankAccountNumber}
              placeholder="9–18 digit account number"
              required
            />
            <TextInput
              id="onb-bank-ifsc"
              label="IFSC Code"
              value={formValues.bankIfscCode}
              onChange={handleFieldChange('bankIfscCode')}
              error={fieldErrors.bankIfscCode}
              placeholder="HDFC0001234"
              required
            />
            <div className="sm:col-span-2">
              <TextInput
                id="onb-bank-upi"
                label="UPI ID (Optional)"
                value={formValues.bankUpiId}
                onChange={handleFieldChange('bankUpiId')}
                error={fieldErrors.bankUpiId}
                placeholder="karthik.gowda@okhdfcbank"
              />
            </div>
          </div>
        </section>

        {/* Section D: Compliance Document Uploads */}
        <section className="space-y-4">
          <div>
            <h3 className="font-display text-base font-bold text-slate-900">
              4. Compliance Documents {!REQUIRE_DOCUMENT_UPLOADS && '(Optional for now)'}
            </h3>
            <p className="mt-1 text-xs text-slate-500">
              {REQUIRE_DOCUMENT_UPLOADS
                ? 'Uploaded files enter PENDING review. Only backend/admin workflows can mark documents APPROVED.'
                : 'File uploads are optional right now so you can submit and test onboarding without Storage configured. You can make them mandatory later via VITE_REQUIRE_DOCUMENT_UPLOADS=true.'}
            </p>
          </div>

          {vehicle === null && (
            <div
              role="status"
              className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-amber-200 bg-signal-50 px-4 py-3 text-xs text-amber-950"
            >
              <div className="flex items-center gap-2.5">
                <Bike className="h-4 w-4 shrink-0 text-signal-600" />
                <span>
                  <strong>Register your two-wheeler first</strong> before uploading Vehicle RC, Insurance, or PUC documents.
                </span>
              </div>
              <Link
                to={DRIVER_ROUTES.vehicle}
                className="rounded-lg bg-brand-600 px-3 py-1.5 font-semibold text-white hover:bg-brand-700"
              >
                Register Two-Wheeler →
              </Link>
            </div>
          )}

          {fieldErrors.documents && (
            <div
              role="alert"
              className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-2.5 text-xs text-rose-700"
            >
              {fieldErrors.documents}
            </div>
          )}

          <div className="grid gap-4 md:grid-cols-2">
            {DOCUMENT_DEFINITIONS.map((def) => {
              const doc = documents[def.type] || {};
              return (
                <DocumentUploadCard
                  key={def.type}
                  documentType={def.type}
                  title={def.title}
                  description={def.description}
                  required={def.required}
                  status={doc.status || KYC_STATUS.NOT_SUBMITTED}
                  rejectionReason={doc.rejectionReason}
                  fileName={doc.fileName}
                  mimeType={doc.mimeType}
                  sizeBytes={doc.sizeBytes}
                  uploadedAt={doc.uploadedAt}
                  accept={def.accept}
                  capture={def.capture}
                  uploading={Boolean(uploadingMap[def.type])}
                  uploadError={uploadErrorMap[def.type]}
                  disabled={isOffline}
                  onSelectFile={handleDocumentUpload}
                  onRetry={handleDocumentUpload}
                />
              );
            })}
          </div>
        </section>

        {/* Section D: Declaration & Submit */}
        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <label className="flex items-start gap-3 text-sm text-slate-700">
            <input
              id="onb-declaration"
              type="checkbox"
              checked={formValues.declarationAccepted}
              onChange={handleFieldChange('declarationAccepted')}
              className="mt-1 h-4 w-4 rounded border-slate-300 text-brand-600 focus:ring-brand-500"
            />
            <span>
              I confirm that my driving licence, two-wheeler RC, and motor insurance details are genuine and valid for parcel delivery in Bengaluru.
            </span>
          </label>
          {fieldErrors.declarationAccepted && (
            <p role="alert" className="mt-2 text-xs text-rose-600">
              {fieldErrors.declarationAccepted}
            </p>
          )}

          {submitError && (
            <div
              role="alert"
              className="mt-4 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-700"
            >
              {submitError}
            </div>
          )}

          {submitSuccess && (
            <div
              role="status"
              className="mt-4 rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-xs text-emerald-800"
            >
              {submitSuccess}
            </div>
          )}

          <div className="mt-5 flex flex-wrap items-center justify-between gap-3">
            <span className="text-xs text-slate-500">
              Submitting sets KYC status to <strong>PENDING</strong> until verified by admin.
            </span>
            <Button type="submit" disabled={submitting || isOffline}>
              <FileCheck2 className="h-4 w-4" />
              {submitting ? 'Submitting…' : 'Submit for Verification'}
            </Button>
          </div>
        </section>
      </form>
    </div>
  );
}
