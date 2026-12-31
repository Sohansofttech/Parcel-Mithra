import { useCallback, useEffect, useState } from 'react';
import { Bike, Eye, RefreshCw, Search, Star, UserCog, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { useAuth } from '@/hooks/useAuth';
import { LOCAL_DEMO_MODE } from '@/constants/appConstants';
import { adminApi } from '@/services/api/adminService';
import { DEMO_DRIVERS } from './demoDrivers';
import { formatCurrencyINR, formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader, PaginationBar, ReasonModal } from './components/AdminUi';
import { useAdminToast } from './components/AdminToast';

export function AdminDriversPage() {
  const toast = useAdminToast();
  const { accessToken } = useAuth();
  const demoPreview = LOCAL_DEMO_MODE && !accessToken;
  const [search, setSearch] = useState('');
  const [kycStatus, setKycStatus] = useState('');
  const [availability, setAvailability] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(!demoPreview);
  const [error, setError] = useState(null);
  const [selectedDemoDriver, setSelectedDemoDriver] = useState(null);
  const [agentDetail, setAgentDetail] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [availModal, setAvailModal] = useState(null);
  const [saving, setSaving] = useState(false);

  const load = useCallback(async (signal) => {
    if (demoPreview) {
      setLoading(false);
      setError(null);
      setResult({ items: [], totalPages: 0, totalElements: 0 });
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getAgents({ search, kycStatus, availability, page, size: 20 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [demoPreview, search, kycStatus, availability, page]);

  const openAgentDetail = async (driverId) => {
    setDetailLoading(true);
    setAgentDetail(null);
    try {
      const res = await adminApi.getAgentById(driverId);
      setAgentDetail(res.data);
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setDetailLoading(false);
    }
  };

  const handleAvailabilityConfirm = async (reason) => {
    if (!availModal) return;
    setSaving(true);
    try {
      await adminApi.updateAgentAvailability(availModal.driverId, {
        availabilityStatus: availModal.nextStatus,
        reason,
      });
      toast.success(`Agent ${availModal.name} set to ${availModal.nextStatus}.`);
      setAvailModal(null);
      load();
      if (agentDetail?.profile?.driverId === availModal.driverId) openAgentDetail(availModal.driverId);
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const kycTone = (s) => (s === 'APPROVED' ? 'success' : s === 'REJECTED' ? 'danger' : 'warning');
  const normalizedSearch = search.trim().toLowerCase();
  const demoDrivers = DEMO_DRIVERS.filter((driver) => {
    const matchesSearch = !normalizedSearch ||
      [driver.fullName, driver.id, driver.email, driver.phone, driver.licenseNumber]
        .some((value) => value.toLowerCase().includes(normalizedSearch));
    const matchesKyc = !kycStatus || driver.kycStatus === kycStatus;
    const matchesAvailability = !availability || driver.availabilityStatus === availability;
    return matchesSearch && matchesKyc && matchesAvailability;
  });
  const displayedDrivers = [...demoDrivers, ...result.items];

  return (
    <div className="space-y-6">
      <PageHeader
        title="Driver Management"
        description="Monitor verified fleet partners, KYC status, availability, and completed trip counts."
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
            placeholder="Search driver name, ID, email, or license…"
            className="w-full rounded-lg border border-slate-300 py-2 pl-9 pr-3 text-sm focus:border-[#1E6BFF] focus:outline-none focus:ring-2 focus:ring-[#1E6BFF]/20"
          />
        </div>
        <select
          value={kycStatus}
          onChange={(e) => {
            setPage(0);
            setKycStatus(e.target.value);
          }}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
        >
          <option value="">All KYC statuses</option>
          <option value="NOT_SUBMITTED">NOT_SUBMITTED</option>
          <option value="PENDING">PENDING</option>
          <option value="APPROVED">APPROVED</option>
          <option value="REJECTED">REJECTED</option>
        </select>
        <select
          value={availability}
          onChange={(e) => {
            setPage(0);
            setAvailability(e.target.value);
          }}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
        >
          <option value="">All availability</option>
          <option value="ONLINE">ONLINE</option>
          <option value="ON_TRIP">ON_TRIP</option>
          <option value="OFFLINE">OFFLINE</option>
        </select>
      </div>

      {demoPreview && <LocalDemoBanner moduleName="Driver Management" />}
      <div className="flex flex-wrap items-center gap-2 rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-xs text-[#0B1F4B]">
        <span className="rounded-full bg-blue-100 px-2.5 py-1 font-bold tracking-wide text-blue-800">DEMO DATA</span>
        <span>Two UI-only example profiles are shown separately from live driver records and are excluded from operational metrics.</span>
      </div>
      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading drivers…" />}

      {!loading && !error && displayedDrivers.length === 0 && (
        <EmptyState icon={UserCog} title="No drivers found" description="No driver partners matched your current filters." />
      )}

      {!loading && displayedDrivers.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-[900px] divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Driver</th>
                  <th className="px-4 py-3">Vehicle</th>
                  <th className="px-4 py-3">License</th>
                  <th className="px-4 py-3">City</th>
                  <th className="px-4 py-3">KYC</th>
                  <th className="px-4 py-3">Availability</th>
                  <th className="px-4 py-3">Trips</th>
                  <th className="px-4 py-3">Rating</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {displayedDrivers.map((d) => {
                  const rowId = d.driverId || d.id;
                  const tripsCount = d.completedDeliveries ?? d.completedTripsCount ?? 0;
                  return (
                  <tr key={rowId} className="hover:bg-slate-50">
                    <td className="px-4 py-3">
                      <div className="flex items-center gap-3">
                        <span className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-[#1E6BFF] to-[#0B1F4B] text-sm font-bold text-white">
                          {d.fullName.split(/\s+/).map((part) => part[0]).slice(0, 2).join('').toUpperCase()}
                        </span>
                        <div>
                          {d.isDemo ? (
                            <button
                              type="button"
                              onClick={() => setSelectedDemoDriver(d)}
                              className="text-left font-semibold text-[#0B1F4B] hover:text-[#1E6BFF] hover:underline"
                            >
                              {d.fullName}
                            </button>
                          ) : (
                            <button
                              type="button"
                              onClick={() => openAgentDetail(rowId)}
                              className="text-left font-semibold text-[#0B1F4B] hover:text-[#1E6BFF] hover:underline"
                            >
                              {d.fullName}
                            </button>
                          )}
                          <p className="text-xs text-slate-500">{d.phone || d.email || '—'}</p>
                          {d.isDemo && <span className="mt-1 inline-flex rounded-full bg-blue-100 px-2 py-0.5 text-[10px] font-bold uppercase tracking-wide text-blue-800">DEMO DATA</span>}
                        </div>
                      </div>
                    </td>
                    <td className="px-4 py-3">
                      <span className="inline-flex items-center gap-2 text-slate-700">
                        <Bike className="h-4 w-4 text-[#1E6BFF]" />
                        {d.vehicleType || (d.bankVerificationStatus ? `Bank: ${d.bankVerificationStatus}` : '—')}
                      </span>
                    </td>
                    <td className="px-4 py-3 text-slate-700">
                      <span className="block">{d.licenseNumber || '—'}</span>
                      {d.isDemo && <span className="text-xs text-slate-500">{d.licenseStatus}</span>}
                    </td>
                    <td className="px-4 py-3 text-slate-700">{d.operatingCity}</td>
                    <td className="px-4 py-3"><StatusBadge tone={kycTone(d.kycStatus)}>{d.isDemo ? d.kycLabel : d.kycStatus}</StatusBadge></td>
                    <td className="px-4 py-3"><StatusBadge tone={d.availabilityStatus === 'ONLINE' ? 'success' : 'neutral'}>{d.isDemo ? d.availabilityLabel : d.availabilityStatus}</StatusBadge></td>
                    <td className="px-4 py-3 tabular-nums">{tripsCount}</td>
                    <td className="px-4 py-3 tabular-nums">{Number(d.ratingAvg).toFixed(1)}/5</td>
                    <td className="px-4 py-3 text-right">
                      {!d.isDemo ? (
                        <div className="inline-flex gap-1.5">
                          <Button variant="outline" size="sm" onClick={() => openAgentDetail(rowId)}><Eye className="h-3.5 w-3.5" />View</Button>
                          <Button variant="outline" size="sm" onClick={() => setAvailModal({ driverId: rowId, name: d.fullName, nextStatus: d.availabilityStatus === 'ONLINE' ? 'OFFLINE' : 'ONLINE' })}>
                            {d.availabilityStatus === 'ONLINE' ? 'Set Offline' : 'Set Online'}
                          </Button>
                        </div>
                      ) : (
                        <Button variant="outline" size="sm" onClick={() => setSelectedDemoDriver(d)}><Eye className="h-3.5 w-3.5" />Demo</Button>
                      )}
                    </td>
                  </tr>
                );})}
              </tbody>
            </table>
          </div>
          <PaginationBar page={page} totalPages={result.totalPages} totalElements={result.totalElements} onPageChange={setPage} />
        </div>
      )}

      {selectedDemoDriver && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/55 p-4"
          role="presentation"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) setSelectedDemoDriver(null);
          }}
        >
          <section
            role="dialog"
            aria-modal="true"
            aria-labelledby="demo-driver-title"
            className="max-h-[90vh] w-full max-w-2xl overflow-y-auto rounded-2xl border border-slate-200 bg-white shadow-2xl"
          >
            <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-5">
              <div className="flex items-center gap-3">
                <span className="inline-flex h-12 w-12 items-center justify-center rounded-full bg-gradient-to-br from-[#1E6BFF] to-[#0B1F4B] text-base font-bold text-white">
                  {selectedDemoDriver.fullName.slice(0, 1).toUpperCase()}
                </span>
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <h3 id="demo-driver-title" className="font-display text-xl font-bold text-[#0B1F4B]">{selectedDemoDriver.fullName}</h3>
                    <span className="rounded-full bg-blue-100 px-2.5 py-1 text-[10px] font-bold uppercase tracking-wide text-blue-800">DEMO DATA</span>
                  </div>
                  <p className="mt-0.5 text-sm text-slate-500">{selectedDemoDriver.id}</p>
                </div>
              </div>
              <button type="button" onClick={() => setSelectedDemoDriver(null)} aria-label="Close driver profile" className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 hover:text-slate-900">
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="grid gap-3 p-6 sm:grid-cols-2">
              {[
                ['Phone', selectedDemoDriver.phone],
                ['Email', selectedDemoDriver.email],
                ['City', selectedDemoDriver.operatingCity],
                ['Vehicle', selectedDemoDriver.vehicleType],
                ['Vehicle registration', selectedDemoDriver.licenseNumber],
                ['License status', selectedDemoDriver.licenseStatus],
                ['KYC status', selectedDemoDriver.kycLabel],
                ['Availability', selectedDemoDriver.availabilityLabel],
                ['Rating', `${selectedDemoDriver.ratingAvg.toFixed(1)}/5`],
                ['Completed deliveries', String(selectedDemoDriver.completedTripsCount)],
                ['Acceptance rate', `${selectedDemoDriver.acceptanceRate}%`],
                ['Joined date', selectedDemoDriver.joinedDate],
              ].map(([label, value]) => (
                <div key={label} className="rounded-xl border border-slate-200 bg-slate-50 px-4 py-3">
                  <dt className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">{label}</dt>
                  <dd className="mt-1 break-words text-sm font-semibold text-[#0B1F4B]">{value}</dd>
                </div>
              ))}
            </div>
            <p className="mx-6 mb-6 rounded-lg bg-blue-50 px-4 py-3 text-xs text-blue-900">
              UI-only demo profile. This information is not stored in Supabase and is excluded from live operational metrics.
            </p>
          </section>
        </div>
      )}

      {(detailLoading || agentDetail) && (
        <div role="dialog" aria-modal="true" className="fixed inset-0 z-50 flex justify-end bg-slate-950/50">
          <div className="flex h-full w-full max-w-xl flex-col bg-white shadow-2xl">
            <div className="flex items-center justify-between border-b border-slate-200 px-6 py-4">
              <h3 className="font-display text-lg font-bold text-[#0B1F4B]">Agent Operational Profile</h3>
              <button type="button" onClick={() => setAgentDetail(null)} className="rounded-lg p-1 text-slate-500 hover:bg-slate-100"><X className="h-5 w-5" /></button>
            </div>
            <div className="flex-1 space-y-5 overflow-y-auto p-6 text-xs">
              {detailLoading && <LoadingState label="Loading agent details…" />}
              {agentDetail && (
                <>
                  <div className="rounded-xl border border-slate-200 bg-slate-50 p-4 space-y-1.5">
                    <p className="font-display text-base font-bold text-[#0B1F4B]">{agentDetail.profile.fullName}</p>
                    <p className="text-slate-600">{agentDetail.profile.phone || '—'} · License: {agentDetail.profile.licenseNumber || '—'}</p>
                    <div className="flex flex-wrap gap-2 pt-1">
                      <StatusBadge tone={kycTone(agentDetail.profile.kycStatus)}>{agentDetail.profile.kycStatus}</StatusBadge>
                      <StatusBadge tone="info">{agentDetail.profile.availabilityStatus}</StatusBadge>
                    </div>
                    <div className="grid grid-cols-3 gap-2 pt-3">
                      <div><p className="text-slate-500">Completed</p><p className="font-bold tabular-nums">{agentDetail.profile.completedDeliveries}</p></div>
                      <div><p className="text-slate-500">Cancelled</p><p className="font-bold tabular-nums">{agentDetail.profile.cancelledDeliveries}</p></div>
                      <div><p className="text-slate-500">Earnings</p><p className="font-bold tabular-nums">{formatCurrencyINR(agentDetail.profile.totalEarningsInr)}</p></div>
                    </div>
                  </div>

                  <div className="rounded-xl border border-slate-200 p-4 space-y-1">
                    <h4 className="font-bold uppercase tracking-wider text-slate-500">Bank / Payout Details (Masked)</h4>
                    {agentDetail.bankAccount ? (
                      <>
                        <p><strong>{agentDetail.bankAccount.accountHolderName}</strong> · {agentDetail.bankAccount.bankName}</p>
                        <p className="font-mono text-slate-600">{agentDetail.bankAccount.accountNumberMasked} · IFSC {agentDetail.bankAccount.ifscCode}</p>
                        <p className="text-slate-500">UPI: {agentDetail.bankAccount.upiIdMasked || '—'} · Status: {agentDetail.bankAccount.verificationStatus}</p>
                      </>
                    ) : <p className="text-slate-400">No bank account submitted yet.</p>}
                  </div>

                  <div>
                    <h4 className="mb-2 font-bold uppercase tracking-wider text-slate-500">KYC Documents ({(agentDetail.documents || []).length})</h4>
                    {(agentDetail.documents || []).map((doc) => (
                      <div key={doc.id} className="mb-1.5 flex items-center justify-between rounded-lg border border-slate-200 p-2.5">
                        <span className="font-medium">{doc.documentType}</span>
                        <StatusBadge tone={kycTone(doc.verificationStatus)}>{doc.verificationStatus}</StatusBadge>
                      </div>
                    ))}
                  </div>

                  <div>
                    <h4 className="mb-2 font-bold uppercase tracking-wider text-slate-500">Recent Reviews ({(agentDetail.reviews || []).length})</h4>
                    {(agentDetail.reviews || []).map((rev) => (
                      <div key={rev.id} className="mb-1.5 rounded-lg border border-slate-200 p-2.5">
                        <div className="flex items-center justify-between">
                          <span className="font-semibold">{rev.customerName} ({rev.bookingNumber})</span>
                          <span className="inline-flex items-center gap-0.5 font-semibold text-amber-600"><Star className="h-3 w-3 fill-amber-500" />{rev.rating}/5</span>
                        </div>
                        {rev.comment && <p className="mt-1 text-slate-600">{rev.comment}</p>}
                        <p className="mt-0.5 text-[10px] text-slate-400">{formatDateTime(rev.createdAt)}</p>
                      </div>
                    ))}
                  </div>
                </>
              )}
            </div>
          </div>
        </div>
      )}

      <ReasonModal
        open={Boolean(availModal)}
        title={`Set ${availModal?.name} to ${availModal?.nextStatus}`}
        description="This change is recorded in immutable admin_audit_logs."
        confirmLabel={`Set ${availModal?.nextStatus}`}
        submitting={saving}
        onCancel={() => setAvailModal(null)}
        onConfirm={handleAvailabilityConfirm}
      />
    </div>
  );
}
