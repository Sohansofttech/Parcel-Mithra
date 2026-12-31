import { useCallback, useEffect, useState } from 'react';
import { IndianRupee, Plus, RefreshCw, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { TWO_WHEELER_CATEGORIES } from '@/constants/appConstants';
import { formatCurrencyINR, formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader, ReasonModal } from './components/AdminUi';
import { useAdminToast } from './components/AdminToast';

const EMPTY_FORM = {
  categoryCode: 'MOTORCYCLE',
  baseFareInr: '49.00',
  baseDistanceKm: '2.00',
  perKmRateInr: '12.00',
  perMinWaitingInr: '2.00',
  minimumFareInr: '49.00',
  surgeMultiplierCap: '1.50',
  platformCommissionPct: '15.00',
  taxPct: '18.00',
  active: true,
  reason: '',
};

export function AdminPricingPage() {
  const toast = useAdminToast();
  const [categoryFilter, setCategoryFilter] = useState('');
  const [rules, setRules] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [formOpen, setFormOpen] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);
  const [toggleTarget, setToggleTarget] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getPricingRules({ categoryCode: categoryFilter }, signal);
      setRules(res.data || []);
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [categoryFilter]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const openCreate = () => {
    setEditingId(null);
    setForm(EMPTY_FORM);
    setFormOpen(true);
  };

  const openEdit = (rule) => {
    setEditingId(rule.id);
    setForm({
      categoryCode: rule.categoryCode,
      baseFareInr: String(rule.baseFareInr),
      baseDistanceKm: String(rule.baseDistanceKm),
      perKmRateInr: String(rule.perKmRateInr),
      perMinWaitingInr: String(rule.perMinWaitingInr),
      minimumFareInr: String(rule.minimumFareInr),
      surgeMultiplierCap: String(rule.surgeMultiplierCap),
      platformCommissionPct: String(rule.platformCommissionPct),
      taxPct: String(rule.taxPct),
      active: rule.active,
      reason: '',
    });
    setFormOpen(true);
  };

  const handleSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    const payload = {
      categoryCode: form.categoryCode,
      baseFareInr: Number(form.baseFareInr),
      baseDistanceKm: Number(form.baseDistanceKm),
      perKmRateInr: Number(form.perKmRateInr),
      perMinWaitingInr: Number(form.perMinWaitingInr),
      minimumFareInr: Number(form.minimumFareInr),
      surgeMultiplierCap: Number(form.surgeMultiplierCap),
      platformCommissionPct: Number(form.platformCommissionPct),
      taxPct: Number(form.taxPct),
      active: form.active,
      reason: form.reason.trim(),
    };
    try {
      if (editingId) {
        await adminApi.updatePricingRule(editingId, payload);
        toast.success('Pricing rule updated and audited.');
      } else {
        await adminApi.createPricingRule(payload);
        toast.success('Pricing rule created and audited.');
      }
      setFormOpen(false);
      load();
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const handleToggle = async (reason) => {
    if (!toggleTarget) return;
    setSaving(true);
    try {
      await adminApi.togglePricingRuleStatus(toggleTarget.id, { active: !toggleTarget.active, reason });
      toast.success(`Pricing rule ${!toggleTarget.active ? 'activated' : 'deactivated'}.`);
      setToggleTarget(null);
      load();
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Pricing & Fare Management"
        description="Dynamic two-wheeler fare rules (MOTORCYCLE, SCOOTER, ELECTRIC_TWO_WHEELER — max payload 50 kg). Every change is audited."
        actions={
          <div className="flex flex-wrap gap-2">
            <Button size="sm" onClick={openCreate}><Plus className="h-3.5 w-3.5" />New Rule</Button>
            <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}><RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />Refresh</Button>
          </div>
        }
      />

      <LocalDemoBanner moduleName="Pricing & Fare Management" />

      <div className="flex flex-wrap gap-2">
        <Button variant={categoryFilter === '' ? 'primary' : 'outline'} size="sm" onClick={() => setCategoryFilter('')}>All Categories</Button>
        {TWO_WHEELER_CATEGORIES.map((c) => (
          <Button key={c.code} variant={categoryFilter === c.code ? 'primary' : 'outline'} size="sm" onClick={() => setCategoryFilter(c.code)}>
            {c.label} (≤{c.maxPayloadKg}kg)
          </Button>
        ))}
      </div>

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading pricing rules…" />}
      {!loading && !error && rules.length === 0 && (
        <EmptyState icon={IndianRupee} title="No pricing rules configured" description="Create a dynamic fare rule for MOTORCYCLE, SCOOTER, or ELECTRIC_TWO_WHEELER." />
      )}

      {!loading && rules.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Category</th>
                  <th className="px-4 py-3">Base Fare</th>
                  <th className="px-4 py-3">Per KM</th>
                  <th className="px-4 py-3">Min Fare</th>
                  <th className="px-4 py-3">Wait / Min</th>
                  <th className="px-4 py-3">Commission</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Updated</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {rules.map((r) => (
                  <tr key={r.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3">
                      <p className="font-semibold text-[#0B1F4B]">{r.categoryName}</p>
                      <p className="text-[11px] text-slate-500">{r.serviceZoneName || 'All Zones'} · Max {r.maxPayloadKg} kg</p>
                    </td>
                    <td className="px-4 py-3 tabular-nums">{formatCurrencyINR(r.baseFareInr)} ({r.baseDistanceKm} km)</td>
                    <td className="px-4 py-3 tabular-nums">{formatCurrencyINR(r.perKmRateInr)}</td>
                    <td className="px-4 py-3 tabular-nums">{formatCurrencyINR(r.minimumFareInr)}</td>
                    <td className="px-4 py-3 tabular-nums">{formatCurrencyINR(r.perMinWaitingInr)}</td>
                    <td className="px-4 py-3 tabular-nums">{r.platformCommissionPct}% · Tax {r.taxPct}%</td>
                    <td className="px-4 py-3"><StatusBadge tone={r.active ? 'success' : 'neutral'}>{r.active ? 'ACTIVE' : 'INACTIVE'}</StatusBadge></td>
                    <td className="px-4 py-3 text-xs text-slate-500">{formatDateTime(r.updatedAt)}</td>
                    <td className="px-4 py-3 text-right">
                      <div className="inline-flex gap-1.5">
                        <Button variant="outline" size="sm" onClick={() => openEdit(r)}>Edit</Button>
                        <Button variant="outline" size="sm" onClick={() => setToggleTarget(r)}>
                          {r.active ? 'Disable' : 'Enable'}
                        </Button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {formOpen && (
        <div role="dialog" aria-modal="true" className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4">
          <form onSubmit={handleSave} className="w-full max-w-2xl rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between border-b border-slate-100 pb-3">
              <h3 className="font-display text-lg font-bold text-[#0B1F4B]">{editingId ? 'Update Pricing Rule' : 'Create Pricing Rule'}</h3>
              <button type="button" onClick={() => setFormOpen(false)} className="rounded p-1 text-slate-400 hover:text-slate-700"><X className="h-5 w-5" /></button>
            </div>
            <div className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3 text-xs">
              <label className="block">
                <span className="font-semibold text-slate-700">Vehicle Category</span>
                <select value={form.categoryCode} onChange={(e) => setForm({ ...form, categoryCode: e.target.value })} className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-sm">
                  {TWO_WHEELER_CATEGORIES.map((c) => <option key={c.code} value={c.code}>{c.code}</option>)}
                </select>
              </label>
              {[
                ['baseFareInr', 'Base Fare (INR)'],
                ['baseDistanceKm', 'Base Distance (km)'],
                ['perKmRateInr', 'Per KM Rate (INR)'],
                ['perMinWaitingInr', 'Waiting / Min (INR)'],
                ['minimumFareInr', 'Minimum Fare (INR)'],
                ['surgeMultiplierCap', 'Surge Cap (1–5)'],
                ['platformCommissionPct', 'Commission % (0–100)'],
                ['taxPct', 'GST / Tax % (0–50)'],
              ].map(([key, label]) => (
                <label key={key} className="block">
                  <span className="font-semibold text-slate-700">{label}</span>
                  <input type="number" step="0.01" min="0" required value={form[key]} onChange={(e) => setForm({ ...form, [key]: e.target.value })} className="mt-1 w-full rounded-lg border border-slate-300 px-2.5 py-2 text-sm" />
                </label>
              ))}
            </div>
            <label className="mt-3 block text-xs">
              <span className="font-semibold text-slate-700">Audit Reason (required, min 5 chars)</span>
              <input type="text" required minLength={5} value={form.reason} onChange={(e) => setForm({ ...form, reason: e.target.value })} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" placeholder="e.g., Q1 Bengaluru EV tariff revision" />
            </label>
            <div className="mt-5 flex justify-end gap-2">
              <Button variant="outline" size="sm" onClick={() => setFormOpen(false)} disabled={saving}>Cancel</Button>
              <Button type="submit" size="sm" disabled={saving}>{saving ? 'Saving…' : 'Save Rule'}</Button>
            </div>
          </form>
        </div>
      )}

      <ReasonModal
        open={Boolean(toggleTarget)}
        title={toggleTarget?.active ? 'Deactivate Pricing Rule' : 'Activate Pricing Rule'}
        description={`Confirm toggling pricing rule for ${toggleTarget?.categoryName}.`}
        confirmLabel={toggleTarget?.active ? 'Deactivate' : 'Activate'}
        submitting={saving}
        onCancel={() => setToggleTarget(null)}
        onConfirm={handleToggle}
      />
    </div>
  );
}
