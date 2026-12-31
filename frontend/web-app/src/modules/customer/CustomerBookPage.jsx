import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Bike,
  CheckCircle2,
  CreditCard,
  MapPin,
  PackagePlus,
  Route as RouteIcon,
  ShieldCheck,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { TextInput } from '@/components/forms/TextInput';
import { GoogleMapRoutePicker } from '@/components/maps/GoogleMapRoutePicker';
import { useCustomerPortal } from '@/modules/customer/context/CustomerPortalContext';
import { customerBookingService, haversineKm } from '@/services/customer/customerBookingService';
import { customerPaymentService } from '@/services/customer/customerPaymentService';
import { NOTIFICATION_EVENTS } from '@/services/customer/customerNotificationService';
import { integrationsConfig } from '@/services/integrations/integrationsConfig';
import {
  MAX_TWO_WHEELER_PAYLOAD_KG,
  ROUTES,
  TWO_WHEELER_CATEGORIES,
} from '@/constants/appConstants';

const DEMO_LOCATIONS = [
  {
    label: 'Indiranagar 100 Ft Rd',
    addressLine: '42, 100 Feet Road, Indiranagar, Bengaluru 560038',
    latitude: 12.978369,
    longitude: 77.640836,
  },
  {
    label: 'Koramangala 4th Block',
    addressLine: '80 Feet Road, Koramangala 4th Block, Bengaluru 560034',
    latitude: 12.935192,
    longitude: 77.62448,
  },
  {
    label: 'MG Road Metro',
    addressLine: 'MG Road Metro Station, Bengaluru 560001',
    latitude: 12.9756,
    longitude: 77.6066,
  },
  {
    label: 'Whitefield ITPL',
    addressLine: 'ITPL Main Road, Whitefield, Bengaluru 560066',
    latitude: 12.9855,
    longitude: 77.7364,
  },
];

const STEPS = [
  '1. Pickup',
  '2. Drop',
  '3. Route',
  '4. Vehicle',
  '5. Fare',
  '6. Contacts',
  '7. Review',
  '8. Payment',
  '9. Confirmed',
];

