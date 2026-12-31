import { useCallback, useEffect, useState } from 'react';
import { Eye, RefreshCw, Shield, Users, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatCurrencyINR, formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader, PaginationBar, ReasonModal } from './components/AdminUi';
import { useAdminToast } from './components/AdminToast';

export function AdminUsersPage() {
  const toast = useAdminToast();
  const [search, setSearch] = useState('');
  const [roleFilter, setRoleFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [sort, setSort] = useState('created_desc');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [selectedUser, setSelectedUser] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);

  const [statusModal, setStatusModal] = useState(null); // { userId, name, nextStatus }
  const [roleModal, setRoleModal] = useState(null); // { userId, name, currentRole, nextRole }
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getUsers({ search, role: roleFilter, status: statusFilter, sort, page, size: 20 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [search, roleFilter, statusFilter, sort, page]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const openDetail = async (userId) => {
    setDetailLoading(true);
    setSelectedUser(null);
    try {
      const res = await adminApi.getUserById(userId);
      setSelectedUser(res.data);
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setDetailLoading(false);
    }
  };

  const confirmStatusChange = async (reason) => {
    if (!statusModal) return;
    setSubmitting(true);
    try {
      await adminApi.updateUserStatus(statusModal.userId, { status: statusModal.nextStatus, reason });
      toast.success(`Updated status for ${statusModal.name} to ${statusModal.nextStatus}.`);
      setStatusModal(null);
      load();
      if (selectedUser?.profile?.userId === statusModal.userId) openDetail(statusModal.userId);
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  const confirmRoleChange = async (reason) => {
    if (!roleModal) return;
    setSubmitting(true);
    try {
      await adminApi.updateUserRole(roleModal.userId, { role: roleModal.nextRole, reason });
      toast.success(`Updated role for ${roleModal.name} to ${roleModal.nextRole}.`);
      setRoleModal(null);
      load();
      if (selectedUser?.profile?.userId === roleModal.userId) openDetail(roleModal.userId);
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  const statusTone = (st) => (st === 'ACTIVE' ? 'success' : st === 'SUSPENDED' ? 'warning' : 'danger');
  const roleTone = (r) => (r === 'SUPER_ADMIN' ? 'danger' : r === 'DRIVER' ? 'info' : 'neutral');

  return (
    <div className="space-y-6">
      <PageHeader
        title="User Management"
        description="Manage Customers, Delivery Agents, and Administrators. Self-promotion and self-suspension are blocked on the server."
        actions={
          <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </Button>
        }
      />

      <LocalDemoBanner moduleName="User Management" />

      <div className="grid grid-cols-1 gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:grid-cols-2 lg:grid-cols-4">
        <input
          type="search"
          value={search}
          onChange={(e) => { setSearch(e.target.value); setPage(0); }}
          placeholder="Search name, phone, email, or UUID…"
          className="rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-[#1E6BFF] focus:outline-none focus:ring-2 focus:ring-[#1E6BFF]/20"
        />
        <select
          value={roleFilter}
          onChange={(e) => { setRoleFilter(e.target.value); setPage(0); }}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
        >
          <option value="">All Roles</option>
          <option value="CUSTOMER">CUSTOMER</option>
          <option value="DRIVER">DRIVER (Agent)</option>
          <option value="SUPER_ADMIN">SUPER_ADMIN</option>
        </select>
        <select
          value={statusFilter}
          onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
        >
          <option value="">All Statuses</option>
          <option value="ACTIVE">ACTIVE</option>
          <option value="SUSPENDED">SUSPENDED</option>
          <option value="DEACTIVATED">DEACTIVATED</option>
        </select>
        <select
          value={sort}
          onChange={(e) => setSort(e.target.value)}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
        >
          <option value="created_desc">Newest First</option>
          <option value="created_asc">Oldest First</option>
          <option value="name_asc">Name (A–Z)</option>
          <option value="name_desc">Name (Z–A)</option>
        </select>
      </div>

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading users…" />}
      {!loading && !error && result.items.length === 0 && (
        <EmptyState icon={Users} title="No users matched your filters" description="Try broadening your search or clearing role/status filters." />
      )}

      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">User</th>
                  <th className="px-4 py-3">Phone</th>
                  <th className="px-4 py-3">Role</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Bookings</th>
                  <th className="px-4 py-3">Registered</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {result.items.map((u) => (
                  <tr key={u.userId} className="hover:bg-slate-50">
                    <td className="px-4 py-3">
                      <p className="font-semibold text-[#0B1F4B]">{u.fullName}</p>
                      <p className="font-mono text-[11px] text-slate-400">{u.email || u.userId}</p>
                    </td>
                    <td className="px-4 py-3 text-xs">
                      <p className="text-slate-700">{u.phone || '—'}</p>
                      <span className={u.phoneVerified ? 'text-emerald-600' : 'text-amber-600'}>
                        {u.phoneVerified ? 'Verified' : 'Unverified'}
                      </span>
                    </td>
                    <td className="px-4 py-3"><StatusBadge tone={roleTone(u.role)}>{u.role}</StatusBadge></td>
                    <td className="px-4 py-3"><StatusBadge tone={statusTone(u.accountStatus)}>{u.accountStatus}</StatusBadge></td>
                    <td className="px-4 py-3 tabular-nums">{u.bookingsCount}</td>
                    <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(u.createdAt)}</td>
                    <td className="px-4 py-3 text-right">
                      <div className="inline-flex flex-wrap justify-end gap-1.5">
                        <Button variant="outline" size="sm" onClick={() => openDetail(u.userId)}>
                          <Eye className="h-3.5 w-3.5" />
                          View
                        </Button>
                        {u.accountStatus === 'ACTIVE' ? (
                          <Button variant="outline" size="sm" onClick={() => setStatusModal({ userId: u.userId, name: u.fullName, nextStatus: 'SUSPENDED' })}>
                            Suspend
                          </Button>
                        ) : (
                          <Button variant="outline" size="sm" onClick={() => setStatusModal({ userId: u.userId, name: u.fullName, nextStatus: 'ACTIVE' })}>
                            Activate
                          </Button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <PaginationBar page={page} totalPages={result.totalPages} totalElements={result.totalElements} onPageChange={setPage} />
        </div>
      )}

      {(detailLoading || selectedUser) && (
        <div role="dialog" aria-modal="true" className="fixed inset-0 z-50 flex justify-end bg-slate-950/50">
          <div className="flex h-full w-full max-w-xl flex-col bg-white shadow-2xl">
            <div className="flex items-center justify-between border-b border-slate-200 px-6 py-4">
              <h3 className="font-display text-lg font-bold text-[#0B1F4B]">User Profile Detail</h3>
              <button type="button" onClick={() => setSelectedUser(null)} className="rounded-lg p-1 text-slate-500 hover:bg-slate-100">
                <X className="h-5 w-5" />
              </button>
            </div>
            <div className="flex-1 space-y-5 overflow-y-auto p-6">
              {detailLoading && <LoadingState label="Loading profile…" />}
              {selectedUser && (
                <>
                  <div className="rounded-xl border border-slate-200 bg-slate-50 p-4">
                    <p className="font-display text-base font-bold text-[#0B1F4B]">{selectedUser.profile.fullName}</p>
                    <p className="text-xs text-slate-600">{selectedUser.profile.email || 'No email'} · {selectedUser.profile.phone || 'No phone'}</p>
                    <p className="mt-1 font-mono text-[11px] text-slate-400">ID: {selectedUser.profile.userId}</p>
                    <div className="mt-3 flex flex-wrap gap-2">
                      {(selectedUser.roles || []).map((r) => <StatusBadge key={r} tone={roleTone(r)}>{r}</StatusBadge>)}
                      <StatusBadge tone={statusTone(selectedUser.profile.accountStatus)}>{selectedUser.profile.accountStatus}</StatusBadge>
                    </div>
                    <div className="mt-4 flex flex-wrap gap-2">
                      <select
                        value={selectedUser.profile.role}
                        onChange={(e) => {
                          if (e.target.value !== selectedUser.profile.role) {
                            setRoleModal({
                              userId: selectedUser.profile.userId,
                              name: selectedUser.profile.fullName,
                              currentRole: selectedUser.profile.role,
                              nextRole: e.target.value,
                            });
                          }
                        }}
                        className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs"
                        aria-label="Change user role"
                      >
                        <option value="CUSTOMER">Role: CUSTOMER</option>
                        <option value="DRIVER">Role: DRIVER</option>
                        <option value="SUPER_ADMIN">Role: SUPER_ADMIN</option>
                      </select>
                      <Button
                        variant="outline"
                        size="sm"
                        onClick={() => setStatusModal({
                          userId: selectedUser.profile.userId,
                          name: selectedUser.profile.fullName,
                          nextStatus: selectedUser.profile.accountStatus === 'DEACTIVATED' ? 'ACTIVE' : 'DEACTIVATED',
                        })}
                      >
                        <Shield className="h-3.5 w-3.5" />
                        {selectedUser.profile.accountStatus === 'DEACTIVATED' ? 'Reactivate' : 'Deactivate'}
                      </Button>
                    </div>
                  </div>

                  {selectedUser.agentPerformance && (
                    <div className="rounded-xl border border-slate-200 p-4">
                      <h4 className="mb-2 text-xs font-bold uppercase tracking-wider text-slate-500">Agent Performance</h4>
                      <div className="grid grid-cols-2 gap-3 text-xs sm:grid-cols-4">
                        <div><p className="text-slate-500">KYC</p><p className="font-semibold">{selectedUser.agentPerformance.kycStatus}</p></div>
                        <div><p className="text-slate-500">Completed</p><p className="font-semibold tabular-nums">{selectedUser.agentPerformance.completedTripsCount}</p></div>
                        <div><p className="text-slate-500">Rating</p><p className="font-semibold tabular-nums">{selectedUser.agentPerformance.ratingAvg}</p></div>
                        <div><p className="text-slate-500">Earnings</p><p className="font-semibold tabular-nums">{formatCurrencyINR(selectedUser.agentPerformance.totalEarningsInr)}</p></div>
                      </div>
                    </div>
                  )}

                  <div>
                    <h4 className="mb-2 text-xs font-bold uppercase tracking-wider text-slate-500">Booking History</h4>
                    <div className="space-y-1.5 text-xs">
                      {(selectedUser.bookingHistory || []).slice(0, 8).map((b) => (
                        <div key={b.id} className="flex items-center justify-between rounded-lg border border-slate-100 px-3 py-2">
                          <span className="font-semibold text-[#0B1F4B]">{b.bookingNumber}</span>
                          <StatusBadge tone="info">{b.status}</StatusBadge>
                          <span className="tabular-nums">{formatCurrencyINR(b.finalAmountInr ?? b.quotedAmountInr)}</span>
                        </div>
                      ))}
                      {!(selectedUser.bookingHistory || []).length && <p className="text-slate-400">No bookings recorded.</p>}
                    </div>
                  </div>

                  <div>
                    <h4 className="mb-2 text-xs font-bold uppercase tracking-wider text-slate-500">Payment History</h4>
                    <div className="space-y-1.5 text-xs">
                      {(selectedUser.paymentHistory || []).slice(0, 8).map((p) => (
                        <div key={p.id} className="flex items-center justify-between rounded-lg border border-slate-100 px-3 py-2">
                          <span className="font-semibold text-[#0B1F4B]">{p.bookingNumber}</span>
                          <StatusBadge tone={p.status === 'CAPTURED' ? 'success' : 'warning'}>{p.status}</StatusBadge>
                          <span className="tabular-nums">{formatCurrencyINR(p.amountInr)}</span>
                        </div>
                      ))}
                      {!(selectedUser.paymentHistory || []).length && <p className="text-slate-400">No payments recorded.</p>}
                    </div>
                  </div>
                </>
              )}
            </div>
          </div>
        </div>
      )}

      <ReasonModal
        open={Boolean(statusModal)}
        title={`Set Account Status to ${statusModal?.nextStatus}`}
        description={`Confirm updating ${statusModal?.name}. This action is recorded in immutable admin_audit_logs.`}
        confirmLabel={`Confirm ${statusModal?.nextStatus}`}
        submitting={submitting}
        onCancel={() => setStatusModal(null)}
        onConfirm={confirmStatusChange}
      />

      <ReasonModal
        open={Boolean(roleModal)}
        title={`Change Role: ${roleModal?.currentRole} → ${roleModal?.nextRole}`}
        description={`Confirm changing role for ${roleModal?.name}. Self-promotion or self-demotion is blocked by the backend.`}
        confirmLabel="Update Role"
        submitting={submitting}
        onCancel={() => setRoleModal(null)}
        onConfirm={confirmRoleChange}
      />
    </div>
  );
}
