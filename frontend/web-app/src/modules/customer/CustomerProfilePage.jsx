import { useEffect, useState } from 'react';
import { CheckCircle2, Edit3, Save, User, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { SelectInput } from '@/components/forms/SelectInput';
import { TextInput } from '@/components/forms/TextInput';
import { customerService } from '@/services/api/customerService';
import { useAuth } from '@/hooks/useAuth';

const CUSTOMER_TYPES = [
  { value: 'INDIVIDUAL', label: 'Individual' },
  { value: 'BUSINESS', label: 'Business' },
];

const GSTIN_REGEX = /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$/;

export function CustomerProfilePage() {
  const { isCustomerPreview } = useAuth();
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState(null);
  const [isEditing, setIsEditing] = useState(false);
  const [isDemo, setIsDemo] = useState(false);
  const [isPreview, setIsPreview] = useState(false);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  const loadProfile = async () => {
    setLoading(true);
    setError('');
    try {
      const res = await customerService.getProfile();
      setProfile(res.data);
      setForm(res.data);
      setIsDemo(res.isDemo);
      setIsPreview(Boolean(res.isPreview));
    } catch (err) {
      setError(
        err?.response?.data?.message || err.message || 'Unable to load customer profile.'
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadProfile();
  }, []);

  const validate = () => {
    const errors = {};
    if (form.customerType && !['INDIVIDUAL', 'BUSINESS'].includes(form.customerType)) {
      errors.customerType = 'Customer type must be INDIVIDUAL or BUSINESS.';
    }
    const gst = form.gstNumber?.trim().toUpperCase() || '';
    if (gst && !GSTIN_REGEX.test(gst)) {
      errors.gstNumber = 'GST number must be a valid 15-character GSTIN (e.g. 29AABCK1234F1Z5).';
    }
    if (!form.defaultCity?.trim()) {
      errors.defaultCity = 'Default city is required.';
    } else if (form.defaultCity.trim().length > 80) {
      errors.defaultCity = 'Default city must not exceed 80 characters.';
    }
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSave = async (event) => {
    event.preventDefault();
    setSuccessMsg('');
    setError('');
    if (!validate()) return;

    setSaving(true);
    try {
      const res = await customerService.updateProfile({
        customerType: form.customerType,
        companyName: form.companyName?.trim() || '',
        gstNumber: form.gstNumber?.trim().toUpperCase() || '',
        billingAddress: form.billingAddress?.trim() || '',
        defaultCity: form.defaultCity.trim(),
      });
      setProfile(res.data);
      setForm(res.data);
      setIsDemo(res.isDemo);
      setIsPreview(Boolean(res.isPreview));
      setIsEditing(false);
      setSuccessMsg('Customer profile updated successfully.');
    } catch (err) {
      setError(
        err?.response?.data?.message || err.message || 'Failed to update customer profile.'
      );
    } finally {
      setSaving(false);
    }
  };

  const handleCancel = () => {
    setForm(profile);
    setFieldErrors({});
    setIsEditing(false);
  };

  if (loading) return <LoadingState label="Loading customer profile…" />;

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      {isDemo && !isPreview && <DemoDataBanner endpoint="GET / PUT /api/v1/customers/me" />}

      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-display text-xl font-bold text-slate-900">Customer Profile</h2>
          <p className="mt-1 text-sm text-slate-500">
            Manage your business billing details, customer type, GSTIN, and default operating city.
          </p>
        </div>

        {!isEditing && profile && (
          <Button
            size="sm"
            onClick={() => setIsEditing(true)}
            disabled={isCustomerPreview}
            title={isCustomerPreview ? 'Disabled in Development Preview Mode' : undefined}
          >
            <Edit3 className="h-4 w-4" />
            Edit Profile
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

      {profile && (
        <div className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 pb-5">
            <div className="flex items-center gap-3.5">
              <div className="inline-flex h-12 w-12 items-center justify-center rounded-xl bg-brand-600 text-white shadow-sm">
                <User className="h-6 w-6" />
              </div>
              <div>
                <h3 className="font-display text-base font-bold text-slate-900">
                  {profile.fullName || 'Customer Account'}
                </h3>
                <p className="text-sm text-slate-500">{profile.email || '—'}</p>
              </div>
            </div>
            <div className="flex items-center gap-2">
              <StatusBadge tone="info">{profile.customerType || 'INDIVIDUAL'}</StatusBadge>
              <StatusBadge tone="success">{profile.accountStatus || 'ACTIVE'}</StatusBadge>
            </div>
          </div>

          {isEditing && form ? (
            <form onSubmit={handleSave} noValidate className="mt-6 space-y-5">
              <div className="rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-xs text-slate-600">
                Identity fields (name, email, phone) are managed by your account identity profile and cannot be modified here.
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <TextInput
                  id="cust-fullName"
                  label="Full Name"
                  value={profile.fullName || ''}
                  disabled
                />
                <TextInput
                  id="cust-phone"
                  label="Phone Number"
                  value={profile.phone || ''}
                  disabled
                />
                <SelectInput
                  id="cust-type"
                  label="Customer Type"
                  value={form.customerType || 'INDIVIDUAL'}
                  options={CUSTOMER_TYPES}
                  onChange={(e) => setForm({ ...form, customerType: e.target.value })}
                  error={fieldErrors.customerType}
                />
                <TextInput
                  id="cust-city"
                  label="Default Operating City"
                  maxLength={80}
                  value={form.defaultCity || ''}
                  onChange={(e) => setForm({ ...form, defaultCity: e.target.value })}
                  error={fieldErrors.defaultCity}
                  required
                />
                <TextInput
                  id="cust-company"
                  label="Company / Business Name"
                  placeholder="Optional for individual shippers"
                  maxLength={200}
                  value={form.companyName || ''}
                  onChange={(e) => setForm({ ...form, companyName: e.target.value })}
                />
                <TextInput
                  id="cust-gst"
                  label="GSTIN (15 characters)"
                  placeholder="29AABCK1234F1Z5"
                  maxLength={15}
                  value={form.gstNumber || ''}
                  onChange={(e) => setForm({ ...form, gstNumber: e.target.value.toUpperCase() })}
                  error={fieldErrors.gstNumber}
                />
              </div>

              <div className="space-y-1.5">
                <label htmlFor="cust-billing" className="block text-sm font-medium text-slate-700">
                  Billing Address
                </label>
                <textarea
                  id="cust-billing"
                  rows={3}
                  maxLength={1000}
                  value={form.billingAddress || ''}
                  onChange={(e) => setForm({ ...form, billingAddress: e.target.value })}
                  className="block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
                />
              </div>

              <div className="flex flex-wrap justify-end gap-2.5 border-t border-slate-100 pt-4">
                <Button type="button" variant="outline" size="sm" onClick={handleCancel} disabled={saving}>
                  <X className="h-4 w-4" />
                  Cancel
                </Button>
                <Button type="submit" size="sm" disabled={saving}>
                  <Save className="h-4 w-4" />
                  {saving ? 'Saving…' : 'Save Changes'}
                </Button>
              </div>
            </form>
          ) : (
            <dl className="mt-6 grid gap-4 sm:grid-cols-2">
              {[
                { label: 'Phone Number', value: profile.phone || '—' },
                { label: 'Customer Type', value: profile.customerType || 'INDIVIDUAL' },
                { label: 'Default City', value: profile.defaultCity || 'Bengaluru' },
                { label: 'Company Name', value: profile.companyName || 'Individual Account' },
                { label: 'GSTIN', value: profile.gstNumber || 'Not configured' },
                { label: 'Billing Address', value: profile.billingAddress || 'Not provided', full: true },
              ].map((item) => (
                <div
                  key={item.label}
                  className={`rounded-xl border border-slate-100 bg-slate-50/50 p-3.5 ${item.full ? 'sm:col-span-2' : ''}`}
                >
                  <dt className="text-xs font-medium uppercase tracking-wide text-slate-500">{item.label}</dt>
                  <dd className="mt-1 text-sm font-medium text-slate-900">{item.value}</dd>
                </div>
              ))}
            </dl>
          )}
        </div>
      )}
    </div>
  );
}
