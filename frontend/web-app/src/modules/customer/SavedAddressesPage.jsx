import { useEffect, useState } from 'react';
import { CheckCircle2, Edit3, MapPin, Plus, Trash2, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { ConfirmDialog } from '@/components/common/ConfirmDialog';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { TextInput } from '@/components/forms/TextInput';
import { GoogleMapRoutePicker } from '@/components/maps/GoogleMapRoutePicker';
import { customerService } from '@/services/api/customerService';
import { useAuth } from '@/hooks/useAuth';

const EMPTY_FORM = {
  label: '',
  addressLine: '',
  landmark: '',
  city: 'Bengaluru',
  state: 'Karnataka',
  postalCode: '',
  contactName: '',
  contactPhone: '',
  latitude: '',
  longitude: '',
  googlePlaceId: '',
  isDefault: false,
};

export function SavedAddressesPage() {
  const { isCustomerPreview } = useAuth();
  const [addresses, setAddresses] = useState([]);
  const [isDemo, setIsDemo] = useState(false);
  const [isPreview, setIsPreview] = useState(false);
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
      setIsPreview(Boolean(res.isPreview));
    } catch (err) {
      setError(
        err?.response?.data?.message || err.message || 'Unable to load saved addresses.'
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadAddresses();
  }, []);

  const validate = () => {
    const errors = {};
    const label = form.label.trim();
    if (!label) {
      errors.label = 'Address label is required (e.g. Warehouse, Office).';
    } else if (label.length > 60) {
      errors.label = 'Label must not exceed 60 characters.';
    }

    if (!form.addressLine.trim()) {
      errors.addressLine = 'Street address is required.';
    } else if (form.addressLine.trim().length > 500) {
      errors.addressLine = 'Address line must not exceed 500 characters.';
    }

    if (!form.city.trim()) {
      errors.city = 'City is required.';
    } else if (form.city.trim().length > 80) {
      errors.city = 'City must not exceed 80 characters.';
    }

    if (form.state.trim().length > 80) {
      errors.state = 'State must not exceed 80 characters.';
    }

    const postal = form.postalCode.trim();
    if (postal && !/^\d{6}$/.test(postal)) {
      errors.postalCode = 'Postal code must be exactly 6 digits.';
    }

    const phone = form.contactPhone.trim();
    if (phone && !/^\+?[1-9]\d{9,14}$/.test(phone)) {
      errors.contactPhone = 'Enter a valid E.164 or 10-digit phone number.';
    }

    const latStr = String(form.latitude ?? '').trim();
    if (!latStr) {
      errors.latitude = 'Latitude is required (-90 to 90).';
    } else {
      const lat = Number(latStr);
      if (Number.isNaN(lat) || lat < -90 || lat > 90) {
        errors.latitude = 'Latitude must be between -90 and 90.';
      }
    }

    const lngStr = String(form.longitude ?? '').trim();
    if (!lngStr) {
      errors.longitude = 'Longitude is required (-180 to 180).';
    } else {
      const lng = Number(lngStr);
      if (Number.isNaN(lng) || lng < -180 || lng > 180) {
        errors.longitude = 'Longitude must be between -180 and 180.';
      }
    }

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
    setForm({
      label: addr.label || '',
      addressLine: addr.addressLine || '',
      landmark: addr.landmark || '',
      city: addr.city || 'Bengaluru',
      state: addr.state || 'Karnataka',
      postalCode: addr.postalCode || '',
      contactName: addr.contactName || '',
      contactPhone: addr.contactPhone || '',
      latitude: addr.latitude ?? '',
      longitude: addr.longitude ?? '',
      googlePlaceId: addr.googlePlaceId || '',
      isDefault: Boolean(addr.isDefault),
    });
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
      const payload = {
        ...form,
        label: form.label.trim(),
        addressLine: form.addressLine.trim(),
        landmark: form.landmark.trim(),
        city: form.city.trim(),
        state: form.state.trim() || 'Karnataka',
        postalCode: form.postalCode.trim(),
        contactName: form.contactName.trim(),
        contactPhone: form.contactPhone.trim(),
        latitude: Number(form.latitude),
        longitude: Number(form.longitude),
        googlePlaceId: form.googlePlaceId.trim(),
      };

      if (editingId) {
        await customerService.updateAddress(editingId, payload);
        setSuccessMsg('Address updated successfully.');
      } else {
        await customerService.createAddress(payload);
        setSuccessMsg('New address added successfully.');
      }
      setShowForm(false);
      setEditingId(null);
      await loadAddresses();
    } catch (err) {
      setError(
        err?.response?.data?.message || err.message || 'Failed to save address.'
      );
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
      setError(
        err?.response?.data?.message || err.message || 'Failed to delete address.'
      );
    } finally {
      setDeleting(false);
    }
  };

  if (loading) return <LoadingState label="Loading saved addresses…" />;

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      {isDemo && !isPreview && <DemoDataBanner endpoint="/api/v1/customers/me/addresses" />}

      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-display text-xl font-bold text-slate-900">Saved Addresses</h2>
          <p className="mt-1 text-sm text-slate-500">
            Store frequent pickup and drop locations across Bengaluru for faster booking.
          </p>
        </div>

        {!showForm && (
          <Button
            size="sm"
            onClick={openAddForm}
            disabled={isCustomerPreview}
            title={isCustomerPreview ? 'Disabled in Development Preview Mode' : undefined}
          >
            <Plus className="h-4 w-4" />
            Add Address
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

      {showForm && (
        <form
          onSubmit={handleSubmit}
          noValidate
          className="rounded-2xl border border-brand-200 bg-white p-6 shadow-sm"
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
              maxLength={60}
              value={form.label}
              onChange={(e) => setForm({ ...form, label: e.target.value })}
              error={fieldErrors.label}
              required
            />
            <TextInput
              id="addr-postal"
              label="Postal Code (Optional)"
              placeholder="560038"
              maxLength={6}
              value={form.postalCode}
              onChange={(e) => setForm({ ...form, postalCode: e.target.value })}
              error={fieldErrors.postalCode}
            />
            <div className="sm:col-span-2">
              <TextInput
                id="addr-line"
                label="Street Address / Building"
                placeholder="Building, street, industrial area"
                maxLength={500}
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
              maxLength={200}
              value={form.landmark}
              onChange={(e) => setForm({ ...form, landmark: e.target.value })}
            />
            <TextInput
              id="addr-city"
              label="City"
              maxLength={80}
              value={form.city}
              onChange={(e) => setForm({ ...form, city: e.target.value })}
              error={fieldErrors.city}
              required
            />
            <TextInput
              id="addr-state"
              label="State"
              maxLength={80}
              value={form.state}
              onChange={(e) => setForm({ ...form, state: e.target.value })}
              error={fieldErrors.state}
            />
            <TextInput
              id="addr-contact"
              label="Contact Person (Optional)"
              placeholder="Full name"
              maxLength={150}
              value={form.contactName}
              onChange={(e) => setForm({ ...form, contactName: e.target.value })}
            />
            <TextInput
              id="addr-phone"
              label="Contact Phone (Optional)"
              placeholder="+919845012345"
              value={form.contactPhone}
              onChange={(e) => setForm({ ...form, contactPhone: e.target.value })}
              error={fieldErrors.contactPhone}
            />
            <TextInput
              id="addr-lat"
              type="number"
              step="any"
              label="Latitude (-90 to 90)"
              placeholder="12.978369"
              value={form.latitude}
              onChange={(e) => setForm({ ...form, latitude: e.target.value })}
              error={fieldErrors.latitude}
              required
            />
            <TextInput
              id="addr-lng"
              type="number"
              step="any"
              label="Longitude (-180 to 180)"
              placeholder="77.640836"
              value={form.longitude}
              onChange={(e) => setForm({ ...form, longitude: e.target.value })}
              error={fieldErrors.longitude}
              required
            />
          </div>

          <div className="mt-4">
            <p className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
              Search or pin location on Google Maps
            </p>
            <GoogleMapRoutePicker
              activePinMode="pickup"
              pickup={
                form.latitude !== '' && form.longitude !== ''
                  ? {
                      addressLine: form.addressLine,
                      latitude: Number(form.latitude),
                      longitude: Number(form.longitude),
                      googlePlaceId: form.googlePlaceId,
                    }
                  : null
              }
              onSelectPickup={(loc) => {
                setForm((prev) => ({
                  ...prev,
                  addressLine: loc.addressLine || prev.addressLine,
                  latitude: loc.latitude != null ? String(loc.latitude) : prev.latitude,
                  longitude: loc.longitude != null ? String(loc.longitude) : prev.longitude,
                  googlePlaceId: loc.googlePlaceId || prev.googlePlaceId,
                }));
              }}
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
              className="flex flex-col justify-between rounded-2xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-brand-200 hover:shadow-md"
            >
              <div>
                <div className="flex items-start justify-between gap-2">
                  <div className="flex items-center gap-2.5">
                    <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-brand-50 text-brand-600">
                      <MapPin className="h-4 w-4" />
                    </span>
                    <h3 className="font-display text-base font-bold text-slate-900">{addr.label}</h3>
                  </div>
                  {addr.isDefault && <StatusBadge tone="info">Default</StatusBadge>}
                </div>

                <p className="mt-2 text-sm text-slate-700">{addr.addressLine}</p>
                {addr.landmark && <p className="text-xs text-slate-500">Landmark: {addr.landmark}</p>}
                <p className="mt-1 text-xs font-medium text-slate-600">
                  {addr.city}, {addr.state || 'Karnataka'}
                  {addr.postalCode ? ` — ${addr.postalCode}` : ''}
                </p>
                {addr.latitude != null && addr.longitude != null && (
                  <p className="mt-1 font-mono text-[11px] text-slate-400">
                    {addr.latitude}, {addr.longitude}
                  </p>
                )}
                {(addr.contactName || addr.contactPhone) && (
                  <p className="mt-2 text-xs text-slate-500">
                    Contact: {addr.contactName || '—'}
                    {addr.contactPhone ? ` (${addr.contactPhone})` : ''}
                  </p>
                )}
              </div>

              <div className="mt-4 flex justify-end gap-2 border-t border-slate-100 pt-3">
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => openEditForm(addr)}
                  disabled={isCustomerPreview}
                  title={isCustomerPreview ? 'Disabled in Development Preview Mode' : undefined}
                >
                  <Edit3 className="h-3.5 w-3.5" />
                  Edit
                </Button>
                <Button
                  variant="ghost"
                  size="sm"
                  onClick={() => setDeleteTarget(addr)}
                  disabled={isCustomerPreview}
                  title={isCustomerPreview ? 'Disabled in Development Preview Mode' : undefined}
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
