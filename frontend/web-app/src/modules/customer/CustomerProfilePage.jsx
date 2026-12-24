import { useEffect, useState } from 'react';
import { CheckCircle2, Edit3, Save, User, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { TextInput } from '@/components/forms/TextInput';
import { customerService } from '@/services/api/customerService';

export function CustomerProfilePage() {
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState(null);
  const [isEditing, setIsEditing] = useState(false);
  const [isDemo, setIsDemo] = useState(false);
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
    } catch (err) {
      setError(err.message || 'Unable to load customer profile.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadProfile();
  }, []);

  const validate = () => {
    const errors = {};
    if (!form.fullName?.trim()) errors.fullName = 'Full name is required.';
    if (!form.email?.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
      errors.email = 'Valid email address is required.';
    }
    if (!form.phoneE164?.trim() || !/^\+?[1-9]\d{9,14}$/.test(form.phoneE164.trim())) {
      errors.phoneE164 = 'Enter a valid phone number (e.g. +919845012345).';
    }
    if (form.gstNumber?.trim() && form.gstNumber.trim().length !== 15) {
      errors.gstNumber = 'GST number must be exactly 15 characters.';
    }
    if (!form.defaultCity?.trim()) errors.defaultCity = 'Operating city is required.';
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
        ...form,
        fullName: form.fullName.trim(),
        email: form.email.trim(),
        phoneE164: form.phoneE164.trim(),
        gstNumber: form.gstNumber?.trim().toUpperCase() || '',
      });
      setProfile(res.data);
      setForm(res.data);
      setIsDemo(res.isDemo);
      setIsEditing(false);
      setSuccessMsg('Customer profile updated successfully.');
    } catch (err) {
      setError(err.message || 'Failed to update customer profile.');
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
      {isDemo && <DemoDataBanner endpoint="GET / PUT /api/v1/customers/me" />}

      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-display text-xl font-bold text-slate-900">Customer Profile</h2>
          <p className="mt-1 text-sm text-slate-500">
            Manage your business billing details, GSTIN, and primary contact information.
          </p>
        </div>

        {!isEditing && (
          <Button size="sm" onClick={() => setIsEditing(true)}>
            <Edit3 className="h-4 w-4" />
            Edit Profile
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

      <div className="rounded-xl border border-slate-200 bg-white p-6">
        <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 pb-5">
          <div className="flex items-center gap-3.5">
            <div className="inline-flex h-12 w-12 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
              <User className="h-6 w-6" />
            </div>
            <div>
              <h3 className="font-display text-base font-bold text-slate-900">{profile?.fullName}</h3>
              <p className="text-sm text-slate-500">{profile?.email}</p>
            </div>
          </div>
          <StatusBadge tone="success">{profile?.accountStatus || 'ACTIVE'}</StatusBadge>
        </div>

        {isEditing ? (
          <form onSubmit={handleSave} noValidate className="mt-6 space-y-5">
            <div className="grid gap-4 sm:grid-cols-2">
              <TextInput
                id="cust-fullName"
                label="Full Name"
                value={form.fullName || ''}
                onChange={(e) => setForm({ ...form, fullName: e.target.value })}
                error={fieldErrors.fullName}
                required
              />
              <TextInput
                id="cust-email"
                type="email"
                label="Email Address"
                value={form.email || ''}
                onChange={(e) => setForm({ ...form, email: e.target.value })}
                error={fieldErrors.email}
                required
              />
              <TextInput
                id="cust-phone"
                label="Phone Number (E.164)"
                placeholder="+919845012345"
                value={form.phoneE164 || ''}
                onChange={(e) => setForm({ ...form, phoneE164: e.target.value })}
                error={fieldErrors.phoneE164}
                required
              />
              <TextInput
                id="cust-city"
                label="Default Operating City"
                value={form.defaultCity || ''}
                onChange={(e) => setForm({ ...form, defaultCity: e.target.value })}
                error={fieldErrors.defaultCity}
                required
              />
              <TextInput
                id="cust-company"
                label="Company / Business Name"
                placeholder="Optional for individual shippers"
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
          <dl className="mt-6 grid gap-5 sm:grid-cols-2">
            {[
              { label: 'Phone Number', value: profile?.phoneE164 || '—' },
              { label: 'Default City', value: profile?.defaultCity || 'Bengaluru' },
              { label: 'Company Name', value: profile?.companyName || 'Individual Account' },
              { label: 'GSTIN', value: profile?.gstNumber || 'Not configured' },
              { label: 'Billing Address', value: profile?.billingAddress || 'Not provided', full: true },
            ].map((item) => (
              <div key={item.label} className={item.full ? 'sm:col-span-2' : ''}>
                <dt className="text-xs font-medium uppercase tracking-wide text-slate-500">{item.label}</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{item.value}</dd>
              </div>
            ))}
          </dl>
        )}
      </div>
    </div>
  );
}
