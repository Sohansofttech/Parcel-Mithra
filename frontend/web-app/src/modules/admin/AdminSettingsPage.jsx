import { useCallback, useEffect, useState } from 'react';
import { CheckCircle2, Plus, RefreshCw, Server, Settings, X, XCircle } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader } from './components/AdminUi';
import { useAdminToast } from './components/AdminToast';

export function AdminSettingsPage() {
  const toast = useAdminToast();
  const [settings, setSettings] = useState([]);
  const [health, setHealth] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [editModal, setEditModal] = useState(null);
  const [saving, setSaving] = useState(false);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const [settingsRes, healthRes] = await Promise.all([
        adminApi.getSettings(signal),
        adminApi.getSystemHealth(signal),
      ]);
      setSettings(settingsRes.data || []);
      setHealth(healthRes.data || null);
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const handleSaveSetting = async (e) => {
    e.preventDefault();
    if (!editModal) return;
    setSaving(true);
    try {
      await adminApi.updateSetting(editModal.key, {
        valueJson: editModal.valueJson,
        description: editModal.description,
        isPublic: editModal.isPublic,
        reason: editModal.reason,
      });
      toast.success(`Setting '${editModal.key}' saved and audited.`);
      setEditModal(null);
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
        title="System Settings & Integration Health"
        description="Manage non-secret operational settings and inspect backend integration status. Actual API keys, passwords, and secrets are never displayed."
        actions={
          <div className="flex gap-2">
            <Button size="sm" onClick={() => setEditModal({ key: '', valueJson: '{}', description: '', isPublic: false, reason: '', isNew: true })}>
              <Plus className="h-3.5 w-3.5" />
              Add Setting
            </Button>
            <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </Button>
          </div>
        }
      />

      <LocalDemoBanner moduleName="System Settings" />
      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading settings & integration health…" />}

      {!loading && health && (
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
            <h3 className="inline-flex items-center gap-2 font-display text-sm font-bold text-[#0B1F4B]">
              <Server className="h-4 w-4 text-[#1E6BFF]" />
              Integration Configuration Health
            </h3>
            <StatusBadge tone="neutral">Profile: {health.environment}</StatusBadge>
          </div>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {(health.integrations || []).map((item) => (
              <div key={item.key} className="rounded-xl border border-slate-200 p-3.5 text-xs">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-semibold text-[#0B1F4B]">{item.name}</span>
                  {item.configured ? (
                    <span className="inline-flex items-center gap-1 font-medium text-emerald-700"><CheckCircle2 className="h-3.5 w-3.5" />{item.status}</span>
                  ) : (
                    <span className="inline-flex items-center gap-1 font-medium text-amber-700"><XCircle className="h-3.5 w-3.5" />{item.status}</span>
                  )}
                </div>
                <p className="mt-1.5 text-slate-500">{item.note}</p>
              </div>
            ))}
          </div>
        </section>
      )}

      {!loading && !error && settings.length === 0 && (
        <EmptyState icon={Settings} title="No system settings configured" description="Use Add Setting to store non-secret operational configuration (e.g., support_contact, booking_timeout_sec)." />
      )}

      {!loading && settings.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Key</th>
                  <th className="px-4 py-3">Value (JSON)</th>
                  <th className="px-4 py-3">Visibility</th>
                  <th className="px-4 py-3">Updated</th>
                  <th className="px-4 py-3 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {settings.map((s) => (
                  <tr key={s.key} className="hover:bg-slate-50">
                    <td className="px-4 py-3">
                      <p className="font-mono text-xs font-semibold text-[#0B1F4B]">{s.key}</p>
                      {s.description && <p className="text-[11px] text-slate-500">{s.description}</p>}
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-700 max-w-md truncate">{s.valueJson}</td>
                    <td className="px-4 py-3"><StatusBadge tone={s.isPublic ? 'info' : 'neutral'}>{s.isPublic ? 'PUBLIC' : 'ADMIN_ONLY'}</StatusBadge></td>
                    <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(s.updatedAt)}</td>
                    <td className="px-4 py-3 text-right">
                      <Button variant="outline" size="sm" onClick={() => setEditModal({ ...s, reason: '', isNew: false })}>Edit</Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {editModal && (
        <div role="dialog" aria-modal="true" className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4">
          <form onSubmit={handleSaveSetting} className="w-full max-w-lg space-y-3 rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl text-xs">
            <div className="flex items-center justify-between border-b border-slate-100 pb-3">
              <h3 className="font-display text-lg font-bold text-[#0B1F4B]">{editModal.isNew ? 'Add Operational Setting' : `Edit ${editModal.key}`}</h3>
              <button type="button" onClick={() => setEditModal(null)} className="rounded p-1 text-slate-400 hover:text-slate-700"><X className="h-5 w-5" /></button>
            </div>
            <label className="block">
              <span className="font-semibold text-slate-700">Setting Key (secrets blocked server-side)</span>
              <input type="text" required disabled={!editModal.isNew} value={editModal.key} onChange={(e) => setEditModal({ ...editModal, key: e.target.value })} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm disabled:bg-slate-100" placeholder="e.g., support_contact_phone" />
            </label>
            <label className="block">
              <span className="font-semibold text-slate-700">Value (valid JSON)</span>
              <textarea rows={3} required value={editModal.valueJson} onChange={(e) => setEditModal({ ...editModal, valueJson: e.target.value })} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm" />
            </label>
            <label className="block">
              <span className="font-semibold text-slate-700">Description</span>
              <input type="text" value={editModal.description || ''} onChange={(e) => setEditModal({ ...editModal, description: e.target.value })} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
            </label>
            <label className="inline-flex items-center gap-2 text-slate-700">
              <input type="checkbox" checked={Boolean(editModal.isPublic)} onChange={(e) => setEditModal({ ...editModal, isPublic: e.target.checked })} />
              Publicly readable (never enable for sensitive operational config)
            </label>
            <label className="block">
              <span className="font-semibold text-slate-700">Audit Reason (min 5 chars)</span>
              <input type="text" required minLength={5} value={editModal.reason} onChange={(e) => setEditModal({ ...editModal, reason: e.target.value })} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" placeholder="Reason for configuration update" />
            </label>
            <div className="flex justify-end gap-2 pt-2">
              <Button variant="outline" size="sm" onClick={() => setEditModal(null)} disabled={saving}>Cancel</Button>
              <Button type="submit" size="sm" disabled={saving}>{saving ? 'Saving…' : 'Save Setting'}</Button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
