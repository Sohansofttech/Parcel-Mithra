import { useEffect, useState } from 'react';
import { CheckCircle2, Edit3, Save, ShieldCheck, User, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { FileUploadField } from '@/components/forms/FileUploadField';
import { TextInput } from '@/components/forms/TextInput';
import { driverService } from '@/services/api/driverService';
import { KYC_STATUS } from '@/constants/appConstants';

const KYC_TONE = {
  [KYC_STATUS.APPROVED]: 'success',
  [KYC_STATUS.PENDING]: 'warning',
  [KYC_STATUS.REJECTED]: 'danger',
  [KYC_STATUS.NOT_SUBMITTED]: 'neutral',
};

const MAX_FILE_BYTES = 5 * 1024 * 1024;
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
      setError(err.message || 'Unable to load driver profile.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const validate = () => {
    const errors = {};
    if (!form.fullName?.trim()) errors.fullName = 'Full name is required.';
    if (!form.phoneE164?.trim() || !/^\+?[1-9]\d{9,14}$/.test(form.phoneE164.trim())) {
      errors.phoneE164 = 'Valid phone number is required.';
    }
    if (!form.licenseNumber?.trim()) errors.licenseNumber = 'Driving license number is required.';
    if (!form.licenseExpiryDate) errors.licenseExpiryDate = 'License expiry date is required.';
    if (!form.operatingCity?.trim()) errors.operatingCity = 'Operating city is required.';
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
      const res = await driverService.updateProfile(form);
      setDriver(res.data);
      setForm(res.data);
      setIsDemo(res.isDemo);
      setIsEditing(false);
      setSuccessMsg('Driver profile updated successfully.');
    } catch (err) {
      setError(err.message || 'Failed to update driver profile.');
    } finally {
      setSaving(false);
    }
  };

  const handleDocumentUpload = async (docType, file) => {
    setDocErrors((prev) => ({ ...prev, [docType]: '' }));
    setSuccessMsg('');

    if (!ALLOWED_TYPES.includes(file.type)) {
      setDocErrors((prev) => ({
        ...prev,
        [docType]: 'Unsupported file type. Please upload PDF, JPG, or PNG.',
      }));
      return;
    }
    if (file.size > MAX_FILE_BYTES) {
      setDocErrors((prev) => ({
        ...prev,
        [docType]: 'File exceeds 5 MB limit.',
      }));
      return;
    }

    try {
      const res = await driverService.uploadDocument(docType, file);
      setDocs((prev) => prev.map((d) => (d.type === docType ? res.data : d)));
      setIsDemo(res.isDemo);
      setSuccessMsg(`Document "${file.name}" submitted for verification.`);
    } catch (err) {
      setDocErrors((prev) => ({
        ...prev,
        [docType]: err.message || 'Upload failed.',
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
            Manage personal information, commercial license details, and compliance documents.
          </p>
        </div>
        {!isEditing && (
          <Button size="sm" onClick={() => setIsEditing(true)}>
            <Edit3 className="h-4 w-4" />
            Edit Driver Profile
          </Button>
        )}
      </div>

      {successMsg && (
        <div role="status" className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800">
          <CheckCircle2 className="h-4 w-4 text-emerald-600" />
          {successMsg}
        </div>
      )}

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          {error}
        </div>
      )}

      {/* Profile Section */}
      <section className="rounded-xl border border-slate-200 bg-white p-6">
        <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 pb-5">
          <div className="flex items-center gap-3.5">
            <div className="inline-flex h-12 w-12 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
              <User className="h-6 w-6" />
            </div>
            <div>
              <h3 className="font-display text-base font-bold text-slate-900">{driver?.fullName}</h3>
              <p className="text-sm text-slate-500">{driver?.email}</p>
            </div>
          </div>
          <StatusBadge tone={KYC_TONE[driver?.kycStatus] || 'neutral'}>
            KYC: {driver?.kycStatus || KYC_STATUS.NOT_SUBMITTED}
          </StatusBadge>
        </div>

        {isEditing ? (
          <form onSubmit={handleSaveProfile} noValidate className="mt-6 space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <TextInput
                id="drv-name"
                label="Full Name"
                value={form.fullName || ''}
                onChange={(e) => setForm({ ...form, fullName: e.target.value })}
                error={fieldErrors.fullName}
                required
              />
              <TextInput
                id="drv-phone"
                label="Phone Number"
                value={form.phoneE164 || ''}
                onChange={(e) => setForm({ ...form, phoneE164: e.target.value })}
                error={fieldErrors.phoneE164}
                required
              />
              <TextInput
                id="drv-license"
                label="Driving License Number"
                value={form.licenseNumber || ''}
                onChange={(e) => setForm({ ...form, licenseNumber: e.target.value.toUpperCase() })}
                error={fieldErrors.licenseNumber}
                required
              />
              <TextInput
                id="drv-expiry"
                type="date"
                label="License Expiry Date"
                value={form.licenseExpiryDate || ''}
                onChange={(e) => setForm({ ...form, licenseExpiryDate: e.target.value })}
                error={fieldErrors.licenseExpiryDate}
                required
              />
              <TextInput
                id="drv-city"
                label="Operating City"
                value={form.operatingCity || ''}
                onChange={(e) => setForm({ ...form, operatingCity: e.target.value })}
                error={fieldErrors.operatingCity}
                required
              />
              <TextInput
                id="drv-emergency"
                label="Emergency Contact"
                value={form.emergencyContact || ''}
                onChange={(e) => setForm({ ...form, emergencyContact: e.target.value })}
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
              { label: 'Phone Number', value: driver?.phoneE164 || '—' },
              { label: 'Operating City', value: driver?.operatingCity || 'Bengaluru' },
              { label: 'Driving License Number', value: driver?.licenseNumber || '—' },
              { label: 'License Expiry Date', value: driver?.licenseExpiryDate || '—' },
              { label: 'Emergency Contact', value: driver?.emergencyContact || 'Not provided' },
              { label: 'Availability', value: driver?.availabilityStatus || 'OFFLINE' },
            ].map((item) => (
              <div key={item.label}>
                <dt className="text-xs font-medium uppercase tracking-wide text-slate-500">{item.label}</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{item.value}</dd>
              </div>
            ))}
          </dl>
        )}
      </section>

      {/* Document Upload & Verification Section */}
      <section className="space-y-4">
        <div className="flex items-center gap-2">
          <ShieldCheck className="h-5 w-5 text-brand-600" />
          <h3 className="font-display text-lg font-bold text-slate-900">
            Compliance Documents
          </h3>
        </div>
        <div className="space-y-3">
          {docs.map((doc) => (
            <FileUploadField
              key={doc.type}
              id={`doc-${doc.type}`}
              label={doc.label}
              description={doc.description}
              status={doc.status}
              fileName={doc.fileName}
              uploadedAt={doc.uploadedAt}
              error={docErrors[doc.type]}
              onFileSelect={(file) => handleDocumentUpload(doc.type, file)}
            />
          ))}
        </div>
      </section>
    </div>
  );
}
