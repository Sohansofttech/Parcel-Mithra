import { useState } from 'react';
import { CheckCircle2, HelpCircle, LifeBuoy, Send } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { TextInput } from '@/components/forms/TextInput';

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
  const [description, setDescription] = useState('');
  const [tickets, setTickets] = useState([]);
  const [submitted, setSubmitted] = useState(false);

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!description.trim()) return;
    setTickets((prev) => [
      {
        id: `SUP-${Date.now().toString().slice(-5)}`,
        category,
        bookingRef: bookingRef.trim(),
        description: description.trim(),
        createdAt: new Date().toLocaleString(),
      },
      ...prev,
    ]);
    setDescription('');
    setBookingRef('');
    setSubmitted(true);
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

            {submitted && (
              <div className="flex items-center gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-800">
                <CheckCircle2 className="h-4 w-4 text-emerald-600" />
                Issue logged locally for review.
              </div>
            )}

            <Button type="submit" size="sm">
              <Send className="h-4 w-4" />
              Submit Support Request
            </Button>
          </form>

          {tickets.length > 0 && (
            <div className="mt-5 space-y-2 border-t border-slate-100 pt-4">
              <p className="text-xs font-semibold text-slate-700">Submitted Requests</p>
              {tickets.map((t) => (
                <div key={t.id} className="rounded-lg border border-slate-200 p-3 text-xs">
                  <span className="font-mono font-bold text-slate-900">{t.id}</span> · {t.category}
                  <p className="mt-1 text-slate-600">{t.description}</p>
                </div>
              ))}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
