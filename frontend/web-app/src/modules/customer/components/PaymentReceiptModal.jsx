import { useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  ArrowLeft,
  Bike,
  Calendar,
  CheckCircle2,
  Clock,
  CreditCard,
  Download,
  FileText,
  Hash,
  MapPin,
  Printer,
  User,
  X,
  XCircle,
} from 'lucide-react';
import logoUrl from '@/assets/parcel-mithra-logo.png';
import { Button } from '@/components/common/Button';
import { ROUTES } from '@/constants/appConstants';
import { getStopAddress } from '@/modules/customer/utils/bookingHelpers';
import { formatCurrencyINR, formatDateTime } from '@/utils/formatters';

function resolveReceiptStatus(rawStatus, isDemo, method) {
  const normalized = String(rawStatus || '').trim().toUpperCase();
  const normalizedMethod = String(method || '').trim().toUpperCase();
  if (isDemo || normalized === 'DEMO_SIMULATED') {
    return {
      label: 'DEMO (SIMULATED)',
      thankYou: 'Local preview simulated receipt — not a real payment transaction.',
      badgeClass: 'border-blue-200 bg-blue-50 text-[#1E6BFF]',
      bannerClass: 'border-blue-200 bg-blue-50/70 text-[#0B1F4B]',
      Icon: Clock,
    };
  }
  if (['CAPTURED', 'VERIFIED', 'PAID', 'SUCCESS', 'SUCCESSFUL'].includes(normalized)) {
    return {
      label: 'SUCCESSFUL',
      thankYou: 'Thank you for choosing Parcel-Mithra! Your payment has been confirmed.',
      badgeClass: 'border-emerald-200 bg-emerald-50 text-emerald-700',
      bannerClass: 'border-emerald-200 bg-emerald-50/70 text-emerald-900',
      Icon: CheckCircle2,
    };
  }
  if (['FAILED', 'CANCELLED', 'DECLINED'].includes(normalized)) {
    return {
      label: 'FAILED',
      thankYou: 'This payment could not be completed. Please retry from Pending Payments.',
      badgeClass: 'border-rose-200 bg-rose-50 text-rose-700',
      bannerClass: 'border-rose-200 bg-rose-50/70 text-rose-900',
      Icon: XCircle,
    };
  }
  if (normalizedMethod === 'CASH_ON_DELIVERY') {
    return {
      label: 'PENDING',
      thankYou: 'Cash on Delivery selected — payment is pending confirmation upon collection at drop-off.',
      badgeClass: 'border-amber-200 bg-amber-50 text-amber-800',
      bannerClass: 'border-amber-200 bg-amber-50/70 text-amber-900',
      Icon: Clock,
    };
  }
  return {
    label: 'PENDING',
    thankYou: 'Your payment is currently pending confirmation.',
    badgeClass: 'border-amber-200 bg-amber-50 text-amber-800',
    bannerClass: 'border-amber-200 bg-amber-50/70 text-amber-900',
    Icon: Clock,
  };
}

function buildReceiptNumber(transaction, booking) {
  const ref = booking?.bookingNumber || transaction?.bookingNumber;
  if (ref) return `RCPT-${ref}`;
  const rawId = String(transaction?.paymentId || transaction?.id || '');
  return rawId ? `RCPT-${rawId.slice(0, 8).toUpperCase()}` : 'RCPT-PENDING';
}

