import { useEffect, useMemo, useState } from 'react';
import { CheckCircle2, Download, Edit3, Save, ShieldCheck, User, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { FileUploadField } from '@/components/forms/FileUploadField';
import { TextInput } from '@/components/forms/TextInput';
import { DRIVER_DOCUMENT_CATALOG, driverService } from '@/services/api/driverService';
import { KYC_STATUS } from '@/constants/appConstants';

const KYC_TONE = {
  [KYC_STATUS.APPROVED]: 'success',
  [KYC_STATUS.PENDING]: 'warning',
  [KYC_STATUS.REJECTED]: 'danger',
  [KYC_STATUS.NOT_SUBMITTED]: 'neutral',
};

const MAX_FILE_BYTES = 10 * 1024 * 1024;
const ALLOWED_TYPES = ['application/pdf', 'image/jpeg', 'image/png'];

export function DriverProfilePage() {
  const [driver, setDriver] = useState(null);
  const [form, setForm] = useState(null);
  const [docs, setDocs] = useState([]);
  const [isEditing, setIsEditing] = useState(false);
  const [isDemo, setIsDemo] = useState(false);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [docErrors, setDocErrors] = useState({});
  const [docExpiries, setDocExpiries] = useState({});
  const [fieldErrors, setFieldErrors] = useState({});
  const [successMsg, setSuccessMsg] = useState('');

  const loadData = async () => {
    setLoading(true);
    setError('');
    try {
      const [profileRes, docsRes] = await Promise.all([
        driverService.getProfile(),
        driverService.getDocuments(),
      ]);
      setDriver(profileRes.data);
      setForm(profileRes.data);
      setDocs(docsRes.data || []);
      setIsDemo(Boolean(profileRes.isDemo || docsRes.isDemo));
    } catch (err) {
      setError(
        err?.response?.data?.message || err.message || 'Unable to load driver profile.'
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const docByType = useMemo(() => {
    const map = new Map();
    docs.forEach((doc) => {
      if (!map.has(doc.documentType)) {
        map.set(doc.documentType, doc);
      }
    });
    return map;
  }, [docs]);

  const validate = () => {
    const errors = {};
    if (form.licenseNumber && form.licenseNumber.trim().length > 40) {
      errors.licenseNumber = 'License number must not exceed 40 characters.';
    }
    if (form.licenseExpiryDate) {
      const today = new Date().toISOString().slice(0, 10);
      if (form.licenseExpiryDate <= today) {
        errors.licenseExpiryDate = 'License expiry date must be in the future.';
      }
    }
    if (!form.operatingCity?.trim()) {
      errors.operatingCity = 'Operating city is required.';
    } else if (form.operatingCity.trim().length > 80) {
      errors.operatingCity = 'Operating city must not exceed 80 characters.';
    }
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSaveProfile = async (event) => {
    event.preventDefault();
    setError('');
    setSuccessMsg('');
    if (!validate()) return;

    setSaving(true);
    try {
      const res = await driverService.updateProfile({
        licenseNumber: form.licenseNumber?.trim().toUpperCase() || '',
        licenseExpiryDate: form.licenseExpiryDate || null,
        operatingCity: form.operatingCity.trim(),
      });
      setDriver(res.data);
      setForm(res.data);
      setIsDemo(res.isDemo);
      setIsEditing(false);
      setSuccessMsg('Driver profile updated successfully.');
    } catch (err) {
      setError(
        err?.response?.data?.message || err.message || 'Failed to update driver profile.'
      );
    } finally {
      setSaving(false);
    }
  };

  const handleDocumentUpload = async (documentType, file) => {
    setDocErrors((prev) => ({ ...prev, [documentType]: '' }));
    setSuccessMsg('');

    if (!ALLOWED_TYPES.includes(file.type)) {
      setDocErrors((prev) => ({
        ...prev,
        [documentType]: 'Unsupported file type. Please upload PDF, JPG, or PNG.',
      }));
      return;
    }
    if (file.size <= 0 || file.size > MAX_FILE_BYTES) {
      setDocErrors((prev) => ({
        ...prev,
        [documentType]: 'File size must be between 1 byte and 10 MB.',
      }));
      return;
    }

    try {
      const res = await driverService.registerDocument({
        documentType,
        file,
        expiryDate: docExpiries[documentType] || null,
      });
      setDocs((prev) => [res.data, ...prev.filter((d) => d.documentType !== documentType)]);
      setIsDemo(res.isDemo);
      setSuccessMsg(
        res.uploadedToStorage
          ? `${documentType} uploaded and submitted for verification.`
          : `${documentType} metadata registered (Storage upload skipped because signedUploadUrl is not configured).`
      );
    } catch (err) {
      setDocErrors((prev) => ({
        ...prev,
        [documentType]:
          err?.response?.data?.message || err.message || 'Document registration failed.',
      }));
    }
  };

  const handleDownload = async (documentType, docId) => {
    setDocErrors((prev) => ({ ...prev, [documentType]: '' }));
    try {
      const res = await driverService.getDocumentDownloadUrl(docId);
      if (res?.signedUrl) {
        window.open(res.signedUrl, '_blank', 'noopener,noreferrer');
      }
    } catch (err) {
      setDocErrors((prev) => ({
        ...prev,
        [documentType]:
          err?.response?.data?.message || err.message || 'Unable to generate download URL.',
      }));
    }
  };

  if (loading) return <LoadingState label="Loading driver profile & KYC…" />;

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      {isDemo && <DemoDataBanner endpoint="/api/v1/drivers/me" />}

      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-display text-xl font-bold text-slate-900">Driver Profile &amp; KYC</h2>
          <p className="mt-1 text-sm text-slate-500">
            Manage commercial driving license details, operating city, and compliance documents.
          </p>
        </div>
        {!isEditing && driver && (
          <Button size="sm" onClick={() => setIsEditing(true)}>
            <Edit3 className="h-4 w-4" />
            Edit Driver Profile
          </Button>
        )}
      </div>

      {successMsg && (
        <div
          role="status"
          className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800"
        >
          <CheckCircle2 className="h-4 w-4 text-emerald-600" />
          {successMsg}
        </div>
      )}

      {error && (
        <div
          role="alert"
          className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800"
        >
          {error}
        </div>
      )}

      {driver && (
        <section className="rounded-xl border border-slate-200 bg-white p-6">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 pb-5">
            <div className="flex items-center gap-3.5">
              <div className="inline-flex h-12 w-12 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
                <User className="h-6 w-6" />
              </div>
              <div>
                <h3 className="font-display text-base font-bold text-slate-900">
                  {driver.fullName || 'Driver Partner'}
                </h3>
                <p className="text-sm text-slate-500">{driver.email || '—'}</p>
              </div>
            </div>
            <StatusBadge tone={KYC_TONE[driver.kycStatus] || 'neutral'}>
              KYC: {driver.kycStatus || KYC_STATUS.NOT_SUBMITTED}
            </StatusBadge>
          </div>

          {isEditing && form ? (
            <form onSubmit={handleSaveProfile} noValidate className="mt-6 space-y-4">
              <div className="rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-xs text-slate-600">
                Identity fields (name, email, phone) are managed by your account identity profile and cannot be updated here.
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <TextInput id="drv-name" label="Full Name" value={driver.fullName || ''} disabled />
                <TextInput id="drv-phone" label="Phone Number" value={driver.phone || ''} disabled />
                <TextInput
                  id="drv-license"
                  label="Driving License Number"
                  maxLength={40}
                  value={form.licenseNumber || ''}
                  onChange={(e) => setForm({ ...form, licenseNumber: e.target.value.toUpperCase() })}
                  error={fieldErrors.licenseNumber}
                />
                <TextInput
                  id="drv-expiry"
                  type="date"
                  label="License Expiry Date"
                  value={form.licenseExpiryDate || ''}
                  onChange={(e) => setForm({ ...form, licenseExpiryDate: e.target.value })}
                  error={fieldErrors.licenseExpiryDate}
                />
                <TextInput
                  id="drv-city"
                  label="Operating City"
                  maxLength={80}
                  value={form.operatingCity || ''}
                  onChange={(e) => setForm({ ...form, operatingCity: e.target.value })}
                  error={fieldErrors.operatingCity}
                  required
                />
              </div>

              <div className="flex justify-end gap-2.5 border-t border-slate-100 pt-4">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => {
                    setForm(driver);
                    setFieldErrors({});
                    setIsEditing(false);
                  }}
                  disabled={saving}
                >
                  <X className="h-4 w-4" />
                  Cancel
                </Button>
                <Button type="submit" size="sm" disabled={saving}>
                  <Save className="h-4 w-4" />
                  {saving ? 'Saving…' : 'Save Profile'}
                </Button>
              </div>
            </form>
          ) : (
            <dl className="mt-6 grid gap-5 sm:grid-cols-2">
              {[
                { label: 'Phone Number', value: driver.phone || '—' },
                { label: 'Operating City', value: driver.operatingCity || 'Bengaluru' },
                { label: 'Driving License Number', value: driver.licenseNumber || '—' },
                { label: 'License Expiry Date', value: driver.licenseExpiryDate || '—' },
                { label: 'Account Status', value: driver.accountStatus || 'ACTIVE' },
                { label: 'Availability', value: driver.availabilityStatus || 'OFFLINE' },
              ].map((item) => (
                <div key={item.label}>
                  <dt className="text-xs font-medium uppercase tracking-wide text-slate-500">{item.label}</dt>
                  <dd className="mt-1 text-sm font-medium text-slate-900">{item.value}</dd>
                </div>
              ))}
            </dl>
          )}
        </section>
      )}

      {/* Document Upload & Verification Section */}
      <section className="space-y-4">
        <div className="flex items-center gap-2">
          <ShieldCheck className="h-5 w-5 text-brand-600" />
          <h3 className="font-display text-lg font-bold text-slate-900">Compliance Documents</h3>
        </div>
        <div className="space-y-4">
          {DRIVER_DOCUMENT_CATALOG.map((spec) => {
            const uploaded = docByType.get(spec.documentType);
            const fileLabel = uploaded?.storagePath
              ? uploaded.storagePath.split('/').pop()
              : undefined;
            return (
              <div key={spec.documentType} className="space-y-2">
                <FileUploadField
                  id={`doc-${spec.documentType}`}
                  label={spec.label}
                  description={`${spec.description} · PDF, JPG, PNG up to 10 MB`}
                  status={uploaded?.verificationStatus || KYC_STATUS.NOT_SUBMITTED}
                  fileName={fileLabel}
                  uploadedAt={uploaded?.updatedAt?.slice(0, 10)}
                  error={docErrors[spec.documentType]}
                  onFileSelect={(file) => handleDocumentUpload(spec.documentType, file)}
                />

                <div className="flex flex-wrap items-center justify-between gap-3 px-1">
                  <div className="flex items-center gap-2 text-xs text-slate-500">
                    <label htmlFor={`exp-${spec.documentType}`}>Expiry (optional):</label>
                    <input
                      id={`exp-${spec.documentType}`}
                      type="date"
                      value={docExpiries[spec.documentType] || ''}
                      onChange={(e) =>
                        setDocExpiries((prev) => ({
                          ...prev,
                          [spec.documentType]: e.target.value,
                        }))
                      }
                      className="rounded border border-slate-300 bg-white px-2 py-1 text-xs text-slate-700"
                    />
                  </div>

                  {uploaded?.rejectionReason && (
                    <span className="text-xs text-rose-600">
                      Rejected: {uploaded.rejectionReason}
                    </span>
                  )}

                  {uploaded?.id && !isDemo && (
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => handleDownload(spec.documentType, uploaded.id)}
                    >
                      <Download className="h-3.5 w-3.5" />
                      Download
                    </Button>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      </section>
    </div>
  );
}
