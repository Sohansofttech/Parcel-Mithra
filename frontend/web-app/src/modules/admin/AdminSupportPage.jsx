import { useCallback, useEffect, useState } from 'react';
import { Eye, LifeBuoy, RefreshCw, Send, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader, PaginationBar } from './components/AdminUi';
import { useAdminToast } from './components/AdminToast';

export function AdminSupportPage() {
  const toast = useAdminToast();
  const [tab, setTab] = useState('tickets');
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [detail, setDetail] = useState(null);
  const [detailType, setDetailType] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);

  const [nextStatus, setNextStatus] = useState('');
  const [nextPriority, setNextPriority] = useState('MEDIUM');
  const [resolutionNotes, setResolutionNotes] = useState('');
  const [messageBody, setMessageBody] = useState('');
  const [isInternal, setIsInternal] = useState(false);
  const [saving, setSaving] = useState(false);

  const load = useCallback(async (signal) => {
    setLoading(true);
    setError(null);
    try {
      const res =
        tab === 'tickets'
          ? await adminApi.getSupportTickets({ status: statusFilter, page, size: 20 }, signal)
          : await adminApi.getDisputes({ status: statusFilter, page, size: 20 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [tab, statusFilter, page]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const openDetail = async (type, id) => {
    setDetailType(type);
    setDetail(null);
    setDetailLoading(true);
    setMessageBody('');
    setResolutionNotes('');
    try {
      const res = type === 'tickets' ? await adminApi.getSupportTicketById(id) : await adminApi.getDisputeById(id);
      setDetail(res.data);
      setNextStatus(type === 'tickets' ? res.data?.ticket?.status : res.data?.dispute?.status);
      setNextPriority(res.data?.ticket?.priority || 'MEDIUM');
      setResolutionNotes(res.data?.resolutionNotes || '');
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setDetailLoading(false);
    }
  };

  const handleUpdate = async (e) => {
    e.preventDefault();
    if (!detail) return;
    setSaving(true);
    try {
      if (detailType === 'tickets') {
        await adminApi.updateSupportTicket(detail.ticket.id, { status: nextStatus, priority: nextPriority, resolutionNotes: resolutionNotes.trim() || undefined });
        toast.success('Support ticket updated.');
        openDetail('tickets', detail.ticket.id);
      } else {
        await adminApi.updateDispute(detail.dispute.id, { status: nextStatus, resolutionNotes: resolutionNotes.trim() || undefined, internalNote: resolutionNotes.trim() || undefined });
        toast.success('Dispute status updated and audited.');
        openDetail('disputes', detail.dispute.id);
      }
      load();
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const handleReply = async (e) => {
    e.preventDefault();
    if (!detail || detailType !== 'tickets' || messageBody.trim().length < 2) return;
    setSaving(true);
    try {
      await adminApi.addSupportMessage(detail.ticket.id, { messageBody: messageBody.trim(), internal: isInternal });
      toast.success(isInternal ? 'Internal note added.' : 'Reply posted.');
      setMessageBody('');
      openDetail('tickets', detail.ticket.id);
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Customer Support & Disputes"
        description="Resolve complaints, review dispute evidence and history, and manage internal notes with full auditability."
        actions={<Button variant="outline" size="sm" onClick={() => load()} disabled={loading}><RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />Refresh</Button>}
      />

      <LocalDemoBanner moduleName="Support & Disputes" />

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex gap-2">
          <Button variant={tab === 'tickets' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('tickets'); setStatusFilter(''); setPage(0); }}>Support Tickets</Button>
          <Button variant={tab === 'disputes' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('disputes'); setStatusFilter(''); setPage(0); }}>Disputes</Button>
        </div>
        <select value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }} className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm">
          <option value="">All Statuses</option>
          {tab === 'tickets' ? (
            <>
              <option value="OPEN">OPEN</option>
              <option value="IN_PROGRESS">IN_PROGRESS</option>
              <option value="WAITING_FOR_USER">WAITING_FOR_USER</option>
              <option value="RESOLVED">RESOLVED</option>
              <option value="CLOSED">CLOSED</option>
            </>
          ) : (
            <>
              <option value="OPEN">OPEN</option>
              <option value="UNDER_REVIEW">UNDER_REVIEW</option>
              <option value="RESOLVED_REFUND">RESOLVED_REFUND</option>
              <option value="RESOLVED_NO_ACTION">RESOLVED_NO_ACTION</option>
              <option value="REJECTED">REJECTED</option>
            </>
          )}
        </select>
      </div>

      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label={`Loading ${tab}…`} />}
      {!loading && !error && result.items.length === 0 && (
        <EmptyState icon={LifeBuoy} title={`No ${tab} found`} description="All clear — no items matched the current filter." />
      )}
      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">{tab === 'tickets' ? 'Ticket #' : 'Booking #'}</th>
                  <th className="px-4 py-3">{tab === 'tickets' ? 'Subject' : 'Reason'}</th>
                  <th className="px-4 py-3">{tab === 'tickets' ? 'Priority' : 'Description'}</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Created</th>
                  <th className="px-4 py-3 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {result.items.map((row) => (
                  <tr key={row.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-semibold text-[#0B1F4B]">{tab === 'tickets' ? row.ticketNumber : row.bookingNumber}{tab === 'tickets' && <div className="mt-1 text-xs font-normal text-slate-500">{row.requesterRole} · {row.requesterName}{row.requesterPhoneMasked ? ` · ${row.requesterPhoneMasked}` : ''}{row.bookingNumber ? ` · ${row.bookingNumber}` : ''}</div>}</td>
                    <td className="px-4 py-3">{tab === 'tickets' ? row.subject : row.reasonCode}</td>
                    <td className="px-4 py-3 max-w-xs truncate text-xs text-slate-600">{tab === 'tickets' ? row.priority : row.description}</td>
                    <td className="px-4 py-3"><StatusBadge tone={row.status === 'OPEN' ? 'warning' : /RESOLVED/.test(row.status) ? 'success' : 'info'}>{row.status}</StatusBadge></td>
                    <td className="px-4 py-3 text-xs text-slate-600">{formatDateTime(row.createdAt)}</td>
                    <td className="px-4 py-3 text-right">
                      <Button variant="outline" size="sm" onClick={() => openDetail(tab, row.id)}><Eye className="h-3.5 w-3.5" />Review</Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <PaginationBar page={page} totalPages={result.totalPages} totalElements={result.totalElements} onPageChange={setPage} />
        </div>
      )}

      {(detailLoading || detail) && (
        <div role="dialog" aria-modal="true" className="fixed inset-0 z-50 flex justify-end bg-slate-950/50">
          <div className="flex h-full w-full max-w-xl flex-col bg-white shadow-2xl">
            <div className="flex items-center justify-between border-b border-slate-200 px-6 py-4">
              <h3 className="font-display text-lg font-bold text-[#0B1F4B]">{detailType === 'tickets' ? 'Support Ticket Detail' : 'Dispute Review'}</h3>
              <button type="button" onClick={() => setDetail(null)} className="rounded-lg p-1 text-slate-500 hover:bg-slate-100"><X className="h-5 w-5" /></button>
            </div>
            <div className="flex-1 space-y-5 overflow-y-auto p-6 text-xs">
              {detailLoading && <LoadingState label="Loading details…" />}
              {detail && (
                <>
                  <div className="rounded-xl border border-slate-200 bg-slate-50 p-4 space-y-1.5">
                    <p className="font-display text-base font-bold text-[#0B1F4B]">
                      {detailType === 'tickets' ? detail.ticket.subject : `${detail.dispute.bookingNumber} — ${detail.dispute.reasonCode}`}
                    </p>
                    <p className="text-slate-600">{detailType === 'tickets' ? detail.description : detail.dispute.description}</p>
                    {detailType === 'tickets' && <p className="text-slate-500">{detail.ticket.requesterRole} · {detail.ticket.requesterName}{detail.ticket.requesterPhoneMasked ? ` · ${detail.ticket.requesterPhoneMasked}` : ''}{detail.ticket.bookingNumber ? ` · Booking ${detail.ticket.bookingNumber}` : ''}</p>}
                    <p className="text-slate-500">Assigned: {detail.assignedToName || 'Unassigned'}</p>
                  </div>

                  <form onSubmit={handleUpdate} className="space-y-3 rounded-xl border border-slate-200 p-4">
                    <label className="block">
                      <span className="font-semibold text-slate-700">Status</span>
                      <select value={nextStatus} onChange={(e) => setNextStatus(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-sm">
                        {detailType === 'tickets' ? (
                          <>
                            <option value="OPEN">OPEN</option>
                            <option value="IN_PROGRESS">IN_PROGRESS</option>
                            <option value="WAITING_FOR_USER">WAITING_FOR_USER</option>
                            <option value="RESOLVED">RESOLVED</option>
                            <option value="CLOSED">CLOSED</option>
                          </>
                        ) : (
                          <>
                            <option value="OPEN">OPEN</option>
                            <option value="UNDER_REVIEW">UNDER_REVIEW</option>
                            <option value="RESOLVED_REFUND">RESOLVED_REFUND</option>
                            <option value="RESOLVED_NO_ACTION">RESOLVED_NO_ACTION</option>
                            <option value="REJECTED">REJECTED</option>
                          </>
                        )}
                      </select>
                    </label>
                    {detailType === 'tickets' && <label className="block"><span className="font-semibold text-slate-700">Priority</span><select value={nextPriority} onChange={(e) => setNextPriority(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-sm"><option value="LOW">LOW</option><option value="MEDIUM">MEDIUM</option><option value="HIGH">HIGH</option><option value="URGENT">URGENT</option></select></label>}
                    <label className="block">
                      <span className="font-semibold text-slate-700">Resolution / Internal Notes</span>
                      <textarea rows={2} value={resolutionNotes} onChange={(e) => setResolutionNotes(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
                    </label>
                    <Button type="submit" size="sm" disabled={saving}>{saving ? 'Updating…' : 'Update Status'}</Button>
                  </form>

                  {detailType === 'tickets' && (
                    <div className="space-y-3">
                      <h4 className="font-bold uppercase tracking-wider text-slate-500">Conversation Thread</h4>
                      {(detail.messages || []).map((m) => (
                        <div key={m.id} className={`rounded-lg border p-3 ${m.internal ? 'border-amber-200 bg-amber-50' : 'border-slate-200 bg-white'}`}>
                          <div className="flex justify-between text-[11px] text-slate-500">
                            <span className="font-semibold text-slate-800">{m.senderName} {m.internal && '(Internal Note)'}</span>
                            <span>{formatDateTime(m.createdAt)}</span>
                          </div>
                          <p className="mt-1 text-slate-700">{m.messageBody}</p>
                        </div>
                      ))}
                      <form onSubmit={handleReply} className="space-y-2 rounded-xl border border-slate-200 p-3">
                        <textarea rows={2} required minLength={2} value={messageBody} onChange={(e) => setMessageBody(e.target.value)} className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" placeholder="Write a reply or internal note…" />
                        <div className="flex items-center justify-between">
                          <label className="inline-flex items-center gap-1.5 text-slate-600">
                            <input type="checkbox" checked={isInternal} onChange={(e) => setIsInternal(e.target.checked)} />
                            Internal note only
                          </label>
                          <Button type="submit" size="sm" disabled={saving}><Send className="h-3.5 w-3.5" />Post</Button>
                        </div>
                      </form>
                    </div>
                  )}

                  {detailType === 'disputes' && (
                    <>
                      <div>
                        <h4 className="mb-2 font-bold uppercase tracking-wider text-slate-500">Evidence ({(detail.evidence || []).length})</h4>
                        {(detail.evidence || []).length === 0 ? <p className="text-slate-400">No evidence attached.</p> : detail.evidence.map((ev) => (
                          <div key={ev.id} className="mb-1.5 rounded-lg border border-slate-200 p-2.5">{ev.storagePath} ({ev.mimeType})</div>
                        ))}
                      </div>
                      <div>
                        <h4 className="mb-2 font-bold uppercase tracking-wider text-slate-500">Status History</h4>
                        {(detail.history || []).length === 0 ? <p className="text-slate-400">No transition history recorded yet.</p> : detail.history.map((h) => (
                          <div key={h.id} className="mb-1.5 rounded-lg border border-slate-200 p-2.5">
                            <span className="font-semibold">{h.fromStatus || 'NEW'} → {h.toStatus}</span> · <span className="text-slate-500">{formatDateTime(h.createdAt)}</span>
                            {h.internalNote && <p className="mt-1 text-slate-600">{h.internalNote}</p>}
                          </div>
                        ))}
                      </div>
                    </>
                  )}
                </>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
