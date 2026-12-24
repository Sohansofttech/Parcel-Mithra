import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { CheckCircle2, Eye, Plus, Search, ShieldCheck, Truck, X } from 'lucide-react';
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

const EMPTY_VEHICLE_FORM = {
  registrationNumber: '',
  category: VEHICLE_CATEGORIES[2].value,
  makeModel: '',
  payloadCapacityKg: '750',
  city: 'Bengaluru',
  ownerName: '',
  rcNumber: '',
  rcExpiryDate: '',
  insuranceProvider: '',
  insuranceExpiryDate: '',
  fitnessExpiryDate: '',
  permitType: 'Karnataka State Goods Permit',
};

export function VehicleManagementPage({
  basePath = '/driver/vehicle',
  title = 'Vehicle & Fleet Management',
  subtitle = 'Register vehicles, inspect compliance status, and manage RC/insurance documentation.',
}) {
  const [vehicles, setVehicles] = useState([]);
  const [isDemo, setIsDemo] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');

  const [showRegister, setShowRegister] = useState(false);
  const [form, setForm] = useState(EMPTY_VEHICLE_FORM);
  const [fieldErrors, setFieldErrors] = useState({});
  const [saving, setSaving] = useState(false);

  const loadVehicles = async () => {
    setLoading(true);
    setError('');
    try {
      const res = await vehicleService.getVehicles();
      setVehicles(res.data || []);
      setIsDemo(res.isDemo);
    } catch (err) {
      setError(err.message || 'Unable to load vehicles.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadVehicles();
  }, []);

  const filteredVehicles = useMemo(() => {
    return vehicles.filter((v) => {
      const matchesStatus = statusFilter === 'ALL' || v.complianceStatus === statusFilter;
      const q = search.trim().toLowerCase();
      const matchesQuery =
        !q ||
        v.registrationNumber?.toLowerCase().includes(q) ||
        v.makeModel?.toLowerCase().includes(q) ||
        v.ownerName?.toLowerCase().includes(q);
      return matchesStatus && matchesQuery;
    });
  }, [vehicles, search, statusFilter]);

  const validate = () => {
    const errors = {};
    if (!form.registrationNumber.trim()) {
      errors.registrationNumber = 'Registration number is required (e.g. KA-01-AB-1234).';
    }
    if (!form.makeModel.trim()) errors.makeModel = 'Make and model is required.';
    if (!form.payloadCapacityKg || Number(form.payloadCapacityKg) <= 0) {
      errors.payloadCapacityKg = 'Enter a valid payload capacity in kg.';
    }
    if (!form.rcNumber.trim()) errors.rcNumber = 'RC number is required.';
    if (!form.rcExpiryDate) errors.rcExpiryDate = 'RC expiry date is required.';
    if (!form.insuranceProvider.trim()) errors.insuranceProvider = 'Insurance provider is required.';
    if (!form.insuranceExpiryDate) errors.insuranceExpiryDate = 'Insurance expiry date is required.';
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleRegister = async (event) => {
    event.preventDefault();
    setError('');
    setSuccessMsg('');
    if (!validate()) return;

    setSaving(true);
    try {
      const res = await vehicleService.registerVehicle({
        ...form,
        registrationNumber: form.registrationNumber.trim().toUpperCase(),
        payloadCapacityKg: Number(form.payloadCapacityKg),
      });
      setShowRegister(false);
      setForm(EMPTY_VEHICLE_FORM);
      setSuccessMsg(`Vehicle ${res.data.registrationNumber} registered and queued for compliance review.`);
      await loadVehicles();
    } catch (err) {
      setError(err.message || 'Failed to register vehicle.');
    } finally {
      setSaving(false);
    }
  };

  if (loading) return <LoadingState label="Loading vehicles & fleet…" />;

  return (
    <div className="mx-auto max-w-6xl space-y-6">
      {isDemo && <DemoDataBanner endpoint="GET / POST /api/v1/vehicles" />}

      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-display text-xl font-bold text-slate-900">{title}</h2>
          <p className="mt-1 text-sm text-slate-500">{subtitle}</p>
        </div>
        {!showRegister && (
          <Button size="sm" onClick={() => setShowRegister(true)}>
            <Plus className="h-4 w-4" />
            Register Vehicle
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

      {showRegister && (
        <form
          onSubmit={handleRegister}
          noValidate
          className="rounded-xl border border-brand-200 bg-white p-6 shadow-sm"
        >
          <div className="flex items-center justify-between border-b border-slate-100 pb-4">
            <h3 className="font-display text-base font-bold text-slate-900">Register New Vehicle</h3>
            <button
              type="button"
              onClick={() => setShowRegister(false)}
              aria-label="Close register vehicle form"
              className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          <div className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            <TextInput
              id="veh-reg"
              label="Registration Number"
              placeholder="KA-01-AB-4821"
              value={form.registrationNumber}
              onChange={(e) => setForm({ ...form, registrationNumber: e.target.value.toUpperCase() })}
              error={fieldErrors.registrationNumber}
              required
            />
            <SelectInput
              id="veh-cat"
              label="Vehicle Type"
              value={form.category}
              options={VEHICLE_CATEGORIES.map((c) => ({ value: c.value, label: c.label }))}
              onChange={(e) => {
                const selected = VEHICLE_CATEGORIES.find((c) => c.value === e.target.value);
                setForm({
                  ...form,
                  category: e.target.value,
                  payloadCapacityKg: selected ? String(selected.maxKg) : form.payloadCapacityKg,
                });
              }}
            />
            <TextInput
              id="veh-model"
              label="Make & Model"
              placeholder="Tata Ace Gold"
              value={form.makeModel}
              onChange={(e) => setForm({ ...form, makeModel: e.target.value })}
              error={fieldErrors.makeModel}
              required
            />
            <TextInput
              id="veh-cap"
              type="number"
              label="Payload Capacity (kg)"
              value={form.payloadCapacityKg}
              onChange={(e) => setForm({ ...form, payloadCapacityKg: e.target.value })}
              error={fieldErrors.payloadCapacityKg}
              required
            />
            <TextInput
              id="veh-owner"
              label="Registered Owner Name"
              placeholder="Mahesh Gowda"
              value={form.ownerName}
              onChange={(e) => setForm({ ...form, ownerName: e.target.value })}
            />
            <TextInput
              id="veh-city"
              label="Operating City"
              value={form.city}
              onChange={(e) => setForm({ ...form, city: e.target.value })}
            />
            <TextInput
              id="veh-rc"
              label="RC Number"
              placeholder="RC-KA01-2022-88412"
              value={form.rcNumber}
              onChange={(e) => setForm({ ...form, rcNumber: e.target.value.toUpperCase() })}
              error={fieldErrors.rcNumber}
              required
            />
            <TextInput
              id="veh-rc-exp"
              type="date"
              label="RC Valid Until"
              value={form.rcExpiryDate}
              onChange={(e) => setForm({ ...form, rcExpiryDate: e.target.value })}
              error={fieldErrors.rcExpiryDate}
              required
            />
            <TextInput
              id="veh-ins"
              label="Insurance Provider"
              placeholder="ICICI Lombard Commercial"
              value={form.insuranceProvider}
              onChange={(e) => setForm({ ...form, insuranceProvider: e.target.value })}
              error={fieldErrors.insuranceProvider}
              required
            />
            <TextInput
              id="veh-ins-exp"
              type="date"
              label="Insurance Expiry Date"
              value={form.insuranceExpiryDate}
              onChange={(e) => setForm({ ...form, insuranceExpiryDate: e.target.value })}
              error={fieldErrors.insuranceExpiryDate}
              required
            />
            <TextInput
              id="veh-fit-exp"
              type="date"
              label="Fitness Certificate Expiry"
              value={form.fitnessExpiryDate}
              onChange={(e) => setForm({ ...form, fitnessExpiryDate: e.target.value })}
            />
            <TextInput
              id="veh-permit"
              label="Permit Type"
              value={form.permitType}
              onChange={(e) => setForm({ ...form, permitType: e.target.value })}
            />
          </div>

          <div className="mt-5 flex justify-end gap-2.5 border-t border-slate-100 pt-4">
            <Button type="button" variant="outline" size="sm" onClick={() => setShowRegister(false)} disabled={saving}>
              Cancel
            </Button>
            <Button type="submit" size="sm" disabled={saving}>
              {saving ? 'Registering…' : 'Register Vehicle'}
            </Button>
          </div>
        </form>
      )}

      {/* Search & Filter Bar */}
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 bg-white p-4">
        <div className="relative flex-1 min-w-[220px]">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="search"
            aria-label="Search vehicles"
            placeholder="Search by registration number, model, or owner…"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            className="w-full rounded-lg border border-slate-300 bg-white py-2 pl-9 pr-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
          />
        </div>

        <select
          aria-label="Filter by compliance status"
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
        >
          <option value="ALL">All Compliance Statuses</option>
          <option value={COMPLIANCE_STATUS.COMPLIANT}>Compliant</option>
          <option value={COMPLIANCE_STATUS.EXPIRING_SOON}>Expiring Soon</option>
          <option value={COMPLIANCE_STATUS.PENDING_REVIEW}>Pending Review</option>
          <option value={COMPLIANCE_STATUS.NON_COMPLIANT}>Non-Compliant</option>
        </select>
      </div>

      {/* Vehicle List */}
      {filteredVehicles.length === 0 ? (
        <EmptyState
          icon={Truck}
          title="No matching vehicles"
          description="Register a commercial vehicle or adjust your search and compliance filters."
          action={
            <Button size="sm" onClick={() => setShowRegister(true)}>
              <Plus className="h-4 w-4" />
              Register Vehicle
            </Button>
          }
        />
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {filteredVehicles.map((v) => (
            <article
              key={v.id}
              className="flex flex-col justify-between rounded-xl border border-slate-200 bg-white p-5 transition hover:border-brand-200"
            >
              <div>
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <div>
                    <p className="font-mono text-base font-bold text-brand-900">{v.registrationNumber}</p>
                    <p className="text-sm font-medium text-slate-700">{v.makeModel}</p>
                  </div>
                  <StatusBadge tone={COMPLIANCE_TONE[v.complianceStatus] || 'neutral'}>
                    <ShieldCheck className="h-3 w-3" />
                    {v.complianceStatus.replace(/_/g, ' ')}
                  </StatusBadge>
                </div>

                <dl className="mt-4 grid grid-cols-2 gap-3 text-xs">
                  <div>
                    <dt className="text-slate-500">Category</dt>
                    <dd className="font-medium text-slate-900">{v.category.replace(/_/g, ' ')}</dd>
                  </div>
                  <div>
                    <dt className="text-slate-500">Payload</dt>
                    <dd className="font-medium text-slate-900">{v.payloadCapacityKg} kg</dd>
                  </div>
                  <div>
                    <dt className="text-slate-500">Insurance Expiry</dt>
                    <dd className="font-medium text-slate-900">{v.insuranceExpiryDate || '—'}</dd>
                  </div>
                  <div>
                    <dt className="text-slate-500">RC Expiry</dt>
                    <dd className="font-medium text-slate-900">{v.rcExpiryDate || '—'}</dd>
                  </div>
                </dl>
              </div>

              <div className="mt-4 flex items-center justify-between border-t border-slate-100 pt-3">
                <span className="text-xs text-slate-500">
                  {v.city || 'Bengaluru'} · {v.ownerName || 'Fleet Partner'}
                </span>
                <Link to={`${basePath}/${v.id}`}>
                  <Button variant="outline" size="sm">
                    <Eye className="h-3.5 w-3.5" />
                    View &amp; Edit
                  </Button>
                </Link>
              </div>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
