import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertTriangle, CheckCircle2, Eye, Plus, Search, ShieldCheck, Truck, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { SelectInput } from '@/components/forms/SelectInput';
import { TextInput } from '@/components/forms/TextInput';
import { vehicleService } from '@/services/api/vehicleService';
import { COMPLIANCE_STATUS } from '@/constants/appConstants';

const COMPLIANCE_TONE = {
  [COMPLIANCE_STATUS.APPROVED]: 'success',
  [COMPLIANCE_STATUS.PENDING]: 'warning',
  [COMPLIANCE_STATUS.REJECTED]: 'danger',
  [COMPLIANCE_STATUS.NOT_SUBMITTED]: 'neutral',
};

const EMPTY_VEHICLE_FORM = {
  categoryId: '',
  registrationNumber: '',
  make: '',
  model: '',
  manufactureYear: String(new Date().getFullYear()),
  payloadCapacityKg: '',
};

export function VehicleManagementPage({
  basePath = '/driver/vehicle',
  title = 'Vehicle & Fleet Management',
  subtitle = 'Register vehicles, inspect compliance status, and manage vehicle compliance documentation.',
}) {
  const [vehicles, setVehicles] = useState([]);
  const [categories, setCategories] = useState([]);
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

  const loadData = async () => {
    setLoading(true);
    setError('');
    try {
      const [vehiclesRes, categoriesRes] = await Promise.all([
        vehicleService.getVehicles(),
        vehicleService.getCategories(),
      ]);
      const cats = categoriesRes.data || [];
      setVehicles(vehiclesRes.data || []);
      setCategories(cats);
      setIsDemo(Boolean(vehiclesRes.isDemo || categoriesRes.isDemo));
      if (cats.length > 0) {
        setForm((prev) => ({
          ...prev,
          categoryId: prev.categoryId || cats[0].id,
          payloadCapacityKg: prev.payloadCapacityKg || String(cats[0].maxPayloadKg),
        }));
      }
    } catch (err) {
      setError(
        err?.response?.data?.message || err.message || 'Unable to load vehicles.'
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const categoryMap = useMemo(() => {
    const map = new Map();
    categories.forEach((c) => map.set(c.id, c));
    return map;
  }, [categories]);

  const filteredVehicles = useMemo(() => {
    return vehicles.filter((v) => {
      const matchesStatus = statusFilter === 'ALL' || v.complianceStatus === statusFilter;
      const q = search.trim().toLowerCase();
      const matchesQuery =
        !q ||
        v.registrationNumber?.toLowerCase().includes(q) ||
        v.make?.toLowerCase().includes(q) ||
        v.model?.toLowerCase().includes(q);
      return matchesStatus && matchesQuery;
    });
  }, [vehicles, search, statusFilter]);

  const selectedCategory = categoryMap.get(form.categoryId);

  const validate = () => {
    const errors = {};
    if (!form.categoryId) {
      errors.categoryId = 'Select an active vehicle category.';
    }
    const reg = form.registrationNumber.trim();
    if (!reg) {
      errors.registrationNumber = 'Registration number is required (e.g. KA-01-AB-4821).';
    } else if (reg.length > 25) {
      errors.registrationNumber = 'Registration number must not exceed 25 characters.';
    }
    if (form.make.trim().length > 80) errors.make = 'Make must not exceed 80 characters.';
    if (form.model.trim().length > 80) errors.model = 'Model must not exceed 80 characters.';

    if (form.manufactureYear !== '') {
      const year = Number(form.manufactureYear);
      if (!Number.isInteger(year) || year < 1995 || year > 2035) {
        errors.manufactureYear = 'Manufacture year must be between 1995 and 2035.';
      }
    }

    const cap = Number(form.payloadCapacityKg);
    const maxAllowed = selectedCategory
      ? Math.min(50, Number(selectedCategory.maxPayloadKg))
      : 50;
    if (!form.payloadCapacityKg || Number.isNaN(cap) || cap <= 0) {
      errors.payloadCapacityKg = 'Payload capacity must be greater than 0 kg.';
    } else if (cap > maxAllowed) {
      errors.payloadCapacityKg = `Payload capacity must not exceed ${maxAllowed} kg.`;
    }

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
      const res = await vehicleService.registerVehicle(form);
      setShowRegister(false);
      setForm({
        ...EMPTY_VEHICLE_FORM,
        categoryId: categories[0]?.id || '',
        payloadCapacityKg: categories[0] ? String(categories[0].maxPayloadKg) : '',
      });
      setSuccessMsg(`Vehicle ${res.data.registrationNumber} registered with PENDING compliance.`);
      await loadData();
    } catch (err) {
      setError(
        err?.response?.data?.message || err.message || 'Failed to register vehicle.'
      );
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
          <Button size="sm" onClick={() => setShowRegister(true)} disabled={categories.length === 0}>
            <Plus className="h-4 w-4" />
            Register Vehicle
          </Button>
        )}
      </div>

      {categories.length === 0 && (
        <div role="status" className="flex items-center gap-2.5 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs text-amber-900">
          <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600" />
          <span>
            No active vehicle categories loaded from <code className="rounded bg-amber-100 px-1 py-0.5 font-mono">GET /api/v1/vehicles/categories</code>. Sign in and connect the backend to register new vehicles.
          </span>
        </div>
      )}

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
            <SelectInput
              id="veh-cat"
              label="Vehicle Category"
              value={form.categoryId}
              options={categories.map((c) => ({
                value: c.id,
                label: `${c.displayName} (max ${c.maxPayloadKg} kg)`,
              }))}
              onChange={(e) => {
                const selected = categoryMap.get(e.target.value);
                setForm({
                  ...form,
                  categoryId: e.target.value,
                  payloadCapacityKg: selected ? String(selected.maxPayloadKg) : form.payloadCapacityKg,
                });
              }}
              error={fieldErrors.categoryId}
              required
            />
            <TextInput
              id="veh-reg"
              label="Registration Number"
              placeholder="KA-01-AB-4821"
              maxLength={25}
              value={form.registrationNumber}
              onChange={(e) => setForm({ ...form, registrationNumber: e.target.value.toUpperCase() })}
              error={fieldErrors.registrationNumber}
              required
            />
            <TextInput
              id="veh-cap"
              type="number"
              step="0.01"
              label="Payload Capacity (kg, max 50)"
              value={form.payloadCapacityKg}
              onChange={(e) => setForm({ ...form, payloadCapacityKg: e.target.value })}
              error={fieldErrors.payloadCapacityKg}
              required
            />
            <TextInput
              id="veh-make"
              label="Make"
              placeholder="Honda"
              maxLength={80}
              value={form.make}
              onChange={(e) => setForm({ ...form, make: e.target.value })}
              error={fieldErrors.make}
            />
            <TextInput
              id="veh-model"
              label="Model"
              placeholder="Activa 6G"
              maxLength={80}
              value={form.model}
              onChange={(e) => setForm({ ...form, model: e.target.value })}
              error={fieldErrors.model}
            />
            <TextInput
              id="veh-year"
              type="number"
              label="Manufacture Year (1995–2035)"
              value={form.manufactureYear}
              onChange={(e) => setForm({ ...form, manufactureYear: e.target.value })}
              error={fieldErrors.manufactureYear}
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
            placeholder="Search by registration number, make, or model…"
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
          <option value={COMPLIANCE_STATUS.APPROVED}>Approved</option>
          <option value={COMPLIANCE_STATUS.PENDING}>Pending</option>
          <option value={COMPLIANCE_STATUS.REJECTED}>Rejected</option>
          <option value={COMPLIANCE_STATUS.NOT_SUBMITTED}>Not Submitted</option>
        </select>
      </div>

      {/* Vehicle List */}
      {filteredVehicles.length === 0 ? (
        <EmptyState
          icon={Truck}
          title="No matching vehicles"
          description="Register a commercial vehicle or adjust your search and compliance filters."
          action={
            categories.length > 0 ? (
              <Button size="sm" onClick={() => setShowRegister(true)}>
                <Plus className="h-4 w-4" />
                Register Vehicle
              </Button>
            ) : null
          }
        />
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {filteredVehicles.map((v) => {
            const cat = categoryMap.get(v.categoryId);
            return (
              <article
                key={v.id}
                className="flex flex-col justify-between rounded-xl border border-slate-200 bg-white p-5 transition hover:border-brand-200"
              >
                <div>
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div>
                      <p className="font-mono text-base font-bold text-brand-900">{v.registrationNumber}</p>
                      <p className="text-sm font-medium text-slate-700">
                        {[v.make, v.model].filter(Boolean).join(' ') || 'Vehicle'}
                      </p>
                    </div>
                    <StatusBadge tone={COMPLIANCE_TONE[v.complianceStatus] || 'neutral'}>
                      <ShieldCheck className="h-3 w-3" />
                      {(v.complianceStatus || 'PENDING').replace(/_/g, ' ')}
                    </StatusBadge>
                  </div>

                  <dl className="mt-4 grid grid-cols-2 gap-3 text-xs">
                    <div>
                      <dt className="text-slate-500">Category</dt>
                      <dd className="font-medium text-slate-900">
                        {cat ? cat.displayName : v.categoryId || '—'}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Payload</dt>
                      <dd className="font-medium text-slate-900">{v.payloadCapacityKg} kg</dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Manufacture Year</dt>
                      <dd className="font-medium text-slate-900">{v.manufactureYear || '—'}</dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Availability</dt>
                      <dd className="font-medium text-slate-900">
                        {v.isAvailable ? 'Available' : 'Unavailable'}
                      </dd>
                    </div>
                  </dl>
                </div>

                <div className="mt-4 flex items-center justify-between border-t border-slate-100 pt-3">
                  <span className="text-xs text-slate-500">
                    {v.isActive ? 'Active' : 'Inactive'}
                  </span>
                  <Link to={`${basePath}/${v.id}`}>
                    <Button variant="outline" size="sm">
                      <Eye className="h-3.5 w-3.5" />
                      View &amp; Edit
                    </Button>
                  </Link>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </div>
  );
}
