import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { CheckCircle2, ClipboardCheck } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { FileUploadField } from '@/components/forms/FileUploadField';
import { TextInput } from '@/components/forms/TextInput';
import { driverService } from '@/services/api/driverService';
import { KYC_STATUS, ROUTES } from '@/constants/appConstants';

const MAX_FILE_BYTES = 10 * 1024 * 1024;
const ALLOWED_TYPES = ['application/pdf', 'image/jpeg', 'image/png'];

export function DriverOnboardingPage() {
  const navigate = useNavigate();
  const [form, setForm] = useState({
    licenseNumber: '',
    licenseExpiryDate: '',
    operatingCity: 'Bengaluru',
  });
  const [dlFrontFile, setDlFrontFile] = useState(null);
  const [dlBackFile, setDlBackFile] = useState(null);
  const [idFile, setIdFile] = useState(null);
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [submitted, setSubmitted] = useState(false);
  const [isDemo, setIsDemo] = useState(false);

  const validateFile = (file) => {
    if (!ALLOWED_TYPES.includes(file.type)) {
      return 'Unsupported file type. Upload PDF, JPG, or PNG.';
    }
    if (file.size <= 0 || file.size > MAX_FILE_BYTES) {
      return 'File size must be between 1 byte and 10 MB.';
    }
    return '';
  };

  const validate = () => {
    const errors = {};
    if (!form.licenseNumber.trim()) {
      errors.licenseNumber = 'Driving license number is required.';
    } else if (form.licenseNumber.trim().length > 40) {
      errors.licenseNumber = 'License number must not exceed 40 characters.';
    }

    if (!form.licenseExpiryDate) {
      errors.licenseExpiryDate = 'License expiry date is required.';
    } else {
      const today = new Date().toISOString().slice(0, 10);
      if (form.licenseExpiryDate <= today) {
        errors.licenseExpiryDate = 'License expiry date must be in the future.';
      }
    }

    if (!form.operatingCity.trim()) {
      errors.operatingCity = 'Operating city is required.';
    } else if (form.operatingCity.trim().length > 80) {
      errors.operatingCity = 'Operating city must not exceed 80 characters.';
    }

    if (!dlFrontFile) errors.dlFrontFile = 'Please attach your Driving License (Front) scan.';
    if (!dlBackFile) errors.dlBackFile = 'Please attach your Driving License (Back) scan.';
    if (!idFile) errors.idFile = 'Please attach your Masked Aadhaar document.';
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError('');
    if (!validate()) return;

    setSubmitting(true);
    try {
      const onbRes = await driverService.submitOnboarding({
        licenseNumber: form.licenseNumber.trim().toUpperCase(),
        licenseExpiryDate: form.licenseExpiryDate,
        operatingCity: form.operatingCity.trim(),
      });
      let demoMode = Boolean(onbRes.isDemo);

      for (const [docType, file] of [
        ['DRIVING_LICENSE_FRONT', dlFrontFile],
        ['DRIVING_LICENSE_BACK', dlBackFile],
        ['AADHAAR_MASKED', idFile],
      ]) {
        if (file) {
          const docRes = await driverService.registerDocument({
            documentType: docType,
            file,
            expiryDate: docType.startsWith('DRIVING_LICENSE') ? form.licenseExpiryDate : null,
          });
          demoMode = demoMode || Boolean(docRes.isDemo);
        }
      }

      setIsDemo(demoMode);
      setSubmitted(true);
    } catch (err) {
      setError(
        err?.response?.data?.message || err.message || 'Unable to submit onboarding application.'
      );
    } finally {
      setSubmitting(false);
    }
  };

  if (submitted) {
    return (
      <div className="mx-auto max-w-2xl rounded-2xl border border-emerald-200 bg-white p-8 text-center">
        <div className="mx-auto inline-flex h-12 w-12 items-center justify-center rounded-full bg-emerald-50 text-emerald-600">
          <CheckCircle2 className="h-6 w-6" />
        </div>
        <h2 className="mt-4 font-display text-xl font-bold text-slate-900">
          Onboarding Application Submitted
        </h2>
        <p className="mt-2 text-sm text-slate-600">
          Your license details and KYC document metadata are now marked <strong>PENDING</strong> review.
          You can track verification status from your Driver Profile.
        </p>
        <div className="mt-6 flex justify-center gap-3">
          <Button size="sm" onClick={() => navigate(ROUTES.DRIVER_PROFILE)}>
            Go to Profile &amp; KYC
          </Button>
          <Button variant="outline" size="sm" onClick={() => navigate(ROUTES.DRIVER)}>
            Back to Dashboard
          </Button>
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      {isDemo && <DemoDataBanner endpoint="POST /api/v1/drivers/onboarding" />}

      <div>
        <h2 className="flex items-center gap-2 font-display text-xl font-bold text-slate-900">
          <ClipboardCheck className="h-5 w-5 text-brand-600" />
          Driver Partner Onboarding
        </h2>
        <p className="mt-1 text-sm text-slate-500">
          Submit your commercial driving license details, operating city, and KYC documents for verification.
        </p>
      </div>

      {error && (
        <div
          role="alert"
          className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800"
        >
          {error}
        </div>
      )}

      <form onSubmit={handleSubmit} noValidate className="space-y-6">
        <section className="rounded-xl border border-slate-200 bg-white p-6">
          <h3 className="font-display text-base font-bold text-slate-900">
            1. Driving License &amp; Operating Zone
          </h3>
          <div className="mt-4 grid gap-4 sm:grid-cols-3">
            <TextInput
              id="onb-dl"
              label="Driving License Number"
              placeholder="KA03-20210045892"
              maxLength={40}
              value={form.licenseNumber}
              onChange={(e) => setForm({ ...form, licenseNumber: e.target.value.toUpperCase() })}
              error={fieldErrors.licenseNumber}
              required
            />
            <TextInput
              id="onb-expiry"
              type="date"
              label="License Expiry Date"
              value={form.licenseExpiryDate}
              onChange={(e) => setForm({ ...form, licenseExpiryDate: e.target.value })}
              error={fieldErrors.licenseExpiryDate}
              required
            />
            <TextInput
              id="onb-city"
              label="Operating City"
              maxLength={80}
              value={form.operatingCity}
              onChange={(e) => setForm({ ...form, operatingCity: e.target.value })}
              error={fieldErrors.operatingCity}
              required
            />
          </div>
        </section>

        <section className="space-y-3 rounded-xl border border-slate-200 bg-white p-6">
          <h3 className="font-display text-base font-bold text-slate-900">2. KYC Document Upload</h3>
          <FileUploadField
            id="onb-dl-front"
            label="Driving License (Front)"
            description="Clear front scan (PDF, JPG, PNG up to 10 MB)"
            status={dlFrontFile ? KYC_STATUS.PENDING : KYC_STATUS.NOT_SUBMITTED}
            fileName={dlFrontFile?.name}
            error={fieldErrors.dlFrontFile}
            onFileSelect={(file) => {
              const err = validateFile(file);
              if (err) {
                setFieldErrors((prev) => ({ ...prev, dlFrontFile: err }));
                return;
              }
              setDlFrontFile(file);
              setFieldErrors((prev) => ({ ...prev, dlFrontFile: '' }));
            }}
          />
          <FileUploadField
            id="onb-dl-back"
            label="Driving License (Back)"
            description="Clear back scan (PDF, JPG, PNG up to 10 MB)"
            status={dlBackFile ? KYC_STATUS.PENDING : KYC_STATUS.NOT_SUBMITTED}
            fileName={dlBackFile?.name}
            error={fieldErrors.dlBackFile}
            onFileSelect={(file) => {
              const err = validateFile(file);
              if (err) {
                setFieldErrors((prev) => ({ ...prev, dlBackFile: err }));
                return;
              }
              setDlBackFile(file);
              setFieldErrors((prev) => ({ ...prev, dlBackFile: '' }));
            }}
          />
          <FileUploadField
            id="onb-id-file"
            label="Masked Aadhaar Card"
            description="Identity document matching your profile name (PDF, JPG, PNG up to 10 MB)"
            status={idFile ? KYC_STATUS.PENDING : KYC_STATUS.NOT_SUBMITTED}
            fileName={idFile?.name}
            error={fieldErrors.idFile}
            onFileSelect={(file) => {
              const err = validateFile(file);
              if (err) {
                setFieldErrors((prev) => ({ ...prev, idFile: err }));
                return;
              }
              setIdFile(file);
              setFieldErrors((prev) => ({ ...prev, idFile: '' }));
            }}
          />
        </section>

        <div className="flex justify-end gap-3">
          <Button
            type="button"
            variant="outline"
            onClick={() => navigate(ROUTES.DRIVER)}
            disabled={submitting}
          >
            Cancel
          </Button>
          <Button type="submit" disabled={submitting}>
            {submitting ? 'Submitting…' : 'Submit Onboarding Application'}
          </Button>
        </div>
      </form>
    </div>
  );
}
