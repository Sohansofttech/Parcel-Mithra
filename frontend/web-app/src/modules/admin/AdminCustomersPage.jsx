import { useCallback, useEffect, useState } from 'react';
import { RefreshCw, Search, Users } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { useAuth } from '@/hooks/useAuth';
import { LOCAL_ADMIN_DASHBOARD_PREVIEW } from '@/constants/appConstants';
import { adminApi } from '@/services/api/adminService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, PageHeader, PaginationBar, ReasonModal } from './components/AdminUi';

export function AdminCustomersPage() {
  const { accessToken, role, loading: authLoading } = useAuth();
  const localPreview = LOCAL_ADMIN_DASHBOARD_PREVIEW && !(accessToken && role === 'SUPER_ADMIN');
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [actionTarget, setActionTarget] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      if (localPreview) {
        const res = await adminApi.getDevCustomers(signal);
        const items = Array.isArray(res.data) ? res.data : [];
        setResult({ items, totalPages: items.length ? 1 : 0, totalElements: items.length });
      } else {
        const res = await adminApi.getCustomers({ search, status, page, size: 20 }, signal);
        setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
      }
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [localPreview, search, status, page]);

  useEffect(() => {
    if (authLoading) return undefined;
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [authLoading, load]);

  const handleStatusConfirm = async (reason) => {
    if (!actionTarget || localPreview) return;
    setSubmitting(true);
    try {
      await adminApi.updateCustomerStatus(actionTarget.id, {
        status: actionTarget.nextStatus,
        reason,
      });
      setActionTarget(null);
      load();
    } catch (err) {
      setError(formatErrorMessage(err));
      setActionTarget(null);
    } finally {
      setSubmitting(false);
    }
  };

  const visibleItems = localPreview
    ? result.items.filter((customer) => {
        const query = search.trim().toLowerCase();
        const matchesSearch = !query ||
          `${customer.fullName || ''} ${customer.email || ''} ${customer.city || ''}`.toLowerCase().includes(query);
        return matchesSearch && (!status || customer.accountStatus === status);
      })
    : result.items;

  return (
    <div className="space-y-6">
      <PageHeader
        title="Customer Management"
        description={localPreview
          ? 'Read-only customer fields loaded from the local Supabase PostgreSQL preview endpoint.'
          : 'Search accounts, filter status, review booking counts, and perform audited status updates.'}
        actions={
          <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh
          </Button>
        }
      />

      <div className="flex flex-wrap gap-3 rounded-xl border border-slate-200 bg-white p-4">
        <div className="relative flex-1 min-w-[220px]">
          <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input
            type="search"
            value={search}
            onChange={(e) => {
              setPage(0);
              setSearch(e.target.value);
            }}
            placeholder={localPreview ? 'Search by name, email, or city…' : 'Search by name, email, phone, or company…'}
            className="w-full rounded-lg border border-slate-300 py-2 pl-9 pr-3 text-sm focus:border-[#1E6BFF] focus:outline-none focus:ring-2 focus:ring-[#1E6BFF]/20"
          />
        </div>
        <select
          value={status}
          onChange={(e) => {
            setPage(0);
            setStatus(e.target.value);
          }}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-[#1E6BFF] focus:outline-none"
        >
          <option value="">All statuses</option>
          <option value="ACTIVE">ACTIVE</option>
          <option value="PENDING_VERIFICATION">PENDING_VERIFICATION</option>
          <option value="SUSPENDED">SUSPENDED</option>
          <option value="DEACTIVATED">DEACTIVATED</option>
        </select>
      </div>

      {localPreview && (
        <div role="status" className="rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-sm text-[#0B1F4B]">
          <p className="font-semibold">LOCAL DEVELOPMENT PREVIEW · READ ONLY</p>
          <p className="mt-1 text-xs text-slate-700">
            Showing name, email, role, status, and city from Supabase PostgreSQL. No customer addresses,
            payment details, or protected records are included. Account actions require authenticated SUPER_ADMIN access.
          </p>
        </div>
      )}
      <ApiErrorBanner message={error} onRetry={() => load()} />

      {loading && <LoadingState label="Loading customers…" />}

      {!loading && !error && visibleItems.length === 0 && (
        <EmptyState
          icon={Users}
          title="No customers found"
          description="No customer records matched your current filter."
        />
      )}

      {!loading && visibleItems.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Customer</th>
                  {localPreview ? <th className="px-4 py-3">Role</th> : <th className="px-4 py-3">Type</th>}
                  <th className="px-4 py-3">City</th>
                  {!localPreview && <th className="px-4 py-3">Bookings</th>}
                  <th className="px-4 py-3">Status</th>
                  {!localPreview && <th className="px-4 py-3">Joined</th>}
                  {!localPreview && <th className="px-4 py-3 text-right">Action</th>}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {visibleItems.map((c) => (
                  <tr key={c.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3">
                      <p className="font-semibold text-[#0B1F4B]">{c.fullName}</p>
                      <p className="text-xs text-slate-500">{c.email || c.phone || '—'}</p>
                    </td>
                    <td className="px-4 py-3 text-slate-700">{localPreview ? c.role : c.customerType}</td>
                    <td className="px-4 py-3 text-slate-700">{localPreview ? c.city : c.defaultCity}</td>
                    {!localPreview && <td className="px-4 py-3 font-medium tabular-nums">{c.bookingsCount}</td>}
                    <td className="px-4 py-3">
                      <StatusBadge tone={c.accountStatus === 'ACTIVE' ? 'success' : 'warning'}>
                        {c.accountStatus}
                      </StatusBadge>
                    </td>
                    {!localPreview && <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(c.createdAt)}</td>}
                    {!localPreview && <td className="px-4 py-3 text-right">
                      {c.accountStatus === 'ACTIVE' ? (
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => setActionTarget({ id: c.id, name: c.fullName, nextStatus: 'SUSPENDED' })}
                        >
                          Suspend
                        </Button>
                      ) : (
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => setActionTarget({ id: c.id, name: c.fullName, nextStatus: 'ACTIVE' })}
                        >
                          Activate
                        </Button>
                      )}
                    </td>}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {!localPreview && <PaginationBar
            page={page}
            totalPages={result.totalPages}
            totalElements={result.totalElements}
            onPageChange={setPage}
          />}
        </div>
      )}

      <ReasonModal
        open={Boolean(actionTarget)}
        title={actionTarget ? `Set ${actionTarget.name} to ${actionTarget.nextStatus}` : ''}
        description="This change is recorded in admin_audit_logs."
        confirmLabel="Update status"
        submitting={submitting}
        onCancel={() => setActionTarget(null)}
        onConfirm={handleStatusConfirm}
      />
    </div>
  );
}
