import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { CheckCircle2, ClipboardCheck } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { FileUploadField } from '@/components/forms/FileUploadField';
import { TextInput } from '@/components/forms/TextInput';
import { driverService } from '@/services/api/driverService';
import { KYC_STATUS, ROUTES } from '@/constants/appConstants';

export function DriverOnboardingPage() {
  const navigate = useNavigate();
  const [form, setForm] = useState({
    fullName: '',
    email: '',
    phoneE164: '',
    emergencyContact: '',
    licenseNumber: '',
    licenseExpiryDate: '',
    operatingCity: 'Bengaluru',
  });
  const [dlFile, setDlFile] = useState(null);
  const [idFile, setIdFile] = useState(null);
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [submitted, setSubmitted] = useState(false);

  const validate = () => {
    const errors = {};
    if (!form.fullName.trim()) errors.fullName = 'Full name is required.';
    if (!form.email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
      errors.email = 'Valid email is required.';
    }
    if (!form.phoneE164.trim() || !/^\+?[1-9]\d{9,14}$/.test(form.phoneE164.trim())) {
      errors.phoneE164 = 'Enter phone in E.164 format (e.g. +919845012345).';
    }
    if (!form.licenseNumber.trim()) errors.licenseNumber = 'License number is required.';
    if (!form.licenseExpiryDate) errors.licenseExpiryDate = 'Expiry date is required.';
    if (!dlFile) errors.dlFile = 'Please attach your Driving License scan.';
    if (!idFile) errors.idFile = 'Please attach your Government ID (Aadhaar/PAN).';
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError('');
    if (!validate()) return;

    setSubmitting(true);
    try {
      await driverService.submitOnboarding(form);
      if (dlFile) await driverService.uploadDocument('DRIVING_LICENSE', dlFile);
      if (idFile) await driverService.uploadDocument('AADHAAR_PAN', idFile);
      setSubmitted(true);
    } catch (err) {
      setError(err.message || 'Unable to submit onboarding application.');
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
          Your personal details and KYC documents are now marked <strong>PENDING</strong> review.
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
      <DemoDataBanner endpoint="POST /api/v1/drivers/onboarding" />

      <div>
        <h2 className="flex items-center gap-2 font-display text-xl font-bold text-slate-900">
          <ClipboardCheck className="h-5 w-5 text-brand-600" />
          Driver Partner Onboarding
        </h2>
        <p className="mt-1 text-sm text-slate-500">
          Complete your personal information, commercial driving license details, and KYC document uploads.
        </p>
      </div>

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          {error}
        </div>
      )}

      <form onSubmit={handleSubmit} noValidate className="space-y-6">
        <section className="rounded-xl border border-slate-200 bg-white p-6">
          <h3 className="font-display text-base font-bold text-slate-900">1. Personal Information</h3>
          <div className="mt-4 grid gap-4 sm:grid-cols-2">
            <TextInput
              id="onb-name"
              label="Full Name (as on Driving License)"
              placeholder="Mahesh Gowda"
              value={form.fullName}
              onChange={(e) => setForm({ ...form, fullName: e.target.value })}
              error={fieldErrors.fullName}
              required
            />
            <TextInput
              id="onb-email"
              type="email"
              label="Email Address"
              placeholder="driver@parcelmithra.in"
              value={form.email}
              onChange={(e) => setForm({ ...form, email: e.target.value })}
              error={fieldErrors.email}
              required
            />
            <TextInput
              id="onb-phone"
              label="Mobile Number (E.164)"
              placeholder="+919740054321"
              value={form.phoneE164}
              onChange={(e) => setForm({ ...form, phoneE164: e.target.value })}
              error={fieldErrors.phoneE164}
              required
            />
            <TextInput
              id="onb-emergency"
              label="Emergency Contact Number"
              placeholder="+919845567890"
              value={form.emergencyContact}
              onChange={(e) => setForm({ ...form, emergencyContact: e.target.value })}
            />
          </div>
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-6">
          <h3 className="font-display text-base font-bold text-slate-900">2. License &amp; Operating Zone</h3>
          <div className="mt-4 grid gap-4 sm:grid-cols-3">
            <TextInput
              id="onb-dl"
              label="Driving License Number"
              placeholder="KA03-20210045892"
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
              value={form.operatingCity}
              onChange={(e) => setForm({ ...form, operatingCity: e.target.value })}
              required
            />
          </div>
        </section>

        <section className="space-y-3 rounded-xl border border-slate-200 bg-white p-6">
          <h3 className="font-display text-base font-bold text-slate-900">3. KYC Document Upload</h3>
          <FileUploadField
            id="onb-dl-file"
            label="Driving License Scan"
            description="Clear front and back scan (PDF, JPG, PNG)"
            status={dlFile ? KYC_STATUS.PENDING : KYC_STATUS.NOT_SUBMITTED}
            fileName={dlFile?.name}
            error={fieldErrors.dlFile}
            onFileSelect={(file) => {
              setDlFile(file);
              setFieldErrors((prev) => ({ ...prev, dlFile: '' }));
            }}
          />
          <FileUploadField
            id="onb-id-file"
            label="Government ID (Aadhaar / PAN)"
            description="Identity document matching your full name"
            status={idFile ? KYC_STATUS.PENDING : KYC_STATUS.NOT_SUBMITTED}
            fileName={idFile?.name}
            error={fieldErrors.idFile}
            onFileSelect={(file) => {
              setIdFile(file);
              setFieldErrors((prev) => ({ ...prev, idFile: '' }));
            }}
          />
        </section>

        <div className="flex justify-end gap-3">
          <Button type="button" variant="outline" onClick={() => navigate(ROUTES.DRIVER)} disabled={submitting}>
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
