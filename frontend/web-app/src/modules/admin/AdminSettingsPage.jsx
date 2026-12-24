import { useCallback, useEffect, useState } from 'react';
import { RefreshCw, Settings } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, PageHeader } from './components/AdminUi';

export function AdminSettingsPage() {
  const [settings, setSettings] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getSettings(signal);
      setSettings(res.data || []);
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

  return (
    <div className="space-y-6">
      <PageHeader
        title="Platform Settings"
        description="Read-only inspection of system_settings stored in Supabase PostgreSQL. Secrets are never stored here."
        actions={<Button variant="outline" size="sm" onClick={() => load()} disabled={loading}><RefreshCw className="h-3.5 w-3.5" />Refresh</Button>}
      />
      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading settings…" />}
      {!loading && !error && settings.length === 0 && (
        <EmptyState icon={Settings} title="No system settings configured" description="No entries exist in system_settings yet." />
      )}
      {!loading && settings.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Key</th>
                  <th className="px-4 py-3">Value</th>
                  <th className="px-4 py-3">Visibility</th>
                  <th className="px-4 py-3">Updated</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {settings.map((s) => (
                  <tr key={s.key}>
                    <td className="px-4 py-3 font-mono text-xs font-semibold text-[#0B1F4B]">{s.key}</td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-700">{s.valueJson}</td>
                    <td className="px-4 py-3"><StatusBadge tone={s.isPublic ? 'info' : 'neutral'}>{s.isPublic ? 'PUBLIC' : 'ADMIN_ONLY'}</StatusBadge></td>
                    <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(s.updatedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