export function PaymentReceiptModal({ transaction, booking = null, customer = null, onClose }) {
  const navigate = useNavigate();

  useEffect(() => {
    if (!transaction) return undefined;
    const handleKeyDown = (e) => {
      if (e.key === 'Escape') onClose?.();
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [transaction, onClose]);

  if (!transaction) return null;

  const paymentMethod = transaction.paymentMethod || transaction.method || (transaction.razorpayOrderId ? 'RAZORPAY' : '—');
  const statusMeta = resolveReceiptStatus(transaction.status, Boolean(transaction.isDemo), paymentMethod);
  const StatusIcon = statusMeta.Icon;

  const receiptNumber = buildReceiptNumber(transaction, booking);
  const paymentRef =
    transaction.razorpayPaymentId || transaction.paymentId || transaction.id || 'Not assigned';
  const bookingRef =
    booking?.bookingNumber || transaction.bookingNumber || transaction.bookingId || '—';
  const paidTimestamp = transaction.paidAt || transaction.createdAt;
  const totalAmount = Number(transaction.amountInr ?? booking?.quotedAmountInr ?? 0);

  const pickupAddress = booking?.stops?.length ? getStopAddress(booking.stops, 'PICKUP') : '—';
  const dropAddress = booking?.stops?.length ? getStopAddress(booking.stops, 'DROP') : '—';
  const bookingDate = booking?.createdAt || transaction.createdAt;
  const vehicleType = booking?.vehicleCategory || '—';
  const customerName = customer?.fullName || booking?.customerName || '—';

  const fare = booking?.fareBreakdown || null;
  const baseFare = fare?.baseFareInr != null ? Number(fare.baseFareInr) : null;
  const distanceCharge = fare?.distanceFareInr != null ? Number(fare.distanceFareInr) : null;
  const additionalCharges = fare
    ? Number(fare.waitingChargeInr || 0) +
      Number(fare.surgeChargeInr || 0) +
      Number(fare.minimumFareAdjustmentInr || 0)
    : 0;
  const discount = fare?.discountInr != null ? Number(fare.discountInr) : 0;
  const taxes = fare?.taxInr != null ? Number(fare.taxInr) : null;

  const triggerPdfOrPrint = () => {
    const prevTitle = document.title;
    document.title = `Parcel-Mithra-Receipt-${bookingRef}`;
    window.print();
    window.setTimeout(() => {
      document.title = prevTitle;
    }, 300);
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="pm-receipt-title"
      className="fixed inset-0 z-50 flex items-start justify-center overflow-y-auto bg-slate-900/50 p-3 backdrop-blur-xs sm:p-6 print:static print:bg-white print:p-0"
    >
      <style>{`
        @media print {
          body * { visibility: hidden !important; }
          #pm-printable-receipt, #pm-printable-receipt * { visibility: visible !important; }
          #pm-printable-receipt {
            position: absolute !important;
            left: 0 !important;
            top: 0 !important;
            width: 100% !important;
            max-width: 100% !important;
            box-shadow: none !important;
            border: none !important;
            margin: 0 !important;
          }
          .pm-receipt-no-print { display: none !important; }
        }
      `}</style>

      <div
        id="pm-printable-receipt"
        className="my-4 w-full max-w-2xl overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xl print:my-0"
      >
        {/* Top Brand Header */}
        <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-200 bg-gradient-to-r from-[#0B1F4B] to-[#1E6BFF] px-6 py-5 text-white">
          <div className="flex items-center gap-3">
            <img
              src={logoUrl}
              alt="Parcel-Mithra logo"
              className="h-11 w-11 rounded-xl bg-white p-1 object-contain"
            />
            <div>
              <p className="font-display text-base font-bold tracking-wide">PARCEL-MITHRA</p>
              <p className="text-[11px] text-blue-100">Picked up. Delivered. Simplified.</p>
            </div>
          </div>
          <div className="flex items-center gap-3">
            <div className="text-right">
              <h2 id="pm-receipt-title" className="font-display text-sm font-bold tracking-widest">
                PAYMENT RECEIPT
              </h2>
              <p className="font-mono text-xs text-blue-100">{receiptNumber}</p>
            </div>
            {onClose && (
              <button
                type="button"
                onClick={onClose}
                aria-label="Close receipt"
                className="pm-receipt-no-print rounded-lg p-1.5 text-white/80 transition hover:bg-white/15 hover:text-white"
              >
                <X className="h-4 w-4" />
              </button>
            )}
          </div>
        </div>

        <div className="space-y-5 p-6">
          {/* Status & Thank-you Banner */}
          <div className={`flex flex-wrap items-center justify-between gap-3 rounded-xl border px-4 py-3.5 ${statusMeta.bannerClass}`}>
            <div className="flex items-center gap-2.5">
              <StatusIcon className="h-5 w-5 shrink-0" />
              <p className="text-xs font-medium sm:text-sm">{statusMeta.thankYou}</p>
            </div>
            <span className={`inline-flex items-center rounded-full border px-3 py-1 text-[11px] font-bold tracking-wide ${statusMeta.badgeClass}`}>
              {statusMeta.label}
            </span>
          </div>

          {/* Payment Information */}
          <section className="rounded-xl border border-slate-200 bg-slate-50/50 p-4">
            <h3 className="mb-3 flex items-center gap-2 font-display text-xs font-bold uppercase tracking-wider text-[#0B1F4B]">
              <CreditCard className="h-4 w-4 text-[#1E6BFF]" />
              Payment Information
            </h3>
            <dl className="grid gap-3 text-xs sm:grid-cols-2">
              <div className="flex items-start gap-2">
                <FileText className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                <div>
                  <dt className="text-slate-500">Receipt Number</dt>
                  <dd className="font-mono font-semibold text-slate-900">{receiptNumber}</dd>
                </div>
              </div>
              <div className="flex items-start gap-2">
                <Hash className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                <div className="min-w-0">
                  <dt className="text-slate-500">Payment / Transaction ID</dt>
                  <dd className="truncate font-mono font-semibold text-slate-900">{paymentRef}</dd>
                </div>
              </div>
              <div className="flex items-start gap-2">
                <FileText className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                <div>
                  <dt className="text-slate-500">Booking ID</dt>
                  <dd className="font-mono font-semibold text-slate-900">{bookingRef}</dd>
                </div>
              </div>
              <div className="flex items-start gap-2">
                <Calendar className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                <div>
                  <dt className="text-slate-500">Payment Date &amp; Time</dt>
                  <dd className="font-medium text-slate-900">{formatDateTime(paidTimestamp)}</dd>
                </div>
              </div>
              <div className="flex items-start gap-2">
                <CreditCard className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                <div>
                  <dt className="text-slate-500">Payment Method</dt>
                  <dd className="font-medium text-slate-900">{paymentMethod}</dd>
                </div>
              </div>
              <div className="flex items-start gap-2">
                <StatusIcon className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                <div>
                  <dt className="text-slate-500">Payment Status</dt>
                  <dd className="font-semibold text-slate-900">{statusMeta.label}</dd>
                </div>
              </div>
            </dl>
          </section>

          {/* Booking Details */}
          <section className="rounded-xl border border-slate-200 bg-white p-4">
            <h3 className="mb-3 flex items-center gap-2 font-display text-xs font-bold uppercase tracking-wider text-[#0B1F4B]">
              <Bike className="h-4 w-4 text-[#1E6BFF]" />
              Booking Details
            </h3>
            <dl className="grid gap-3 text-xs sm:grid-cols-2">
              <div className="flex items-start gap-2 sm:col-span-2">
                <MapPin className="mt-0.5 h-3.5 w-3.5 shrink-0 text-red-600" />
                <div>
                  <dt className="text-slate-500">Pickup Location</dt>
                  <dd className="font-medium text-slate-900">{pickupAddress}</dd>
                </div>
              </div>
              <div className="flex items-start gap-2 sm:col-span-2">
                <MapPin className="mt-0.5 h-3.5 w-3.5 shrink-0 text-red-600" />
                <div>
                  <dt className="text-slate-500">Delivery Location</dt>
                  <dd className="font-medium text-slate-900">{dropAddress}</dd>
                </div>
              </div>
              <div className="flex items-start gap-2">
                <Calendar className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                <div>
                  <dt className="text-slate-500">Booking Date</dt>
                  <dd className="font-medium text-slate-900">{formatDateTime(bookingDate)}</dd>
                </div>
              </div>
              <div className="flex items-start gap-2">
                <Bike className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                <div>
                  <dt className="text-slate-500">Vehicle Type</dt>
                  <dd className="font-medium text-slate-900">{vehicleType}</dd>
                </div>
              </div>
              <div className="flex items-start gap-2">
                <User className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                <div>
                  <dt className="text-slate-500">Customer Name</dt>
                  <dd className="font-medium text-slate-900">{customerName}</dd>
                </div>
              </div>
            </dl>
          </section>

          {/* Payment Breakdown */}
          <section className="rounded-xl border border-slate-200 bg-slate-50/50 p-4">
            <h3 className="mb-3 font-display text-xs font-bold uppercase tracking-wider text-[#0B1F4B]">
              Payment Breakdown
            </h3>
            <dl className="space-y-2 text-xs">
              <div className="flex justify-between text-slate-600">
                <dt>Base Fare</dt>
                <dd className="font-medium text-slate-900 tabular-nums">
                  {baseFare != null ? formatCurrencyINR(baseFare) : formatCurrencyINR(totalAmount)}
                </dd>
              </div>
              {distanceCharge != null && (
                <div className="flex justify-between text-slate-600">
                  <dt>Distance Charge</dt>
                  <dd className="font-medium text-slate-900 tabular-nums">
                    {formatCurrencyINR(distanceCharge)}
                  </dd>
                </div>
              )}
              {additionalCharges > 0 && (
                <div className="flex justify-between text-slate-600">
                  <dt>Additional Charges</dt>
                  <dd className="font-medium text-slate-900 tabular-nums">
                    {formatCurrencyINR(additionalCharges)}
                  </dd>
                </div>
              )}
              {discount > 0 && (
                <div className="flex justify-between text-emerald-700">
                  <dt>Discount</dt>
                  <dd className="font-medium tabular-nums">-{formatCurrencyINR(discount)}</dd>
                </div>
              )}
              {taxes != null && (
                <div className="flex justify-between text-slate-600">
                  <dt>Taxes &amp; GST</dt>
                  <dd className="font-medium text-slate-900 tabular-nums">
                    {formatCurrencyINR(taxes)}
                  </dd>
                </div>
              )}
              <div className="flex items-center justify-between border-t border-slate-200 pt-3">
                <dt className="font-display text-sm font-bold text-[#0B1F4B]">
                  {statusMeta.label === 'SUCCESSFUL' ? 'Total Amount Paid' : 'Total Amount'}
                </dt>
                <dd className="font-display text-xl font-extrabold text-[#0B1F4B] tabular-nums">
                  {formatCurrencyINR(totalAmount)}
                </dd>
              </div>
            </dl>
          </section>

          {/* Footer Actions */}
          <div className="pm-receipt-no-print flex flex-wrap items-center justify-between gap-2.5 border-t border-slate-200 pt-4">
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => {
                onClose?.();
                navigate(ROUTES.CUSTOMER_BOOKINGS);
              }}
            >
              <ArrowLeft className="h-3.5 w-3.5" />
              Back to My Bookings
            </Button>

            <div className="flex flex-wrap gap-2">
              <Button type="button" variant="outline" size="sm" onClick={triggerPdfOrPrint}>
                <Printer className="h-3.5 w-3.5" />
                Print Receipt
              </Button>
              <Button type="button" size="sm" onClick={triggerPdfOrPrint}>
                <Download className="h-3.5 w-3.5" />
                Download Receipt (PDF)
              </Button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
