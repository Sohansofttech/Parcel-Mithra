import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { LifeBuoy, Send } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { TextInput } from '@/components/forms/TextInput';
import { EmptyState } from '@/components/feedback/EmptyState';
import { useDriverPortal } from '@/modules/driver/context/DriverPortalContext';
import {
  DriverApiErrorBanner,
  DriverLoadingState,
} from '@/modules/driver/components/DriverStateFeedback';
import {
  SUPPORT_TICKET_CATEGORIES,
  createSupportTicket,
  getSupportConversation,
  listSupportTickets,
  replyToSupportTicket,
} from '@/services/driver/driverSupportService';
import { formatErrorMessage } from '@/utils/formatters';

const TICKET_STATUS_TONE = {
  OPEN: 'warning',
  IN_REVIEW: 'info',
  RESOLVED: 'success',
};

export function DriverSupportPage() {
  const { isOffline } = useDriverPortal();
  const [searchParams] = useSearchParams();
  const initialBooking = searchParams.get('booking') || '';

  const [tickets, setTickets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [category, setCategory] = useState(SUPPORT_TICKET_CATEGORIES[0].code);
  const [bookingNumber, setBookingNumber] = useState(initialBooking);
  const [subject, setSubject] = useState('');
  const [description, setDescription] = useState('');

  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState(null);
  const [submitSuccess, setSubmitSuccess] = useState(null);
  const [selectedTicket, setSelectedTicket] = useState(null);
  const [replyBody, setReplyBody] = useState('');
  const [replyBusy, setReplyBusy] = useState(false);

  const loadTickets = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const response = await listSupportTickets();
      setTickets(Array.isArray(response.data) ? response.data : []);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadTickets();
  }, [loadTickets]);

  const handleSubmit = async (event) => {
    event.preventDefault();
    setSubmitError(null);
    setSubmitSuccess(null);

    setSubmitting(true);
    try {
      const response = await createSupportTicket({
        category,
        bookingNumber,
        subject,
        description,
      });
      setTickets((prev) => [response.data, ...prev]);
      setSubject('');
      setDescription('');
      setSubmitSuccess(
        `Support ticket ${response.data.ticketNumber || response.data.id} submitted to operations.`
      );
    } catch (err) {
      setSubmitError(formatErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  const openConversation = async (ticket) => {
    setReplyBusy(true);
    try {
      const response = await getSupportConversation(ticket.id);
      setSelectedTicket(response.data);
    } catch (err) {
      setError(err);
    } finally {
      setReplyBusy(false);
    }
  };

  const handleReply = async (event) => {
    event.preventDefault();
    if (!selectedTicket || replyBody.trim().length < 2) return;
    setReplyBusy(true);
    try {
      const response = await replyToSupportTicket(selectedTicket.id, replyBody.trim());
      setSelectedTicket(response.data);
      setReplyBody('');
      await loadTickets();
    } catch (err) {
      setError(err);
    } finally {
      setReplyBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="font-display text-2xl font-bold text-slate-900">
          Driver Support &amp; Issue Reporting
        </h2>
        <p className="mt-1 text-sm text-slate-600">
          Report unreachable receivers, parcel return requests, damaged goods, or cash/payout disputes.
        </p>
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        <form
          onSubmit={handleSubmit}
          noValidate
          className="space-y-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm lg:col-span-1"
        >
          <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
            <LifeBuoy className="h-4 w-4 text-brand-600" />
            <h3 className="font-display text-base font-bold text-slate-900">
              Raise a Ticket
            </h3>
          </div>

          <div className="space-y-1.5">
            <label
              htmlFor="support-category"
              className="block text-sm font-medium text-slate-700"
            >
              Issue Category
            </label>
            <select
              id="support-category"
              value={category}
              onChange={(e) => setCategory(e.target.value)}
              className="block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
            >
              {SUPPORT_TICKET_CATEGORIES.map((item) => (
                <option key={item.code} value={item.code}>
                  {item.label}
                </option>
              ))}
            </select>
          </div>

          <TextInput
            id="support-booking"
            label="Booking Number (Optional)"
            value={bookingNumber}
            onChange={(e) => setBookingNumber(e.target.value)}
            placeholder="PM-BLR-2026-9012"
          />

          <TextInput
            id="support-subject"
            label="Subject"
            value={subject}
            onChange={(e) => {
              setSubject(e.target.value);
              setSubmitError(null);
            }}
            placeholder="Receiver unreachable at Koramangala gate"
            required
          />

          <div className="space-y-1.5">
            <label
              htmlFor="support-description"
              className="block text-sm font-medium text-slate-700"
            >
              Details
            </label>
            <textarea
              id="support-description"
              rows={4}
              value={description}
              onChange={(e) => {
                setDescription(e.target.value);
                setSubmitError(null);
              }}
              placeholder="Explain what happened and whether parcel needs return to sender…"
              className="block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
            />
          </div>

          {submitError && (
            <div
              role="alert"
              className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700"
            >
              {submitError}
            </div>
          )}

          {submitSuccess && (
            <div
              role="status"
              className="rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-800"
            >
              {submitSuccess}
            </div>
          )}

          <Button type="submit" className="w-full" disabled={submitting || isOffline}>
            <Send className="h-4 w-4" />
            {submitting ? 'Submitting…' : 'Submit Support Ticket'}
          </Button>
        </form>

        <section className="space-y-4 lg:col-span-2">
          <h3 className="font-display text-base font-bold text-slate-900">
            My Support Tickets ({tickets.length})
          </h3>

          {loading ? (
            <DriverLoadingState label="Loading support tickets…" />
          ) : error ? (
            <DriverApiErrorBanner
              error={error}
              title="Unable to load support tickets"
              onRetry={loadTickets}
            />
          ) : tickets.length === 0 ? (
            <EmptyState
              icon={LifeBuoy}
              title="No support tickets yet"
              description="Any delivery disputes, return requests, or payout queries you submit will appear here."
            />
          ) : (
            <ul className="space-y-3">
              {tickets.map((ticket) => (
                <li
                  key={ticket.id}
                  className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm"
                >
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div className="space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-mono text-xs font-semibold text-slate-500">
                          {ticket.ticketNumber || ticket.id}
                        </span>
                        <StatusBadge
                          tone={TICKET_STATUS_TONE[ticket.status] || 'neutral'}
                        >
                          {ticket.status}
                        </StatusBadge>
                        {ticket.bookingNumber && (
                          <StatusBadge tone="info">
                            {ticket.bookingNumber}
                          </StatusBadge>
                        )}
                      </div>
                      <h4 className="text-sm font-semibold text-slate-900">
                        {ticket.subject}
                      </h4>
                      <p className="text-xs text-slate-600">
                        {ticket.description}
                      </p>
                      {ticket.resolutionNote && (
                        <p className="rounded bg-emerald-50 px-2.5 py-1.5 text-xs text-emerald-800">
                          <strong>Operations note:</strong> {ticket.resolutionNote}
                        </p>
                      )}
                      <Button size="sm" variant="outline" disabled={replyBusy} onClick={() => openConversation(ticket)}>Open conversation</Button>
                    </div>
                  </div>
                </li>
              ))}
            </ul>
          )}
          {selectedTicket && (
            <article className="rounded-xl border border-slate-200 bg-white p-4">
              <div className="flex items-center justify-between gap-2"><h4 className="font-semibold">{selectedTicket.subject}</h4><StatusBadge tone={TICKET_STATUS_TONE[selectedTicket.status] || 'neutral'}>{selectedTicket.status}</StatusBadge></div>
              <div className="mt-3 space-y-2">{(selectedTicket.messages || []).map((message) => <div key={message.id} className="rounded-lg bg-slate-50 p-3"><p className="text-xs font-semibold text-slate-600">{message.senderName}</p><p className="mt-1 whitespace-pre-wrap text-sm">{message.messageBody}</p></div>)}</div>
              {!['RESOLVED','CLOSED'].includes(selectedTicket.status) && <form onSubmit={handleReply} className="mt-3 flex gap-2"><input aria-label="Reply to support ticket" value={replyBody} onChange={(event)=>setReplyBody(event.target.value)} minLength={2} maxLength={2000} className="min-w-0 flex-1 rounded-lg border border-slate-300 px-3 py-2 text-sm" placeholder="Reply to Operations"/><Button type="submit" disabled={replyBusy||replyBody.trim().length<2}>Reply</Button></form>}
            </article>
          )}
        </section>
      </div>
    </div>
  );
}