export function CustomerBookPage() {
  const { profile, addresses, addNotification, refreshAll, isLocalPreview } = useCustomerPortal();

  const [step, setStep] = useState(1);
  const [pickup, setPickup] = useState(() => {
    const def = addresses.find((a) => a.isDefault) || addresses[0];
    return def
      ? {
          addressLine: `${def.addressLine}, ${def.city}`,
          landmark: def.landmark || '',
          contactName: def.contactName || profile?.fullName || '',
          contactPhone: def.contactPhone || profile?.phone || '',
          latitude: def.latitude || 12.978369,
          longitude: def.longitude || 77.640836,
          googlePlaceId: def.googlePlaceId || '',
        }
      : {
          addressLine: DEMO_LOCATIONS[0].addressLine,
          landmark: '',
          contactName: profile?.fullName || '',
          contactPhone: profile?.phone || '',
          latitude: DEMO_LOCATIONS[0].latitude,
          longitude: DEMO_LOCATIONS[0].longitude,
          googlePlaceId: '',
        };
  });

  const [drop, setDrop] = useState({
    addressLine: DEMO_LOCATIONS[1].addressLine,
    landmark: '',
    contactName: '',
    contactPhone: '',
    latitude: DEMO_LOCATIONS[1].latitude,
    longitude: DEMO_LOCATIONS[1].longitude,
    googlePlaceId: '',
  });

  const [routeMetrics, setRouteMetrics] = useState(null);
  const [vehicleCategory, setVehicleCategory] = useState('SCOOTER');
  const [quote, setQuote] = useState(null);
  const [quoteDemo, setQuoteDemo] = useState(false);
  const [goodsDescription, setGoodsDescription] = useState('Parcel delivery');
  const [estimatedWeightKg, setEstimatedWeightKg] = useState('2.5');
  const [idempotencyKey, setIdempotencyKey] = useState(() =>
    typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
      ? crypto.randomUUID()
      : `pm-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
  );
  const [pendingCreatedBooking, setPendingCreatedBooking] = useState(null);
  const [confirmedBooking, setConfirmedBooking] = useState(null);
  const [paymentStatus, setPaymentStatus] = useState('PENDING');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    try {
      const rawDraft = sessionStorage.getItem('parcelMithraDraft');
      if (!rawDraft) return;
      const draft = JSON.parse(rawDraft);
      if (draft.pickup) setPickup((p) => ({ ...p, addressLine: draft.pickup }));
      if (draft.drop) setDrop((d) => ({ ...d, addressLine: draft.drop }));
      if (draft.description) setGoodsDescription(draft.description);
      if (draft.weight) setEstimatedWeightKg(String(draft.weight));
      if (draft.vehicle) setVehicleCategory(draft.vehicle);
      sessionStorage.removeItem('parcelMithraDraft');
    } catch {
      // Ignore malformed draft
    }
  }, []);

  useEffect(() => {
    const def = addresses.find((a) => a.isDefault) || addresses[0];
    setPickup((prev) => ({
      ...prev,
      contactName: prev.contactName || def?.contactName || profile?.fullName || '',
      contactPhone: prev.contactPhone || def?.contactPhone || profile?.phone || '',
    }));
  }, [addresses, profile]);

  const handleRouteComputed = useCallback((metrics) => {
    setRouteMetrics(metrics);
  }, []);

  const computedDistanceKm =
    routeMetrics?.distanceKm ||
    haversineKm(
      Number(pickup.latitude),
      Number(pickup.longitude),
      Number(drop.latitude),
      Number(drop.longitude)
    );
  const computedDurationMin =
    routeMetrics?.durationMin || Math.max(8, Math.round(computedDistanceKm * 3.4));

  const validateDistinctCoords = () => {
    if (!pickup.addressLine?.trim() || !drop.addressLine?.trim()) {
      setError('Both pickup and drop addresses are required.');
      return false;
    }
    if (
      Number(pickup.latitude) === Number(drop.latitude) &&
      Number(pickup.longitude) === Number(drop.longitude)
    ) {
      setError('Pickup and drop locations must be different.');
      return false;
    }
    setError('');
    return true;
  };

  const fetchQuoteAndAdvance = async (nextStep) => {
    if (!validateDistinctCoords()) return;
    setBusy(true);
    setError('');
    try {
      const res = await customerBookingService.createQuote({
        pickupLatitude: pickup.latitude,
        pickupLongitude: pickup.longitude,
        dropLatitude: drop.latitude,
        dropLongitude: drop.longitude,
        vehicleCategory,
        distanceKmOverride: routeMetrics?.distanceKm,
      });
      setQuote(res.data);
      setQuoteDemo(res.isDemo);
      setPendingCreatedBooking(null);
      setIdempotencyKey(
        typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
          ? crypto.randomUUID()
          : `pm-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
      );
      setStep(nextStep);
    } catch (err) {
      setError(err?.response?.data?.message || err.message || 'Could not calculate fare quote.');
    } finally {
      setBusy(false);
    }
  };

  const validateContactsAndParcel = () => {
    if (!pickup.contactName?.trim() || !pickup.contactPhone?.trim()) {
      setError('Sender name and phone are required.');
      return false;
    }
    if (!drop.contactName?.trim() || !drop.contactPhone?.trim()) {
      setError('Receiver name and phone are required.');
      return false;
    }
    const weight = Number(estimatedWeightKg);
    if (Number.isNaN(weight) || weight <= 0 || weight > MAX_TWO_WHEELER_PAYLOAD_KG) {
      setError(`Parcel weight must be between 0.1 and ${MAX_TWO_WHEELER_PAYLOAD_KG} kg.`);
      return false;
    }
    setError('');
    return true;
  };

  const finalizeBooking = async (payMode) => {
    setBusy(true);
    setError('');
    try {
      let booking = pendingCreatedBooking;
      if (!booking) {
        const res = await customerBookingService.createBooking(
          {
            quoteId: quote.quoteId,
            vehicleCategory,
            pickup: {
              addressLine: pickup.addressLine.trim(),
              landmark: pickup.landmark?.trim() || null,
              contactName: pickup.contactName.trim(),
              contactPhone: pickup.contactPhone.trim(),
              latitude: Number(pickup.latitude),
              longitude: Number(pickup.longitude),
              googlePlaceId: pickup.googlePlaceId || null,
            },
            drop: {
              addressLine: drop.addressLine.trim(),
              landmark: drop.landmark?.trim() || null,
              contactName: drop.contactName.trim(),
              contactPhone: drop.contactPhone.trim(),
              latitude: Number(drop.latitude),
              longitude: Number(drop.longitude),
              googlePlaceId: drop.googlePlaceId || null,
            },
            goodsDescription: goodsDescription.trim(),
            estimatedWeightKg: Number(estimatedWeightKg),
            idempotencyKey,
            paymentStatus: payMode === 'DEMO_PAY' ? 'PAID' : 'PENDING',
          },
          quote
        );
        booking = res.data;
        setPendingCreatedBooking(booking);
      }

      if (payMode === 'RAZORPAY') {
        if (isLocalPreview || booking?.bookingId?.startsWith('demo-')) {
          await customerPaymentService.recordDemoPreviewPayment({
            bookingId: booking.bookingId,
            bookingNumber: booking.bookingNumber,
            amountInr: quote.estimatedTotalInr,
          });
          setPaymentStatus('DEMO_SIMULATED');
          setConfirmedBooking({ ...booking, isDemo: true });
          setPendingCreatedBooking(null);
          setStep(9);
          await refreshAll();
          return;
        }
        const order = await customerPaymentService.createOrder({
          bookingId: booking.bookingId,
          amountInr: quote.estimatedTotalInr,
        });
        await customerPaymentService.openRazorpayCheckout({
          order: { ...order, bookingNumber: booking.bookingNumber },
          customer: profile,
          onSuccess: async () => {
            setPaymentStatus('PAID');
            addNotification?.({
              eventType: NOTIFICATION_EVENTS.PAYMENT_SUCCESS,
              category: 'PAYMENT',
              bookingId: booking.bookingId,
              bookingNumber: booking.bookingNumber,
              title: 'Payment successful',
              description: `INR ${Number(quote.estimatedTotalInr).toFixed(2)} verified for ${booking.bookingNumber}.`,
            });
            setConfirmedBooking(booking);
            setPendingCreatedBooking(null);
            setStep(9);
            await refreshAll();
          },
          onFailure: (payErr) => {
            setPaymentStatus('FAILED');
            addNotification?.({
              eventType: NOTIFICATION_EVENTS.PAYMENT_FAILED,
              category: 'PAYMENT',
              bookingId: booking.bookingId,
              bookingNumber: booking.bookingNumber,
              title: 'Payment failed',
              description: payErr.message || 'Razorpay payment could not be completed.',
            });
            setError(
              `${payErr.message || 'Payment failed.'} Booking ${booking.bookingNumber} is saved — retry Razorpay or select Cash on Delivery.`
            );
            setBusy(false);
          },
          onDismiss: () => {
            setError(
              `Checkout was closed before payment completed. Booking ${booking.bookingNumber} is saved — click Pay Online to retry or select Cash on Delivery.`
            );
            setBusy(false);
          },
        });
        return;
      }

      if (payMode === 'COD') {
        await customerPaymentService.recordCashOnDelivery({ bookingId: booking.bookingId });
        setPaymentStatus('CASH_ON_DELIVERY');
      } else {
        setPaymentStatus('PENDING');
      }

      addNotification?.({
        eventType: NOTIFICATION_EVENTS.BOOKING_CREATED,
        category: 'BOOKING',
        bookingId: booking.bookingId,
        bookingNumber: booking.bookingNumber,
        title: 'Booking created',
        description: `Booking ${booking.bookingNumber} created (${booking.estimatedDistanceKm} km).`,
      });
      setConfirmedBooking(booking);
      setPendingCreatedBooking(null);
      setStep(9);
      await refreshAll();
    } catch (err) {
      setError(err?.response?.data?.message || err.message || 'Unable to create booking.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      {(quoteDemo || confirmedBooking?.isDemo) && !isLocalPreview && (
        <DemoDataBanner endpoint="POST /api/v1/customers/quotes & /customers/bookings" />
      )}

      {/* 9-Step Progress Header */}
      <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-50 text-brand-600">
              <Bike className="h-5 w-5" />
            </div>
            <div>
              <h2 className="font-display text-lg font-bold text-slate-900">
                Book a Two-Wheeler Delivery
              </h2>
              <p className="text-xs text-slate-500">
                Fast Bengaluru parcel delivery up to {MAX_TWO_WHEELER_PAYLOAD_KG} kg
              </p>
            </div>
          </div>
          <StatusBadge tone="info">Step {step} of 9</StatusBadge>
        </div>
        <div className="mt-4 grid grid-cols-3 gap-1.5 sm:grid-cols-9">
          {STEPS.map((label, idx) => {
            const num = idx + 1;
            const active = num === step;
            const done = num < step;
            return (
              <div
                key={label}
                className={`rounded-lg px-2 py-2 text-center text-[10px] font-semibold transition ${
                  active
                    ? 'bg-brand-600 text-white shadow-sm'
                    : done
                      ? 'bg-emerald-50 text-emerald-700'
                      : 'bg-slate-100 text-slate-500'
                }`}
              >
                {label}
              </div>
            );
          })}
        </div>
      </div>

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          {error}
        </div>
      )}

      {/* Steps 1 & 2: Pickup & Drop with Google Maps */}
      {(step === 1 || step === 2) && (
        <div className="space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center gap-2.5">
            <span className="flex h-6 w-6 items-center justify-center rounded-full bg-rose-600 text-xs font-bold text-white">
              {step === 1 ? 'P' : 'D'}
            </span>
            <h3 className="font-display text-base font-bold text-slate-900">
              {step === 1 ? 'Step 1: Select Pickup Location' : 'Step 2: Select Drop Location'}
            </h3>
          </div>

          <GoogleMapRoutePicker
            pickup={pickup}
            drop={drop}
            activePinMode={step === 1 ? 'pickup' : 'drop'}
            onSelectPickup={(loc) => setPickup((p) => ({ ...p, ...loc }))}
            onSelectDrop={(loc) => setDrop((d) => ({ ...d, ...loc }))}
            onRouteComputed={handleRouteComputed}
          />

          {/* Saved & Preset Quick Chips */}
          <div>
            <p className="mb-2 text-xs font-semibold text-slate-600">
              Quick-fill {step === 1 ? 'Pickup' : 'Drop'} from Saved / Bengaluru Presets:
            </p>
            <div className="flex flex-wrap gap-2">
              {addresses.map((a) => (
                <button
                  key={a.id}
                  type="button"
                  onClick={() => {
                    const patch = {
                      addressLine: `${a.addressLine}, ${a.city}`,
                      landmark: a.landmark || '',
                      contactName: a.contactName || '',
                      contactPhone: a.contactPhone || '',
                      latitude: a.latitude,
                      longitude: a.longitude,
                    };
                    if (step === 1) setPickup((p) => ({ ...p, ...patch }));
                    else setDrop((d) => ({ ...d, ...patch }));
                  }}
                  className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-medium text-slate-700 hover:border-brand-400 hover:bg-brand-50"
                >
                  {a.label}
                </button>
              ))}
              {DEMO_LOCATIONS.map((loc) => (
                <button
                  key={loc.label}
                  type="button"
                  onClick={() => {
                    if (step === 1) setPickup((p) => ({ ...p, ...loc }));
                    else setDrop((d) => ({ ...d, ...loc }));
                  }}
                  className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-600 hover:border-brand-400"
                >
                  {loc.label}
                </button>
              ))}
            </div>
          </div>

          <TextInput
            id={step === 1 ? 'pickup-address' : 'drop-address'}
            label={step === 1 ? 'Pickup Address' : 'Drop Address'}
            value={step === 1 ? pickup.addressLine : drop.addressLine}
            onChange={(e) =>
              step === 1
                ? setPickup((p) => ({ ...p, addressLine: e.target.value }))
                : setDrop((d) => ({ ...d, addressLine: e.target.value }))
            }
            required
          />

          <div className="flex justify-between gap-3">
            {step === 2 ? (
              <Button type="button" variant="outline" onClick={() => setStep(1)}>
                Back to Pickup
              </Button>
            ) : (
              <span />
            )}
            <Button
              type="button"
              onClick={() => {
                if (step === 1) setStep(2);
                else if (validateDistinctCoords()) setStep(3);
              }}
            >
              {step === 1 ? 'Next: Drop Location' : 'Next: View Route & Distance'}
            </Button>
          </div>
        </div>
      )}

      {/* Step 3: Route & Distance */}
      {step === 3 && (
        <div className="space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
            <RouteIcon className="h-5 w-5 text-brand-600" />
            Step 3: Route &amp; Distance Summary
          </h3>
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="rounded-xl border border-slate-200 bg-slate-50/50 p-4">
              <div className="flex items-center gap-2">
                <span className="flex h-5 w-5 items-center justify-center rounded-full bg-rose-600 text-[10px] font-bold text-white">
                  P
                </span>
                <p className="text-xs font-semibold uppercase text-slate-700">Pickup</p>
              </div>
              <p className="mt-2 text-sm font-medium text-slate-900">{pickup.addressLine}</p>
            </div>
            <div className="rounded-xl border border-slate-200 bg-slate-50/50 p-4">
              <div className="flex items-center gap-2">
                <span className="flex h-5 w-5 items-center justify-center rounded-full bg-rose-600 text-[10px] font-bold text-white">
                  D
                </span>
                <p className="text-xs font-semibold uppercase text-slate-700">Drop</p>
              </div>
              <p className="mt-2 text-sm font-medium text-slate-900">{drop.addressLine}</p>
            </div>
          </div>
          <div className="flex flex-wrap gap-8 rounded-xl border border-brand-100 bg-brand-50/40 p-4 text-sm">
            <div>
              <span className="text-xs font-medium text-slate-500">Estimated Distance</span>
              <p className="font-display text-lg font-bold text-slate-900 tabular-nums">{computedDistanceKm} km</p>
            </div>
            <div>
              <span className="text-xs font-medium text-slate-500">Estimated Duration</span>
              <p className="font-display text-lg font-bold text-slate-900 tabular-nums">{computedDurationMin} min</p>
            </div>
          </div>
          <div className="flex justify-between">
            <Button type="button" variant="outline" onClick={() => setStep(2)}>
              Back
            </Button>
            <Button type="button" onClick={() => setStep(4)}>
              Next: Choose Two-Wheeler
            </Button>
          </div>
        </div>
      )}

      {/* Step 4: Two-Wheeler Option */}
      {step === 4 && (
        <div className="space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
            <Bike className="h-5 w-5 text-brand-600" />
            Step 4: Select Two-Wheeler Option
          </h3>
          <div className="grid gap-3 sm:grid-cols-3">
            {TWO_WHEELER_CATEGORIES.map((cat) => {
              const selected = vehicleCategory === cat.code;
              return (
                <button
                  key={cat.code}
                  type="button"
                  onClick={() => setVehicleCategory(cat.code)}
                  className={`rounded-2xl border p-4 text-left transition ${
                    selected
                      ? 'border-brand-600 bg-brand-50/70 shadow-sm ring-2 ring-brand-500/20'
                      : 'border-slate-200 bg-white hover:border-brand-300 hover:shadow-sm'
                  }`}
                >
                  <div className="mb-2 flex items-center justify-between">
                    <span
                      className={`flex h-9 w-9 items-center justify-center rounded-xl ${
                        selected ? 'bg-brand-600 text-white' : 'bg-slate-100 text-slate-600'
                      }`}
                    >
                      <Bike className="h-4 w-4" />
                    </span>
                    <span className="rounded-full bg-white px-2 py-0.5 text-[11px] font-semibold text-brand-700">
                      Max {cat.maxPayloadKg} kg
                    </span>
                  </div>
                  <p className="font-display text-sm font-bold text-slate-900">{cat.label}</p>
                  <p className="mt-1 text-xs leading-relaxed text-slate-600">{cat.description}</p>
                </button>
              );
            })}
          </div>
          <div className="flex justify-between">
            <Button type="button" variant="outline" onClick={() => setStep(3)}>
              Back
            </Button>
            <Button type="button" onClick={() => fetchQuoteAndAdvance(5)} disabled={busy}>
              {busy ? 'Calculating Quote…' : 'Next: View Fare Breakdown'}
            </Button>
          </div>
        </div>
      )}

      {/* Step 5: Estimated Fare Breakdown */}
      {step === 5 && quote && (
        <div className="space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="font-display text-base font-bold text-slate-900">
            Step 5: Estimated Fare Breakdown
          </h3>
          <dl className="space-y-2.5 rounded-xl border border-slate-200 bg-slate-50/40 p-4 text-sm">
            <div className="flex justify-between">
              <dt className="text-slate-600">Base Fare</dt>
              <dd className="font-medium tabular-nums">INR {Number(quote.baseFareInr).toFixed(2)}</dd>
            </div>
            <div className="flex justify-between">
              <dt className="text-slate-600">Distance Fare ({quote.distanceKm} km)</dt>
              <dd className="font-medium tabular-nums">INR {Number(quote.distanceFareInr).toFixed(2)}</dd>
            </div>
            <div className="flex justify-between">
              <dt className="text-slate-600">Taxes &amp; GST</dt>
              <dd className="font-medium tabular-nums">INR {Number(quote.taxInr).toFixed(2)}</dd>
            </div>
            <div className="flex justify-between rounded-lg bg-white px-3 py-2.5 text-base font-bold text-slate-900 shadow-sm">
              <dt>Total Estimated Fare</dt>
              <dd className="text-brand-700 tabular-nums">INR {Number(quote.estimatedTotalInr).toFixed(2)}</dd>
            </div>
          </dl>
          <div className="flex justify-between">
            <Button type="button" variant="outline" onClick={() => setStep(4)}>
              Back
            </Button>
            <Button type="button" onClick={() => setStep(6)}>
              Next: Sender &amp; Receiver Details
            </Button>
          </div>
        </div>
      )}

      {/* Step 6: Sender & Receiver Details */}
      {step === 6 && (
        <div className="space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="font-display text-base font-bold text-slate-900">
            Step 6: Sender, Receiver &amp; Parcel Details
          </h3>
          <div className="grid gap-4 sm:grid-cols-2">
            <TextInput
              id="sender-name"
              label="Sender Name"
              value={pickup.contactName}
              onChange={(e) => setPickup((p) => ({ ...p, contactName: e.target.value }))}
              required
            />
            <TextInput
              id="sender-phone"
              label="Sender Phone"
              value={pickup.contactPhone}
              onChange={(e) => setPickup((p) => ({ ...p, contactPhone: e.target.value }))}
              required
            />
            <TextInput
              id="receiver-name"
              label="Receiver Name"
              value={drop.contactName}
              onChange={(e) => setDrop((d) => ({ ...d, contactName: e.target.value }))}
              required
            />
            <TextInput
              id="receiver-phone"
              label="Receiver Phone"
              value={drop.contactPhone}
              onChange={(e) => setDrop((d) => ({ ...d, contactPhone: e.target.value }))}
              required
            />
            <TextInput
              id="goods-desc"
              label="Goods Description"
              value={goodsDescription}
              onChange={(e) => setGoodsDescription(e.target.value)}
            />
            <TextInput
              id="goods-weight"
              type="number"
              step="0.1"
              label={`Estimated Weight (kg, max ${MAX_TWO_WHEELER_PAYLOAD_KG})`}
              value={estimatedWeightKg}
              onChange={(e) => setEstimatedWeightKg(e.target.value)}
              required
            />
          </div>
          <div className="flex justify-between">
            <Button type="button" variant="outline" onClick={() => setStep(5)}>
              Back
            </Button>
            <Button
              type="button"
              onClick={() => {
                if (validateContactsAndParcel()) setStep(7);
              }}
            >
              Next: Review Booking
            </Button>
          </div>
        </div>
      )}

      {/* Step 7: Review */}
      {step === 7 && quote && (
        <div className="space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="font-display text-base font-bold text-slate-900">
            Step 7: Review Booking Information
          </h3>
          <div className="grid gap-4 rounded-xl border border-slate-200 bg-slate-50/60 p-4 text-xs sm:grid-cols-2">
            <div>
              <p className="flex items-center gap-1.5 font-semibold text-slate-700">
                <span className="flex h-4 w-4 items-center justify-center rounded-full bg-rose-600 text-[9px] font-bold text-white">
                  P
                </span>
                Pickup
              </p>
              <p className="mt-1.5 text-slate-700">{pickup.addressLine}</p>
              <p className="mt-1 text-slate-500">
                {pickup.contactName} ({pickup.contactPhone})
              </p>
            </div>
            <div>
              <p className="flex items-center gap-1.5 font-semibold text-slate-700">
                <span className="flex h-4 w-4 items-center justify-center rounded-full bg-rose-600 text-[9px] font-bold text-white">
                  D
                </span>
                Drop
              </p>
              <p className="mt-1.5 text-slate-700">{drop.addressLine}</p>
              <p className="mt-1 text-slate-500">
                {drop.contactName} ({drop.contactPhone})
              </p>
            </div>
            <div>
              <p className="font-semibold text-slate-700">Vehicle &amp; Parcel</p>
              <p className="mt-1 text-slate-600">
                {vehicleCategory} · {goodsDescription} ({estimatedWeightKg} kg)
              </p>
            </div>
            <div>
              <p className="font-semibold text-slate-700">Total Quote</p>
              <p className="mt-1 font-display text-base font-bold text-brand-700 tabular-nums">
                INR {Number(quote.estimatedTotalInr).toFixed(2)}
              </p>
            </div>
          </div>
          <div className="flex justify-between">
            <Button type="button" variant="outline" onClick={() => setStep(6)}>
              Back
            </Button>
            <Button type="button" onClick={() => setStep(8)}>
              Next: Proceed to Payment
            </Button>
          </div>
        </div>
      )}

      {/* Step 8: Payment */}
      {step === 8 && quote && (
        <div className="space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
            <CreditCard className="h-5 w-5 text-brand-600" />
            Step 8: Payment
          </h3>
          <div className="rounded-xl border border-brand-100 bg-brand-50/40 px-4 py-3 text-sm text-slate-700">
            Total payable: <strong className="font-display text-base text-slate-900">INR {Number(quote.estimatedTotalInr).toFixed(2)}</strong>
          </div>

          {!integrationsConfig.isRazorpayConfigured && (
            <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-xs text-amber-900">
              <p className="font-semibold">Razorpay credentials are not configured</p>
              <p className="mt-1">
                Set <code className="rounded bg-white px-1 font-mono">VITE_RAZORPAY_KEY_ID</code> in{' '}
                <code className="rounded bg-white px-1 font-mono">frontend/web-app/.env</code> and{' '}
                <code className="rounded bg-white px-1 font-mono">RAZORPAY_KEY_ID</code> /{' '}
                <code className="rounded bg-white px-1 font-mono">RAZORPAY_KEY_SECRET</code> in backend{' '}
                <code className="rounded bg-white px-1 font-mono">.env</code> to launch live Razorpay Checkout.
              </p>
            </div>
          )}

          {pendingCreatedBooking && (
            <div className="rounded-xl border border-blue-200 bg-blue-50 p-3.5 text-xs text-[#0B1F4B]">
              Booking <strong className="font-mono">{pendingCreatedBooking.bookingNumber}</strong> is saved. Complete online Razorpay payment or choose Cash on Delivery to dispatch a partner.
            </div>
          )}

          <div className="flex flex-wrap gap-3">
            {!pendingCreatedBooking && (
              <Button type="button" variant="outline" onClick={() => setStep(7)} disabled={busy}>
                Back
              </Button>
            )}
            {integrationsConfig.isRazorpayConfigured && (
              <Button type="button" onClick={() => finalizeBooking('RAZORPAY')} disabled={busy}>
                <ShieldCheck className="h-4 w-4" />
                {busy ? 'Opening Razorpay…' : pendingCreatedBooking ? 'Retry Pay Online (Razorpay)' : 'Pay Online (Razorpay)'}
              </Button>
            )}
            <Button type="button" variant="outline" onClick={() => finalizeBooking('COD')} disabled={busy}>
              <PackagePlus className="h-4 w-4" />
              {busy ? 'Confirming…' : 'Cash on Delivery'}
            </Button>
          </div>
        </div>
      )}

      {/* Step 9: Confirmation */}
      {step === 9 && confirmedBooking && (
        <div className="space-y-4 rounded-2xl border border-emerald-200 bg-white p-8 text-center shadow-sm">
          <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-full bg-emerald-50">
            <CheckCircle2 className="h-10 w-10 text-emerald-600" />
          </div>
          <h3 className="font-display text-xl font-bold text-slate-900">
            Booking Confirmed!
          </h3>
          <p className="text-sm text-slate-600">
            Booking ID: <strong className="font-mono text-slate-900">{confirmedBooking.bookingNumber}</strong> ·
            Status: <StatusBadge tone="info">{confirmedBooking.status}</StatusBadge> · Payment:{' '}
            <StatusBadge tone={paymentStatus === 'PAID' ? 'success' : 'warning'}>{paymentStatus}</StatusBadge>
          </p>
          <div className="flex flex-wrap justify-center gap-3 pt-2">
            <Link to={`${ROUTES.CUSTOMER_TRACKING}?bookingId=${confirmedBooking.bookingId}`}>
              <Button size="sm">
                <MapPin className="h-4 w-4" />
                Track Live Status
              </Button>
            </Link>
            <Link to={ROUTES.CUSTOMER_BOOKINGS}>
              <Button size="sm" variant="outline">
                View My Bookings
              </Button>
            </Link>
          </div>
        </div>
      )}
    </div>
  );
}
