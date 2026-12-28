import { useCallback, useEffect, useState } from 'react';
import { CheckCircle2, FileCheck2, Lock, RefreshCw, XCircle } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, PageHeader, PaginationBar, ReasonModal } from './components/AdminUi';

export function AdminKycPage() {
  const [status, setStatus] = useState('PENDING');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [decision, setDecision] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getKycQueue({ status, page, size: 20 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [status, page]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const handleConfirm = async (reason) => {
    if (!decision) return;
    setSubmitting(true);
    try {
      if (decision.action === 'APPROVE') {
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

  return (
    <div className="space-y-6">
      <PageHeader
        title="KYC Verification Centre"
        description="Review private driver compliance documents. Rejection requires a mandatory audit reason."
        actions={
          <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh
          </Button>
        }
      />

      <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 bg-white p-4">
        <div className="flex items-center gap-2 text-xs text-slate-600">
          <Lock className="h-4 w-4 text-[#1E6BFF]" />
          <span>Documents stored in private bucket <code>driver-documents</code> (time-limited signed URLs required for preview).</span>
        </div>
        <select
          value={status}
          onChange={(e) => {
            setPage(0);
            setStatus(e.target.value);
          }}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
        >
          <option value="PENDING">PENDING</option>
          <option value="APPROVED">APPROVED</option>
          <option value="REJECTED">REJECTED</option>
          <option value="">All statuses</option>
        </select>
      </div>

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading KYC queue…" />}
      {!loading && !error && result.items.length === 0 && (
        <EmptyState icon={FileCheck2} title="KYC queue is clear" description="No driver documents matched the selected status." />
      )}
      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Driver</th>
                  <th className="px-4 py-3">Document Type</th>
                  <th className="px-4 py-3">Storage Path</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Submitted</th>
                  <th className="px-4 py-3 text-right">Decision</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {result.items.map((doc) => (
                  <tr key={doc.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-semibold text-[#0B1F4B]">{doc.driverName}</td>
                    <td className="px-4 py-3">{doc.documentType}</td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-600">{doc.storagePath}</td>
                    <td className="px-4 py-3">
                      <StatusBadge tone={doc.verificationStatus === 'APPROVED' ? 'success' : doc.verificationStatus === 'REJECTED' ? 'danger' : 'warning'}>
                        {doc.verificationStatus}
                      </StatusBadge>
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(doc.createdAt)}</td>
                    <td className="px-4 py-3 text-right">
                      <div className="inline-flex gap-2">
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
                ))}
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
        description="This decision updates driver_verifications and admin_audit_logs atomically."
        confirmLabel={decision?.action === 'APPROVE' ? 'Confirm Approval' : 'Confirm Rejection'}
        requireReason={decision?.action === 'REJECT'}
        submitting={submitting}
        onCancel={() => setDecision(null)}
        onConfirm={handleConfirm}
      />
    </div>
  );
}
