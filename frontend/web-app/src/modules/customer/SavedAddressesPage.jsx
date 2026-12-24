import { useEffect, useState } from 'react';
import { CheckCircle2, Edit3, MapPin, Plus, Trash2, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { ConfirmDialog } from '@/components/common/ConfirmDialog';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { TextInput } from '@/components/forms/TextInput';
import { customerService } from '@/services/api/customerService';

const EMPTY_FORM = {
  label: '',
  contactName: '',
  contactPhone: '',
  addressLine: '',
  landmark: '',
  city: 'Bengaluru',
  pincode: '',
  isDefault: false,
};

export function SavedAddressesPage() {
  const [addresses, setAddresses] = useState([]);
  const [isDemo, setIsDemo] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  const [showForm, setShowForm] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [fieldErrors, setFieldErrors] = useState({});
  const [saving, setSaving] = useState(false);

  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);

  const loadAddresses = async () => {
    setLoading(true);
    setError('');
    try {
      const res = await customerService.getSavedAddresses();
      setAddresses(res.data || []);
      setIsDemo(res.isDemo);
    } catch (err) {
      setError(err.message || 'Unable to load saved addresses.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadAddresses();
  }, []);

  const validate = () => {
    const errors = {};
    if (!form.label.trim()) errors.label = 'Address label is required (e.g. Warehouse, Office).';
    if (!form.contactName.trim()) errors.contactName = 'Contact name is required.';
    if (!form.contactPhone.trim() || !/^\+?[1-9]\d{9,14}$/.test(form.contactPhone.trim())) {
      errors.contactPhone = 'Valid phone number is required.';
    }
    if (!form.addressLine.trim()) errors.addressLine = 'Street address is required.';
    if (!form.city.trim()) errors.city = 'City is required.';
    if (!/^\d{6}$/.test(form.pincode.trim())) errors.pincode = 'Enter a valid 6-digit PIN code.';
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const openAddForm = () => {
    setEditingId(null);
    setForm(EMPTY_FORM);
    setFieldErrors({});
    setShowForm(true);
  };

  const openEditForm = (addr) => {
    setEditingId(addr.id);
    setForm({ ...addr });
    setFieldErrors({});
    setShowForm(true);
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError('');
    setSuccessMsg('');
    if (!validate()) return;

    setSaving(true);
    try {
      if (editingId) {
        await customerService.updateAddress(editingId, form);
        setSuccessMsg('Address updated successfully.');
      } else {
        await customerService.createAddress(form);
        setSuccessMsg('New address added successfully.');
      }
      setShowForm(false);
      setEditingId(null);
      await loadAddresses();
    } catch (err) {
      setError(err.message || 'Failed to save address.');
    } finally {
      setSaving(false);
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    setError('');
    setSuccessMsg('');
    try {
      await customerService.deleteAddress(deleteTarget.id);
      setDeleteTarget(null);
      setSuccessMsg(`Deleted "${deleteTarget.label}".`);
      await loadAddresses();
    } catch (err) {
      setError(err.message || 'Failed to delete address.');
    } finally {
      setDeleting(false);
    }
  };

  if (loading) return <LoadingState label="Loading saved addresses…" />;

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      {isDemo && <DemoDataBanner endpoint="/api/v1/customers/me/addresses" />}

      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-display text-xl font-bold text-slate-900">Saved Addresses</h2>
          <p className="mt-1 text-sm text-slate-500">
            Store frequent pickup and drop locations across Bengaluru for faster booking.
          </p>
        </div>

        {!showForm && (
          <Button size="sm" onClick={openAddForm}>
            <Plus className="h-4 w-4" />
            Add Address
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

      {showForm && (
        <form
          onSubmit={handleSubmit}
          noValidate
          className="rounded-xl border border-brand-200 bg-white p-6 shadow-sm"
        >
          <div className="flex items-center justify-between border-b border-slate-100 pb-4">
            <h3 className="font-display text-base font-bold text-slate-900">
              {editingId ? 'Edit Saved Address' : 'Add New Address'}
            </h3>
            <button
              type="button"
              onClick={() => setShowForm(false)}
              aria-label="Close address form"
              className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          <div className="mt-5 grid gap-4 sm:grid-cols-2">
            <TextInput
              id="addr-label"
              label="Location Label"
              placeholder="e.g. Indiranagar Warehouse"
              value={form.label}
              onChange={(e) => setForm({ ...form, label: e.target.value })}
              error={fieldErrors.label}
              required
            />
            <TextInput
              id="addr-contact"
              label="Contact Person"
              placeholder="Full name"
              value={form.contactName}
              onChange={(e) => setForm({ ...form, contactName: e.target.value })}
              error={fieldErrors.contactName}
              required
            />
            <TextInput
              id="addr-phone"
              label="Contact Phone"
              placeholder="+919845012345"
              value={form.contactPhone}
              onChange={(e) => setForm({ ...form, contactPhone: e.target.value })}
              error={fieldErrors.contactPhone}
              required
            />
            <TextInput
              id="addr-pincode"
              label="PIN Code"
              placeholder="560038"
              maxLength={6}
              value={form.pincode}
              onChange={(e) => setForm({ ...form, pincode: e.target.value })}
              error={fieldErrors.pincode}
              required
            />
            <div className="sm:col-span-2">
              <TextInput
                id="addr-line"
                label="Street Address / Building"
                placeholder="Building, street, industrial area"
                value={form.addressLine}
                onChange={(e) => setForm({ ...form, addressLine: e.target.value })}
                error={fieldErrors.addressLine}
                required
              />
            </div>
            <TextInput
              id="addr-landmark"
              label="Landmark (Optional)"
              placeholder="Near metro station / gate"
              value={form.landmark}
              onChange={(e) => setForm({ ...form, landmark: e.target.value })}
            />
            <TextInput
              id="addr-city"
              label="City"
              value={form.city}
              onChange={(e) => setForm({ ...form, city: e.target.value })}
              error={fieldErrors.city}
              required
            />
          </div>

          <label className="mt-4 inline-flex cursor-pointer items-center gap-2 text-sm text-slate-700">
            <input
              type="checkbox"
              checked={form.isDefault}
              onChange={(e) => setForm({ ...form, isDefault: e.target.checked })}
              className="h-4 w-4 rounded border-slate-300 text-brand-600 focus:ring-brand-500"
            />
            Set as default pickup/billing location
          </label>

          <div className="mt-5 flex justify-end gap-2.5 border-t border-slate-100 pt-4">
            <Button type="button" variant="outline" size="sm" onClick={() => setShowForm(false)} disabled={saving}>
              Cancel
            </Button>
            <Button type="submit" size="sm" disabled={saving}>
              {saving ? 'Saving…' : editingId ? 'Update Address' : 'Save Address'}
            </Button>
          </div>
        </form>
      )}

      {addresses.length === 0 ? (
        <EmptyState
          icon={MapPin}
          title="No saved addresses"
          description="Save your warehouse, office, or store locations to pre-fill pickup and drop details."
          action={
            <Button size="sm" onClick={openAddForm}>
              <Plus className="h-4 w-4" />
              Add First Address
            </Button>
          }
        />
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {addresses.map((addr) => (
            <article
              key={addr.id}
              className="flex flex-col justify-between rounded-xl border border-slate-200 bg-white p-5"
            >
              <div>
                <div className="flex items-start justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <MapPin className="h-4 w-4 shrink-0 text-brand-600" />
                    <h3 className="font-display text-base font-bold text-slate-900">{addr.label}</h3>
                  </div>
                  {addr.isDefault && <StatusBadge tone="info">Default</StatusBadge>}
                </div>

                <p className="mt-2 text-sm text-slate-700">{addr.addressLine}</p>
                {addr.landmark && <p className="text-xs text-slate-500">Landmark: {addr.landmark}</p>}
                <p className="mt-1 text-xs font-medium text-slate-600">
                  {addr.city} — {addr.pincode}
                </p>
                <p className="mt-2 text-xs text-slate-500">
                  Contact: {addr.contactName} ({addr.contactPhone})
                </p>
              </div>

              <div className="mt-4 flex justify-end gap-2 border-t border-slate-100 pt-3">
                <Button variant="outline" size="sm" onClick={() => openEditForm(addr)}>
                  <Edit3 className="h-3.5 w-3.5" />
                  Edit
                </Button>
                <Button
                  variant="ghost"
                  size="sm"
                  onClick={() => setDeleteTarget(addr)}
                  className="text-rose-600 hover:bg-rose-50 hover:text-rose-700"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                  Delete
                </Button>
              </div>
            </article>
          ))}
        </div>
      )}

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Delete saved address?"
        description={
          deleteTarget
            ? `Are you sure you want to remove "${deleteTarget.label}"? This action cannot be undone.`
            : ''
        }
        confirmLabel="Delete Address"
        loading={deleting}
        onConfirm={handleConfirmDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
