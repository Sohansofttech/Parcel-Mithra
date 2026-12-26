import { useState } from 'react';
import { Button } from '@/components/common/Button';

const DECLINE_REASONS = [
  'Too far from my current Bengaluru zone',
  'Parcel dimensions or weight unsuitable for two-wheeler',
  'Low battery / fuel refilling needed',
  'Ending duty shift shortly',
  'Other',
];

export function DeclineOfferModal({
  offer,
  submitting = false,
  onCancel,
  onConfirm,
}) {
  const [selectedReason, setSelectedReason] = useState(DECLINE_REASONS[0]);
  const [customNote, setCustomNote] = useState('');

  if (!offer) {
    return null;
  }

  const handleSubmit = (event) => {
    event.preventDefault();
    const finalReason =
      selectedReason === 'Other' && customNote.trim()
        ? customNote.trim()
        : selectedReason;
    onConfirm(offer.id, finalReason);
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="decline-offer-title"
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4"
    >
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-md space-y-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-xl"
      >
        <div>
          <h3
            id="decline-offer-title"
            className="font-display text-lg font-bold text-slate-900"
          >
            Decline Offer {offer.bookingNumber}?
          </h3>
          <p className="mt-1 text-xs text-slate-500">
            Select a reason so dispatch can route this parcel to another nearby two-wheeler partner.
          </p>
        </div>

        <div className="space-y-2">
          {DECLINE_REASONS.map((reason) => (
            <label
              key={reason}
              className="flex cursor-pointer items-center gap-2.5 rounded-lg border border-slate-200 px-3 py-2 text-xs text-slate-700 hover:bg-slate-50"
            >
              <input
                type="radio"
                name="decline-reason"
                value={reason}
                checked={selectedReason === reason}
                onChange={() => setSelectedReason(reason)}
                className="h-3.5 w-3.5 text-brand-600 focus:ring-brand-500"
              />
              <span>{reason}</span>
            </label>
          ))}
        </div>

        {selectedReason === 'Other' && (
          <div>
            <label
              htmlFor="decline-custom-note"
              className="block text-xs font-medium text-slate-700"
            >
              Optional note
            </label>
            <textarea
              id="decline-custom-note"
              rows={2}
              value={customNote}
              onChange={(e) => setCustomNote(e.target.value)}
              placeholder="Share brief reason…"
              className="mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2 text-xs text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
            />
          </div>
        )}

        <div className="flex justify-end gap-2 pt-2">
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={onCancel}
            disabled={submitting}
          >
            Keep Offer
          </Button>
          <Button type="submit" variant="secondary" size="sm" disabled={submitting}>
            {submitting ? 'Declining…' : 'Confirm Decline'}
          </Button>
        </div>
      </form>
    </div>
  );
}
