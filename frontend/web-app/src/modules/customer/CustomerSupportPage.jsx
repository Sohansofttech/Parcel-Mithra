import { useEffect, useState } from 'react';
import { AlertCircle, CheckCircle2, HelpCircle, LifeBuoy, Send } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { TextInput } from '@/components/forms/TextInput';
import { customerService } from '@/services/api/customerService';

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
  const [category, setCategory] = useState('BOOKING');
  const [bookingRef, setBookingRef] = useState('');
  const [subject, setSubject] = useState('');
  const [description, setDescription] = useState('');
  const [tickets, setTickets] = useState([]);
  const [loadingTickets, setLoadingTickets] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    setLoadingTickets(true);
    customerService
      .listSupportTickets()
      .then((res) => {
        if (active) {
          setTickets(Array.isArray(res?.data) ? res.data : []);
        }
      })
      .catch((err) => {
        if (active) {
          setError(err?.response?.data?.message || err?.message || 'Unable to load support tickets.');
        }
      })
      .finally(() => {
        if (active) {
          setLoadingTickets(false);
        }
      });
    return () => {
      active = false;
    };
  }, []);

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!description.trim()) return;
    setSubmitting(true);
    setSubmitted(false);
    setError('');
    try {
      const res = await customerService.createSupportTicket({
        category,
        bookingNumber: bookingRef.trim() || null,
        subject: subject.trim() || null,
        description: description.trim(),
      });
      if (res?.data) {
        setTickets((prev) => [res.data, ...prev]);
      }
      setSubject('');
      setDescription('');
      setBookingRef('');
      setSubmitted(true);
    } catch (err) {
      setError(
        err?.response?.data?.message || err?.message || 'Unable to submit support request.'
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="rounded-xl border border-slate-200 bg-white p-6">
        <div className="flex items-center gap-2">
          <LifeBuoy className="h-5 w-5 text-brand-600" />
          <h2 className="font-display text-lg font-bold text-slate-900">Help &amp; Customer Support</h2>
        </div>
        <p className="mt-1 text-sm text-slate-600">
          Browse frequently asked questions or report an issue with a booking or payment.
        </p>
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center gap-2.5">
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-600">
              <HelpCircle className="h-4 w-4" />
            </span>
            <h3 className="font-display text-base font-bold text-slate-900">Frequently Asked Questions</h3>
          </div>
          <div className="mt-4 space-y-3">
            {FAQS.map((item) => (
              <div key={item.q} className="rounded-xl border border-slate-200 bg-slate-50/50 p-4">
                <p className="text-sm font-semibold text-slate-900">{item.q}</p>
                <p className="mt-1 text-xs leading-relaxed text-slate-600">{item.a}</p>
              </div>
            ))}
          </div>
        </section>

        <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="font-display text-base font-bold text-slate-900">Report an Issue</h3>
          <form onSubmit={handleSubmit} className="mt-4 space-y-4">
            <div>
              <label htmlFor="support-cat" className="mb-1.5 block text-sm font-medium text-slate-700">
                Support Topic
              </label>
              <select
                id="support-cat"
                value={category}
                onChange={(e) => setCategory(e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900"
              >
                <option value="BOOKING">Booking-related Support</option>
                <option value="PAYMENT">Payment &amp; Receipt Support</option>
                <option value="DELIVERY">Delivery / Driver Issue</option>
              </select>
            </div>
            <TextInput
              id="support-ref"
              label="Booking Number (Optional)"
              placeholder="e.g. PM-2026-1001"
              value={bookingRef}
              onChange={(e) => setBookingRef(e.target.value)}
            />
            <TextInput
              id="support-subject"
              label="Subject (Optional)"
              placeholder="Short summary of your issue"
              value={subject}
              onChange={(e) => setSubject(e.target.value)}
            />
            <div>
              <label htmlFor="support-desc" className="mb-1.5 block text-sm font-medium text-slate-700">
                Issue Details
              </label>
              <textarea
                id="support-desc"
                rows={4}
                required
                placeholder="Describe your booking or payment issue…"
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
              />
            </div>

            {error && (
              <div className="flex items-center gap-2 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-800">
                <AlertCircle className="h-4 w-4 text-rose-600" />
                {error}
              </div>
            )}

            {submitted && (
              <div className="flex items-center gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-800">
                <CheckCircle2 className="h-4 w-4 text-emerald-600" />
                Support ticket created and saved for our support team.
              </div>
            )}

            <Button type="submit" size="sm" disabled={submitting}>
              <Send className="h-4 w-4" />
              {submitting ? 'Submitting…' : 'Submit Support Request'}
            </Button>
          </form>

          {loadingTickets ? (
            <p className="mt-5 border-t border-slate-100 pt-4 text-xs text-slate-500">
              Loading your support tickets…
            </p>
          ) : (
            tickets.length > 0 && (
              <div className="mt-5 space-y-2 border-t border-slate-100 pt-4">
                <p className="text-xs font-semibold text-slate-700">Submitted Support Tickets</p>
                {tickets.map((t) => (
                  <div key={t.id} className="rounded-lg border border-slate-200 p-3 text-xs">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div>
                        <span className="font-mono font-bold text-slate-900">
                          {t.ticketNumber || t.id}
                        </span>{' '}
                        · {t.category}
                        {t.bookingNumber && (
                          <span className="ml-1 text-slate-500">· {t.bookingNumber}</span>
                        )}
                      </div>
                      {t.status && (
                        <StatusBadge
                          tone={
                            t.status === 'RESOLVED' || t.status === 'CLOSED'
                              ? 'success'
                              : t.status === 'IN_PROGRESS'
                                ? 'warning'
                                : 'info'
                          }
                        >
                          {t.status}
                        </StatusBadge>
                      )}
                    </div>
                    {t.subject && <p className="mt-1 font-semibold text-slate-800">{t.subject}</p>}
                    <p className="mt-1 text-slate-600">{t.description}</p>
                    {t.resolutionNotes && (
                      <p className="mt-1 rounded bg-emerald-50 px-2 py-1 text-[11px] text-emerald-800">
                        Resolution: {t.resolutionNotes}
                      </p>
                    )}
                  </div>
                ))}
              </div>
            )
          )}
        </section>
      </div>
    </div>
  );
}
