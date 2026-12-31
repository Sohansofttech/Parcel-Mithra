import { useCallback, useEffect, useState } from 'react';
import { CheckCircle2, Eye, FileCheck2, Lock, RefreshCw, Search, XCircle } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, PageHeader, PaginationBar, ReasonModal } from './components/AdminUi';
import { DocumentPreviewModal } from './components/DocumentPreviewModal';

const DOCUMENT_TYPES = [
  'DRIVING_LICENSE_FRONT',
  'DRIVING_LICENSE_BACK',
  'AADHAAR_MASKED',
  'PAN_CARD',
  'SELFIE_LIVE',
  'POLICE_VERIFICATION',
  'BANK_PROOF',
  'RC',
  'INSURANCE',
  'PERMIT',
  'FITNESS',
  'PUC',
];

const MANDATORY_DRIVER_DOCS = [
  'AADHAAR_MASKED',
  'DRIVING_LICENSE_FRONT',
  'SELFIE_LIVE',
  'BANK_PROOF',
];

function badgeTone(status) {
  if (status === 'APPROVED') return 'success';
  if (status === 'REJECTED') return 'danger';
  return 'warning';
}

export function AdminKycPage() {
  const [tab, setTab] = useState('documents');
  const [status, setStatus] = useState('');
  const [documentType, setDocumentType] = useState('');
  const [searchInput, setSearchInput] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [decision, setDecision] = useState(null);
  const [submitting, setSubmitting] = useState(false);
  const [drivers, setDrivers] = useState([]);
  const [driverDocsByDriver, setDriverDocsByDriver] = useState({});
  const [expandedDriverId, setExpandedDriverId] = useState(null);
  const [previewDoc, setPreviewDoc] = useState(null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setSearchQuery(searchInput.trim());
      setPage(0);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  const load = useCallback(
    async (signal) => {
      setLoading(true);
      setError(null);
      try {
        if (tab === 'documents') {
          const res = await adminApi.getKycQueue(
            {
              status: status || undefined,
              documentType: documentType || undefined,
              search: searchQuery || undefined,
              includeVehicleDocs: true,
              page,
              size: 20,
            },
            signal
          );
          setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
        } else {
          const res = await adminApi.getPendingDriverProfiles(signal);
          setDrivers(Array.isArray(res.data) ? res.data : []);
        }
      } catch (err) {
        if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
        setError(formatErrorMessage(err));
      } finally {
        setLoading(false);
      }
    },
    [status, documentType, searchQuery, page, tab]
  );

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const toggleDriverChecklist = async (driverId) => {
    if (expandedDriverId === driverId) {
      setExpandedDriverId(null);
      return;
    }
    setExpandedDriverId(driverId);
    if (driverDocsByDriver[driverId]) return;
    try {
      const res = await adminApi.getDriverKycDocuments(driverId);
      setDriverDocsByDriver((prev) => ({
        ...prev,
        [driverId]: Array.isArray(res.data) ? res.data : [],
      }));
    } catch (err) {
      setError(formatErrorMessage(err));
    }
  };

  const handleConfirm = async (reason) => {
    if (!decision) return;
    setSubmitting(true);
    try {
      const isVehicleDoc = decision.doc.sourceType === 'VEHICLE' && decision.doc.vehicleId;
      if (isVehicleDoc) {
        await adminApi.reviewVehicleDocument(decision.doc.vehicleId, decision.doc.id, {
          status: decision.action === 'APPROVE' ? 'APPROVED' : 'REJECTED',
          reason: reason || undefined,
        });
      } else if (decision.action === 'APPROVE') {
        await adminApi.approveKyc(decision.doc.id, { notes: reason || undefined });
      } else {
        await adminApi.rejectKyc(decision.doc.id, { reason });
      }
      setDecision(null);
      load();
    } catch (err) {
      setError(formatErrorMessage(err));
      setDecision(null);
    } finally {
      setSubmitting(false);
    }
  };

  const handleProfileDecision = async (driver, action) => {
    const reason = action === 'REJECTED' ? window.prompt('Required driver KYC rejection reason') : undefined;
    if (action === 'REJECTED' && !reason) return;
    if (!window.confirm(`${action === 'APPROVED' ? 'Approve' : 'Reject'} final KYC for ${driver.fullName || driver.userId}?`)) return;
    setSubmitting(true);
    try {
      await adminApi.finalizeDriverKyc(driver.id, { status: action, reason });
      await load();
    } catch (err) {
      setError(formatErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="KYC Verification Centre"
        description="Review and preview every submitted driver KYC and vehicle compliance document. Rejection requires a mandatory audit reason."
        actions={
          <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </Button>
        }
      />

      <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 bg-white p-4">
        <div className="flex gap-2">
          <Button
            size="sm"
            variant={tab === 'documents' ? 'primary' : 'outline'}
            onClick={() => {
              setTab('documents');
              setPage(0);
            }}
          >
            Documents
          </Button>
          <Button
            size="sm"
            variant={tab === 'drivers' ? 'primary' : 'outline'}
            onClick={() => {
              setTab('drivers');
              setPage(0);
            }}
          >
            Final Driver Review
          </Button>
        </div>

        {tab === 'documents' && (
          <div className="flex flex-wrap items-center gap-2">
            <div className="relative min-w-[210px]">
              <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
              <input
                type="search"
                aria-label="Search driver or document"
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
                placeholder="Search driver, phone, reg no…"
                className="w-full rounded-lg border border-slate-300 py-1.5 pl-8 pr-3 text-sm focus:border-[#1E6BFF] focus:outline-none"
              />
            </div>
            <select
              aria-label="Filter by document type"
              value={documentType}
              onChange={(e) => {
                setPage(0);
                setDocumentType(e.target.value);
              }}
              className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-700"
            >
              <option value="">All document types</option>
              {DOCUMENT_TYPES.map((type) => (
                <option key={type} value={type}>
                  {type}
                </option>
              ))}
            </select>
            <select
              aria-label="Filter by status"
              value={status}
              onChange={(e) => {
                setPage(0);
                setStatus(e.target.value);
              }}
              className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-700"
            >
              <option value="">All statuses</option>
              <option value="PENDING">PENDING</option>
              <option value="APPROVED">APPROVED</option>
              <option value="REJECTED">REJECTED</option>
            </select>
          </div>
        )}
      </div>

      {tab === 'documents' && (
        <div className="flex items-center gap-2 rounded-lg border border-blue-100 bg-blue-50/50 px-3 py-2 text-xs text-slate-700">
          <Lock className="h-4 w-4 shrink-0 text-[#1E6BFF]" />
          <span>
            Documents are stored privately in Supabase Storage (<code>driver-documents</code> / <code>vehicle-documents</code>) and previewed via short-lived authenticated backend access.
          </span>
        </div>
      )}

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading KYC queue…" />}
      {!loading && !error && (tab === 'documents' ? result.items.length === 0 : drivers.length === 0) && (
        <EmptyState
          icon={FileCheck2}
          title={tab === 'documents' ? 'No documents matched' : 'No driver profiles await final review'}
          description={
            tab === 'documents'
              ? 'No submitted driver KYC or vehicle documents matched the selected filters.'
              : 'Drivers appear here while their KYC status is pending final review.'
          }
        />
      )}

      {!loading && tab === 'drivers' && drivers.length > 0 && (
        <div className="overflow-x-auto rounded-xl border border-slate-200 bg-white shadow-sm">
          <table className="min-w-full text-sm">
            <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-600">
              <tr>
                <th className="p-3">Driver</th>
                <th className="p-3">KYC status</th>
                <th className="p-3">Licence</th>
                <th className="p-3">Availability</th>
                <th className="p-3">Documents</th>
                <th className="p-3 text-right">Final decision</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200">
              {drivers.map((driver) => {
                const isExpanded = expandedDriverId === driver.id;
                const docs = driverDocsByDriver[driver.id] || [];
                return (
                  <tr key={driver.id} className="align-top">
                    <td className="p-3">
                      <div className="font-semibold text-[#0B1F4B]">{driver.fullName || driver.userId}</div>
                      <div className="text-xs text-slate-500">{driver.phone || '—'}</div>
                    </td>
                    <td className="p-3">
                      <StatusBadge tone={badgeTone(driver.kycStatus)}>{driver.kycStatus}</StatusBadge>
                    </td>
                    <td className="p-3 text-xs text-slate-700">
                      <div>{driver.licenseNumber || '—'}</div>
                      {driver.licenseExpiryDate && <div className="text-slate-500">Exp: {driver.licenseExpiryDate}</div>}
                    </td>
                    <td className="p-3 text-xs">{driver.availabilityStatus}</td>
                    <td className="p-3">
                      <Button size="sm" variant="outline" onClick={() => toggleDriverChecklist(driver.id)}>
                        {isExpanded ? 'Hide checklist' : 'View checklist'}
                      </Button>
                      {isExpanded && (
                        <div className="mt-2 space-y-1.5 rounded-lg border border-slate-200 bg-slate-50 p-2.5 text-xs">
                          {MANDATORY_DRIVER_DOCS.map((reqType) => {
                            const match = docs.find((d) => d.documentType === reqType);
                            return (
                              <div key={reqType} className="flex items-center justify-between gap-2">
                                <span className="font-medium text-slate-700">{reqType}</span>
                                <div className="flex items-center gap-1.5">
                                  <StatusBadge tone={match ? badgeTone(match.verificationStatus) : 'neutral'}>
                                    {match ? match.verificationStatus : 'MISSING'}
                                  </StatusBadge>
                                  {match && (
                                    <button
                                      type="button"
                                      className="inline-flex items-center gap-1 text-[#1E6BFF] hover:underline"
                                      onClick={() =>
                                        setPreviewDoc({
                                          ...match,
                                          driverId: driver.id,
                                          driverName: driver.fullName,
                                          sourceType: 'DRIVER',
                                        })
                                      }
                                    >
                                      <Eye className="h-3 w-3" />
                                      Preview
                                    </button>
                                  )}
                                </div>
                              </div>
                            );
                          })}
                        </div>
                      )}
                    </td>
                    <td className="p-3 text-right">
                      <div className="inline-flex gap-2">
                        <Button size="sm" variant="outline" disabled={submitting} onClick={() => handleProfileDecision(driver, 'APPROVED')}>
                          Approve KYC
                        </Button>
                        <Button size="sm" variant="outline" disabled={submitting} onClick={() => handleProfileDecision(driver, 'REJECTED')}>
                          Reject
                        </Button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {!loading && tab === 'documents' && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Driver</th>
                  <th className="px-4 py-3">Source &amp; Type</th>
                  <th className="px-4 py-3">File / Bucket</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Submitted</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {result.items.map((doc) => {
                  const rowKey = `${doc.sourceType || 'DRIVER'}-${doc.id}`;
                  const displayName = doc.fileName || (doc.storagePath ? doc.storagePath.split('/').pop() : '—');
                  return (
                    <tr key={rowKey} className="hover:bg-slate-50">
                      <td className="px-4 py-3">
                        <div className="font-semibold text-[#0B1F4B]">{doc.driverName || '—'}</div>
                        {doc.vehicleRegistrationNumber && (
                          <div className="text-xs text-slate-500">Vehicle: {doc.vehicleRegistrationNumber}</div>
                        )}
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <StatusBadge tone="neutral">{doc.sourceType === 'VEHICLE' ? 'VEHICLE' : 'DRIVER'}</StatusBadge>
                          <span className="font-medium text-slate-800">{doc.documentType}</span>
                        </div>
                      </td>
                      <td className="px-4 py-3">
                        <div className="max-w-[260px] truncate font-mono text-xs text-slate-700" title={doc.storagePath}>
                          {displayName}
                        </div>
                        <div className="text-[11px] text-slate-400">
                          {doc.storageBucket || (doc.sourceType === 'VEHICLE' ? 'vehicle-documents' : 'driver-documents')}
                        </div>
                        {doc.rejectionReason && (
                          <div className="mt-0.5 text-[11px] text-rose-600">Reason: {doc.rejectionReason}</div>
                        )}
                      </td>
                      <td className="px-4 py-3">
                        <StatusBadge tone={badgeTone(doc.verificationStatus)}>{doc.verificationStatus}</StatusBadge>
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(doc.createdAt)}</td>
                      <td className="px-4 py-3 text-right">
                        <div className="inline-flex gap-2">
                          <Button variant="outline" size="sm" onClick={() => setPreviewDoc(doc)}>
                            <Eye className="h-3.5 w-3.5" />
                            Preview
                          </Button>
                          <Button
                            variant="outline"
                            size="sm"
                            disabled={doc.verificationStatus === 'APPROVED'}
                            onClick={() => setDecision({ action: 'APPROVE', doc })}
                          >
                            <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600" />
                            Approve
                          </Button>
                          <Button
                            variant="outline"
                            size="sm"
                            disabled={doc.verificationStatus === 'REJECTED'}
                            onClick={() => setDecision({ action: 'REJECT', doc })}
                          >
                            <XCircle className="h-3.5 w-3.5 text-rose-600" />
                            Reject
                          </Button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
          <PaginationBar page={page} totalPages={result.totalPages} totalElements={result.totalElements} onPageChange={setPage} />
        </div>
      )}

      <ReasonModal
        open={Boolean(decision)}
        title={
          decision
            ? `${decision.action === 'APPROVE' ? 'Approve' : 'Reject'} ${decision.doc.documentType} for ${decision.doc.driverName}`
            : ''
        }
        description="This decision records the review and audit log atomically."
        confirmLabel={decision?.action === 'APPROVE' ? 'Confirm Approval' : 'Confirm Rejection'}
        requireReason={decision?.action === 'REJECT'}
        submitting={submitting}
        onCancel={() => setDecision(null)}
        onConfirm={handleConfirm}
      />

      <DocumentPreviewModal open={Boolean(previewDoc)} document={previewDoc} onClose={() => setPreviewDoc(null)} />
    </div>
  );
}
