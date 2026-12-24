import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, Edit3, FileText, Save, ShieldCheck, Truck, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { SelectInput } from '@/components/forms/SelectInput';
import { TextInput } from '@/components/forms/TextInput';
import { vehicleService } from '@/services/api/vehicleService';
import { COMPLIANCE_STATUS, VEHICLE_CATEGORIES } from '@/constants/appConstants';

const COMPLIANCE_TONE = {
  [COMPLIANCE_STATUS.COMPLIANT]: 'success',
  [COMPLIANCE_STATUS.EXPIRING_SOON]: 'warning',
  [COMPLIANCE_STATUS.NON_COMPLIANT]: 'danger',
  [COMPLIANCE_STATUS.PENDING_REVIEW]: 'info',
};

export function VehicleDetailsPage({ backPath = '/driver/vehicle' }) {
  const { id } = useParams();
  const [vehicle, setVehicle] = useState(null);
  const [form, setForm] = useState(null);
  const [isDemo, setIsDemo] = useState(false);
  const [loading, setLoading] = useState(true);
  const [isEditing, setIsEditing] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [successMsg, setSuccessMsg] = useState('');

  const loadVehicle = async () => {
    setLoading(true);
    setError('');
    try {
      const res = await vehicleService.getVehicleById(id);
      setVehicle(res.data);
      setForm(res.data);
      setIsDemo(res.isDemo);
    } catch (err) {
      setError(err.message || 'Unable to load vehicle details.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadVehicle();
  }, [id]);

  const validate = () => {
    const errors = {};
    if (!form.registrationNumber?.trim()) errors.registrationNumber = 'Registration number is required.';
    if (!form.makeModel?.trim()) errors.makeModel = 'Make & model is required.';
    if (!form.payloadCapacityKg || Number(form.payloadCapacityKg) <= 0) {
      errors.payloadCapacityKg = 'Valid payload capacity is required.';
    }
    if (!form.rcNumber?.trim()) errors.rcNumber = 'RC number is required.';
    if (!form.insuranceProvider?.trim()) errors.insuranceProvider = 'Insurance provider is required.';
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSave = async (event) => {
    event.preventDefault();
    setError('');
    setSuccessMsg('');
    if (!validate()) return;

    setSaving(true);
    try {
      const res = await vehicleService.updateVehicle(id, {
        ...form,
        registrationNumber: form.registrationNumber.trim().toUpperCase(),
        payloadCapacityKg: Number(form.payloadCapacityKg),
      });
      setVehicle(res.data);
      setForm(res.data);
      setIsDemo(res.isDemo);
      setIsEditing(false);
      setSuccessMsg('Vehicle information updated successfully.');
    } catch (err) {
      setError(err.message || 'Failed to update vehicle.');
    } finally {
      setSaving(false);
    }
  };

  if (loading) return <LoadingState label="Loading vehicle details…" />;

  if (!vehicle) {
    return (
      <EmptyState
        icon={Truck}
        title="Vehicle not found"
        description="The requested vehicle record could not be located."
        action={
          <Link to={backPath}>
            <Button size="sm" variant="outline">
              <ArrowLeft className="h-4 w-4" />
              Back to Vehicles
            </Button>
          </Link>
        }
      />
    );
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      {isDemo && <DemoDataBanner endpoint={`GET / PUT /api/v1/vehicles/${id}`} />}

      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <Link
            to={backPath}
            className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-slate-200 bg-white text-slate-600 hover:bg-slate-50"
            aria-label="Back to vehicle list"
          >
            <ArrowLeft className="h-4 w-4" />
          </Link>
          <div>
            <div className="flex flex-wrap items-center gap-2.5">
              <h2 className="font-mono text-xl font-bold text-brand-900">
                {vehicle.registrationNumber}
              </h2>
              <StatusBadge tone={COMPLIANCE_TONE[vehicle.complianceStatus] || 'neutral'}>
                <ShieldCheck className="h-3.5 w-3.5" />
                {vehicle.complianceStatus.replace(/_/g, ' ')}
              </StatusBadge>
            </div>
            <p className="text-sm text-slate-500">
              {vehicle.makeModel} · {vehicle.category.replace(/_/g, ' ')}
            </p>
          </div>
        </div>

        {!isEditing && (
          <Button size="sm" onClick={() => setIsEditing(true)}>
            <Edit3 className="h-4 w-4" />
            Edit Vehicle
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

      {isEditing ? (
        <form onSubmit={handleSave} noValidate className="rounded-xl border border-slate-200 bg-white p-6 space-y-5">
          <h3 className="font-display text-base font-bold text-slate-900">Edit Vehicle &amp; Compliance Info</h3>
          <div className="grid gap-4 sm:grid-cols-2">
            <TextInput
              id="edit-reg"
              label="Registration Number"
              value={form.registrationNumber}
              onChange={(e) => setForm({ ...form, registrationNumber: e.target.value.toUpperCase() })}
              error={fieldErrors.registrationNumber}
              required
            />
            <SelectInput
              id="edit-cat"
              label="Vehicle Type"
              value={form.category}
              options={VEHICLE_CATEGORIES.map((c) => ({ value: c.value, label: c.label }))}
              onChange={(e) => setForm({ ...form, category: e.target.value })}
            />
            <TextInput
              id="edit-model"
              label="Make & Model"
              value={form.makeModel}
              onChange={(e) => setForm({ ...form, makeModel: e.target.value })}
              error={fieldErrors.makeModel}
              required
            />
            <TextInput
              id="edit-cap"
              type="number"
              label="Payload Capacity (kg)"
              value={form.payloadCapacityKg}
              onChange={(e) => setForm({ ...form, payloadCapacityKg: e.target.value })}
              error={fieldErrors.payloadCapacityKg}
              required
            />
            <TextInput
              id="edit-rc"
              label="RC Number"
              value={form.rcNumber}
              onChange={(e) => setForm({ ...form, rcNumber: e.target.value.toUpperCase() })}
              error={fieldErrors.rcNumber}
              required
            />
            <TextInput
              id="edit-rc-exp"
              type="date"
              label="RC Expiry Date"
              value={form.rcExpiryDate || ''}
              onChange={(e) => setForm({ ...form, rcExpiryDate: e.target.value })}
            />
            <TextInput
              id="edit-ins"
              label="Insurance Provider"
              value={form.insuranceProvider}
              onChange={(e) => setForm({ ...form, insuranceProvider: e.target.value })}
              error={fieldErrors.insuranceProvider}
              required
            />
            <TextInput
              id="edit-ins-exp"
              type="date"
              label="Insurance Expiry Date"
              value={form.insuranceExpiryDate || ''}
              onChange={(e) => setForm({ ...form, insuranceExpiryDate: e.target.value })}
            />
            <TextInput
              id="edit-fit-exp"
              type="date"
              label="Fitness Certificate Expiry"
              value={form.fitnessExpiryDate || ''}
              onChange={(e) => setForm({ ...form, fitnessExpiryDate: e.target.value })}
            />
            <TextInput
              id="edit-permit"
              label="Permit Type"
              value={form.permitType || ''}
              onChange={(e) => setForm({ ...form, permitType: e.target.value })}
            />
          </div>

          <div className="flex justify-end gap-2.5 border-t border-slate-100 pt-4">
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => {
                setForm(vehicle);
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
              {saving ? 'Saving…' : 'Save Vehicle'}
            </Button>
          </div>
        </form>
      ) : (
        <div className="grid gap-6 md:grid-cols-2">
          <section className="rounded-xl border border-slate-200 bg-white p-6">
            <h3 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
              <Truck className="h-5 w-5 text-brand-600" />
              Vehicle Specifications
            </h3>
            <dl className="mt-4 space-y-3 text-sm">
              {[
                { label: 'Registration Number', value: vehicle.registrationNumber },
                { label: 'Vehicle Type', value: vehicle.category.replace(/_/g, ' ') },
                { label: 'Make & Model', value: vehicle.makeModel },
                { label: 'Payload Capacity', value: `${vehicle.payloadCapacityKg} kg` },
                { label: 'Registered Owner', value: vehicle.ownerName || '—' },
                { label: 'Operating City', value: vehicle.city || 'Bengaluru' },
              ].map((item) => (
                <div key={item.label} className="flex justify-between gap-4 border-b border-slate-100 pb-2">
                  <dt className="text-slate-500">{item.label}</dt>
                  <dd className="font-medium text-slate-900">{item.value}</dd>
                </div>
              ))}
            </dl>
          </section>

          <section className="rounded-xl border border-slate-200 bg-white p-6">
            <h3 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
              <FileText className="h-5 w-5 text-brand-600" />
              Document &amp; Compliance Info
            </h3>
            <dl className="mt-4 space-y-3 text-sm">
              {[
                { label: 'RC Number', value: vehicle.rcNumber || '—' },
                { label: 'RC Valid Until', value: vehicle.rcExpiryDate || '—' },
                { label: 'Insurance Provider', value: vehicle.insuranceProvider || '—' },
                { label: 'Insurance Expiry', value: vehicle.insuranceExpiryDate || '—' },
                { label: 'Fitness Expiry', value: vehicle.fitnessExpiryDate || '—' },
                { label: 'Permit Type', value: vehicle.permitType || '—' },
              ].map((item) => (
                <div key={item.label} className="flex justify-between gap-4 border-b border-slate-100 pb-2">
                  <dt className="text-slate-500">{item.label}</dt>
                  <dd className="font-medium text-slate-900">{item.value}</dd>
                </div>
              ))}
            </dl>
          </section>
        </div>
      )}
    </div>
  );
}
