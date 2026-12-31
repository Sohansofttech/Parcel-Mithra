import { useCallback, useEffect, useState } from 'react';
import { HelpCircle, LifeBuoy, Send } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { customerSupportService } from '@/services/api/customerSupportService';
import { formatErrorMessage } from '@/utils/formatters';

const CATEGORIES = ['DELIVERY', 'PAYMENT', 'BOOKING', 'ACCOUNT', 'OTHER'];

const FAQS = [
  {
    q: 'What is the maximum parcel weight for two-wheeler delivery?',
    a: 'All Parcel-Mithra two-wheeler categories (Motorcycle, Scooter, Electric Two-Wheeler) support parcels up to 50 kg.',
  },
  {
    q: 'When can I cancel a booking?',
    a: 'You can cancel a booking from My Bookings while it is in REQUESTED or SEARCHING_DRIVER status before driver assignment.',
  },
  {
    q: 'How are Razorpay payments verified?',
    a: 'Payments are verified on the Spring Boot backend using Razorpay signature verification before updating booking payment status.',
  },
];

export function CustomerSupportPage() {
  const [tickets, setTickets] = useState([]);
  const [selected, setSelected] = useState(null);
  const [category, setCategory] = useState(CATEGORIES[0]);
  const [bookingNumber, setBookingNumber] = useState('');
  const [subject, setSubject] = useState('');
  const [description, setDescription] = useState('');
  const [reply, setReply] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      setTickets(await customerSupportService.list());
    } catch (requestError) {
      setError(formatErrorMessage(requestError));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  async function createTicket(event) {
    event.preventDefault();
    setBusy(true);
    setError('');
    try {
      const created = await customerSupportService.create({
        category,
        bookingNumber: bookingNumber.trim() || null,
        subject: subject.trim(),
        description: description.trim(),
      });
      setTickets((previous) => [created, ...previous]);
      setSubject('');
      setDescription('');
      setBookingNumber('');
      setSelected(created);
    } catch (requestError) {
      setError(formatErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  async function openTicket(ticket) {
    setBusy(true);
    setError('');
    try {
      setSelected(await customerSupportService.detail(ticket.id));
    } catch (requestError) {
      setError(formatErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  async function sendReply(event) {
    event.preventDefault();
    if (!selected || !reply.trim()) return;
    setBusy(true);
    setError('');
    try {
      const updated = await customerSupportService.reply(selected.id, reply.trim());
      setSelected(updated);
      setReply('');
      await load();
    } catch (requestError) {
      setError(formatErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="space-y-6">
      <header>
        <h1 className="font-display text-2xl font-bold text-slate-900">Customer Support</h1>
        <p className="mt-1 text-sm text-slate-600">
          Browse quick answers, create a ticket, follow the conversation, and reply while it is open.
        </p>
      </header>
      {error && (
        <p role="alert" className="rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-700">
          {error}
        </p>
      )}
      <div className="grid gap-5 xl:grid-cols-[minmax(300px,0.85fr)_minmax(0,1.15fr)]">
        <form onSubmit={createTicket} className="space-y-4 rounded-xl border border-slate-200 bg-white p-5">
          <h2 className="flex items-center gap-2 font-semibold text-slate-900">
            <LifeBuoy className="h-4 w-4 text-brand-600" />
            Create support ticket
          </h2>
          <label className="block text-sm font-medium text-slate-700">
            Category
            <select
              value={category}
              onChange={(event) => setCategory(event.target.value)}
              className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2"
            >
              {CATEGORIES.map((item) => (
                <option key={item}>{item}</option>
              ))}
            </select>
          </label>
          <label className="block text-sm font-medium text-slate-700">
            Booking number (optional)
            <input
              value={bookingNumber}
              onChange={(event) => setBookingNumber(event.target.value)}
              maxLength={32}
              className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2"
            />
          </label>
          <label className="block text-sm font-medium text-slate-700">
            Subject
            <input
              required
              minLength={4}
              maxLength={200}
              value={subject}
              onChange={(event) => setSubject(event.target.value)}
              className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2"
            />
          </label>
          <label className="block text-sm font-medium text-slate-700">
            Description
            <textarea
              required
              minLength={10}
              maxLength={4000}
              rows={4}
              value={description}
              onChange={(event) => setDescription(event.target.value)}
              className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2"
            />
          </label>
          <Button type="submit" disabled={busy} className="w-full">
            {busy ? 'Submitting…' : 'Submit ticket'}
          </Button>
        </form>
        <section className="space-y-3">
          <h2 className="font-semibold text-slate-900">My tickets</h2>
          {loading ? (
            <LoadingState label="Loading support tickets…" />
          ) : tickets.length === 0 ? (
            <EmptyState
              icon={LifeBuoy}
              title="No support tickets yet"
              description="Tickets you submit will appear here."
            />
          ) : (
            <div className="space-y-2">
              {tickets.map((ticket) => (
                <button
                  key={ticket.id}
                  type="button"
                  onClick={() => openTicket(ticket)}
                  className="w-full rounded-xl border border-slate-200 bg-white p-4 text-left hover:border-brand-300"
                >
                  <div className="flex justify-between gap-3">
                    <span className="font-semibold text-slate-900">{ticket.subject}</span>
                    <StatusBadge
                      tone={ticket.status === 'RESOLVED' || ticket.status === 'CLOSED' ? 'success' : 'warning'}
                    >
                      {ticket.status}
                    </StatusBadge>
                  </div>
                  <div className="mt-1 text-xs text-slate-500">
                    {ticket.ticketNumber} · {ticket.bookingNumber || 'No booking linked'}
                  </div>
                </button>
              ))}
            </div>
          )}
          {selected && (
            <article className="rounded-xl border border-slate-200 bg-white p-5">
              <div className="flex items-start justify-between gap-3">
                <div>
                  <h3 className="font-semibold text-slate-900">{selected.subject}</h3>
                  <p className="mt-1 text-xs text-slate-500">
                    {selected.ticketNumber} · {selected.category} · {selected.bookingNumber || 'No booking linked'}
                  </p>
                </div>
                <StatusBadge
                  tone={selected.status === 'RESOLVED' || selected.status === 'CLOSED' ? 'success' : 'warning'}
                >
                  {selected.status}
                </StatusBadge>
              </div>
              <p className="mt-4 whitespace-pre-wrap text-sm text-slate-700">{selected.description}</p>
              <div className="mt-4 space-y-2">
                {(selected.messages || []).map((message) => (
                  <div key={message.id} className="rounded-lg bg-slate-50 p-3">
                    <p className="text-xs font-semibold text-slate-600">{message.senderName}</p>
                    <p className="mt-1 whitespace-pre-wrap text-sm">{message.messageBody}</p>
                  </div>
                ))}
              </div>
              {!['RESOLVED', 'CLOSED'].includes(selected.status) && (
                <form onSubmit={sendReply} className="mt-4 flex gap-2">
                  <input
                    aria-label="Reply to support ticket"
                    value={reply}
                    onChange={(event) => setReply(event.target.value)}
                    minLength={2}
                    maxLength={2000}
                    className="min-w-0 flex-1 rounded-lg border border-slate-300 px-3 py-2 text-sm"
                    placeholder="Write a reply"
                  />
                  <Button type="submit" disabled={busy || reply.trim().length < 2}>
                    <Send className="h-4 w-4" />
                    Reply
                  </Button>
                </form>
              )}
            </article>
          )}
        </section>
      </div>

      <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex items-center gap-2.5">
          <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-600">
            <HelpCircle className="h-4 w-4" />
          </span>
          <h2 className="font-display text-base font-bold text-slate-900">Frequently Asked Questions</h2>
        </div>
        <div className="mt-4 grid gap-3 md:grid-cols-3">
          {FAQS.map((item) => (
            <div key={item.q} className="rounded-xl border border-slate-200 bg-slate-50/50 p-4">
              <p className="text-sm font-semibold text-slate-900">{item.q}</p>
              <p className="mt-1 text-xs leading-relaxed text-slate-600">{item.a}</p>
            </div>
          ))}
        </div>
      </section>
    </div>
  );
}
