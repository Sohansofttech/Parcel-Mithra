import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { CheckCircle2, MapPin, PackagePlus, ShieldAlert } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { SelectInput } from '@/components/forms/SelectInput';
import { TextInput } from '@/components/forms/TextInput';
import {
  MAX_TWO_WHEELER_PAYLOAD_KG,
  ROUTES,
  TWO_WHEELER_CATEGORIES,
} from '@/constants/appConstants';
import { useAuth } from '@/hooks/useAuth';
import { customerService } from '@/services/api/customerService';
import { formatCurrencyINR, formatDateTime, formatErrorMessage } from '@/utils/formatters';

const EMPTY_STOP = {
  addressLine: '',
  landmark: '',
  contactName: '',
  contactPhone: '',
  latitude: '',
  longitude: '',
  googlePlaceId: '',
};

function generateIdempotencyKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `pm-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

function toStopRequest(stop) {
  return {
    addressLine: stop.addressLine.trim(),
    landmark: stop.landmark.trim() || null,
    contactName: stop.contactName.trim() || null,
    contactPhone: stop.contactPhone.trim() || null,
    latitude: Number(stop.latitude),
    longitude: Number(stop.longitude),
    googlePlaceId: stop.googlePlaceId.trim() || null,
  };
}

export function CustomerBookingPage() {
  const { isCustomerPreview } = useAuth();
  const [addresses, setAddresses] = useState([]);
  const [categories, setCategories] = useState(TWO_WHEELER_CATEGORIES);
  const [loadingInit, setLoadingInit] = useState(true);

  const [pickup, setPickup] = useState(EMPTY_STOP);
  const [drop, setDrop] = useState(EMPTY_STOP);
  const [vehicleCategory, setVehicleCategory] = useState('SCOOTER');
  const [goodsDescription, setGoodsDescription] = useState('');
  const [estimatedWeightKg, setEstimatedWeightKg] = useState('5');
  const [scheduledAt, setScheduledAt] = useState('');

  const [fieldErrors, setFieldErrors] = useState({});
  const [quoting, setQuoting] = useState(false);
  const [quote, setQuote] = useState(null);
  const [submitting, setSubmitting] = useState(false);
  const [idempotencyKey, setIdempotencyKey] = useState(generateIdempotencyKey);
  const [createdBooking, setCreatedBooking] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    Promise.all([
      customerService.getSavedAddresses().catch(() => ({ data: [] })),
      customerService.getVehicleCategories().catch(() => ({ data: TWO_WHEELER_CATEGORIES })),
    ])
      .then(([addrRes, catRes]) => {
        if (!active) return;
        setAddresses(addrRes.data || []);
        const rawCats = Array.isArray(catRes.data) && catRes.data.length > 0
          ? catRes.data
          : TWO_WHEELER_CATEGORIES;
        const normalizedCats = rawCats.map((c) => ({
          code: c.code || c.categoryCode || c.name,
          label: c.label || c.displayName || c.code,
          maxPayloadKg: c.maxPayloadKg || MAX_TWO_WHEELER_PAYLOAD_KG,
        }));
        setCategories(normalizedCats);
        if (normalizedCats[0]?.code) {
          setVehicleCategory((prev) =>
            normalizedCats.some((c) => c.code === prev) ? prev : normalizedCats[0].code
          );
        }
      })
      .finally(() => {
        if (active) setLoadingInit(false);
      });
    return () => {
      active = false;
    };
  }, []);

  const applySavedAddress = (setter, addressId) => {
    const found = addresses.find((a) => a.id === addressId);
    if (!found) return;
    setter({
      addressLine: found.addressLine || '',
      landmark: found.landmark || '',
      contactName: found.contactName || '',
      contactPhone: found.contactPhone || '',
      latitude: found.latitude ?? '',
      longitude: found.longitude ?? '',
      googlePlaceId: found.googlePlaceId || '',
    });
    setQuote(null);
  };

  const validateStop = (stop, prefix) => {
    const errs = {};
    if (!stop.addressLine.trim()) errs[`${prefix}Address`] = 'Address is required.';
    const lat = Number(stop.latitude);
    const lng = Number(stop.longitude);
    if (String(stop.latitude).trim() === '' || Number.isNaN(lat) || lat < -90 || lat > 90) {
      errs[`${prefix}Lat`] = 'Valid latitude (-90 to 90) is required.';
    }
    if (String(stop.longitude).trim() === '' || Number.isNaN(lng) || lng < -180 || lng > 180) {
      errs[`${prefix}Lng`] = 'Valid longitude (-180 to 180) is required.';
    }
    return errs;
  };

  const validateBookingInputs = () => {
    const errs = {
      ...validateStop(pickup, 'pickup'),
      ...validateStop(drop, 'drop'),
    };
    if (
      !errs.pickupLat &&
      !errs.dropLat &&
      Number(pickup.latitude) === Number(drop.latitude) &&
      Number(pickup.longitude) === Number(drop.longitude)
    ) {
      errs.dropLat = 'Pickup and drop coordinates must be different.';
    }
    const weight = Number(estimatedWeightKg);
    const selectedCat = categories.find((c) => c.code === vehicleCategory);
    const maxWeight = Math.min(
      Number(selectedCat?.maxPayloadKg || MAX_TWO_WHEELER_PAYLOAD_KG),
      MAX_TWO_WHEELER_PAYLOAD_KG
    );
    if (Number.isNaN(weight) || weight <= 0) {
      errs.weight = 'Weight must be greater than 0 kg.';
    } else if (weight > maxWeight) {
      errs.weight = `Weight cannot exceed ${maxWeight} kg for ${selectedCat?.label || vehicleCategory}.`;
    }
    setFieldErrors(errs);
    return Object.keys(errs).length === 0;
  };

  const handleGetQuote = async (event) => {
    event.preventDefault();
    setError('');
    setCreatedBooking(null);
    if (!validateBookingInputs()) return;

    setQuoting(true);
    try {
      const res = await customerService.createQuote({
        pickupLatitude: pickup.latitude,
        pickupLongitude: pickup.longitude,
        dropLatitude: drop.latitude,
        dropLongitude: drop.longitude,
        vehicleCategory,
      });
      setQuote(res.data);
      setIdempotencyKey(generateIdempotencyKey());
    } catch (err) {
      setError(formatErrorMessage(err));
    } finally {
      setQuoting(false);
    }
  };

  const handleConfirmBooking = async () => {
    if (!quote?.quoteId) return;
    setError('');
    if (!validateBookingInputs()) return;

    setSubmitting(true);
    try {
      const payload = {
        quoteId: quote.quoteId,
        pickup: toStopRequest(pickup),
        drop: toStopRequest(drop),
        goodsDescription: goodsDescription.trim() || null,
        estimatedWeightKg: Number(estimatedWeightKg),
        scheduledAt: scheduledAt ? new Date(scheduledAt).toISOString() : null,
        idempotencyKey,
      };
      const res = await customerService.createBooking(payload);
      setCreatedBooking(res.data);
      setQuote(null);
      setIdempotencyKey(generateIdempotencyKey());
    } catch (err) {
      setError(formatErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  if (loadingInit) {
    return <LoadingState label="Loading booking workspace…" />;
  }

  if (createdBooking) {
    return (
      <div className="mx-auto max-w-2xl rounded-xl border border-emerald-200 bg-white p-6 shadow-sm">
        <div className="flex items-center gap-3">
          <CheckCircle2 className="h-7 w-7 text-emerald-600" />
          <div>
            <h2 className="font-display text-xl font-bold text-slate-900">Booking Confirmed</h2>
            <p className="text-sm text-slate-600">
              Reference: <strong className="font-mono text-slate-900">{createdBooking.bookingNumber}</strong>
            </p>
          </div>
        </div>
        <dl className="mt-5 grid gap-3 border-t border-slate-100 pt-4 text-sm sm:grid-cols-2">
          <div>
            <dt className="text-xs text-slate-500">Status</dt>
            <dd className="mt-1"><StatusBadge tone="info">{createdBooking.status}</StatusBadge></dd>
          </div>
          <div>
            <dt className="text-xs text-slate-500">Quoted Total</dt>
            <dd className="mt-1 font-semibold text-slate-900">
              {formatCurrencyINR(createdBooking.quotedAmountInr)}
            </dd>
          </div>
          <div>
            <dt className="text-xs text-slate-500">Distance / ETA</dt>
            <dd className="mt-1 text-slate-900">
              {createdBooking.estimatedDistanceKm} km · {createdBooking.estimatedDurationMin} min
            </dd>
          </div>
          <div>
            <dt className="text-xs text-slate-500">Vehicle Category</dt>
            <dd className="mt-1 text-slate-900">{createdBooking.vehicleCategory}</dd>
          </div>
        </dl>
        <div className="mt-6 flex flex-wrap gap-3">
          <Link to="/customer/payments">
            <Button size="sm">Pay Now (Razorpay Test)</Button>
          </Link>
          <Link to="/customer/bookings">
            <Button variant="outline" size="sm">View My Bookings</Button>
          </Link>
          <Link to={`/customer/tracking?bookingId=${createdBooking.bookingId}`}>
            <Button variant="outline" size="sm">Track Shipment</Button>
          </Link>
          <Button variant="ghost" size="sm" onClick={() => setCreatedBooking(null)}>
            Book Another Delivery
          </Button>
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div>
        <h2 className="font-display text-xl font-bold text-slate-900">Book a Two-Wheeler</h2>
        <p className="mt-1 text-sm text-slate-500">
          Enter pickup and delivery locations, calculate a server-verified fare quote, and confirm your booking.
        </p>
      </div>

      {isCustomerPreview && (
        <div className="flex items-center gap-2.5 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs text-amber-900">
          <ShieldAlert className="h-4 w-4 shrink-0" />
          <span>Quote calculation and booking submission are disabled in Development Preview Mode.</span>
        </div>
      )}

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          {error}
        </div>
      )}

      <form onSubmit={handleGetQuote} noValidate className="space-y-6">
        <div className="grid gap-6 lg:grid-cols-2">
          {/* Pickup */}
          <section className="space-y-3 rounded-xl border border-slate-200 bg-white p-5">
            <div className="flex items-center justify-between gap-2">
              <h3 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
                <MapPin className="h-4 w-4 text-brand-600" /> Pickup Location
              </h3>
              {addresses.length > 0 && (
                <select
                  aria-label="Fill pickup from saved addresses"
                  defaultValue=""
                  onChange={(e) => applySavedAddress(setPickup, e.target.value)}
                  className="rounded-lg border border-slate-300 bg-white px-2.5 py-1 text-xs text-slate-700"
                >
                  <option value="" disabled>Saved address…</option>
                  {addresses.map((a) => (
                    <option key={a.id} value={a.id}>{a.label}</option>
                  ))}
                </select>
              )}
            </div>
            <TextInput
              id="pickup-address"
              label="Address"
              value={pickup.addressLine}
              onChange={(e) => { setPickup({ ...pickup, addressLine: e.target.value }); setQuote(null); }}
              error={fieldErrors.pickupAddress}
              required
            />
            <div className="grid grid-cols-2 gap-3">
              <TextInput
                id="pickup-lat"
                type="number"
                step="any"
                label="Latitude"
                placeholder="12.978369"
                value={pickup.latitude}
                onChange={(e) => { setPickup({ ...pickup, latitude: e.target.value }); setQuote(null); }}
                error={fieldErrors.pickupLat}
                required
              />
              <TextInput
                id="pickup-lng"
                type="number"
                step="any"
                label="Longitude"
                placeholder="77.640836"
                value={pickup.longitude}
                onChange={(e) => { setPickup({ ...pickup, longitude: e.target.value }); setQuote(null); }}
                error={fieldErrors.pickupLng}
                required
              />
            </div>
            <div className="grid grid-cols-2 gap-3">
              <TextInput
                id="pickup-contact"
                label="Contact Name"
                value={pickup.contactName}
                onChange={(e) => setPickup({ ...pickup, contactName: e.target.value })}
              />
              <TextInput
                id="pickup-phone"
                label="Contact Phone"
                value={pickup.contactPhone}
                onChange={(e) => setPickup({ ...pickup, contactPhone: e.target.value })}
              />
            </div>
          </section>

          {/* Drop */}
          <section className="space-y-3 rounded-xl border border-slate-200 bg-white p-5">
            <div className="flex items-center justify-between gap-2">
              <h3 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
                <MapPin className="h-4 w-4 text-emerald-600" /> Delivery Location
              </h3>
              {addresses.length > 0 && (
                <select
                  aria-label="Fill drop from saved addresses"
                  defaultValue=""
                  onChange={(e) => applySavedAddress(setDrop, e.target.value)}
                  className="rounded-lg border border-slate-300 bg-white px-2.5 py-1 text-xs text-slate-700"
                >
                  <option value="" disabled>Saved address…</option>
                  {addresses.map((a) => (
                    <option key={a.id} value={a.id}>{a.label}</option>
                  ))}
                </select>
              )}
            </div>
            <TextInput
              id="drop-address"
              label="Address"
              value={drop.addressLine}
              onChange={(e) => { setDrop({ ...drop, addressLine: e.target.value }); setQuote(null); }}
              error={fieldErrors.dropAddress}
              required
            />
            <div className="grid grid-cols-2 gap-3">
              <TextInput
                id="drop-lat"
                type="number"
                step="any"
                label="Latitude"
                placeholder="12.935193"
                value={drop.latitude}
                onChange={(e) => { setDrop({ ...drop, latitude: e.target.value }); setQuote(null); }}
                error={fieldErrors.dropLat}
                required
              />
              <TextInput
                id="drop-lng"
                type="number"
                step="any"
                label="Longitude"
                placeholder="77.624481"
                value={drop.longitude}
                onChange={(e) => { setDrop({ ...drop, longitude: e.target.value }); setQuote(null); }}
                error={fieldErrors.dropLng}
                required
              />
            </div>
            <div className="grid grid-cols-2 gap-3">
              <TextInput
                id="drop-contact"
                label="Recipient Name"
                value={drop.contactName}
                onChange={(e) => setDrop({ ...drop, contactName: e.target.value })}
              />
              <TextInput
                id="drop-phone"
                label="Recipient Phone"
                value={drop.contactPhone}
                onChange={(e) => setDrop({ ...drop, contactPhone: e.target.value })}
              />
            </div>
          </section>
        </div>

        {/* Vehicle & Package Details */}
        <section className="rounded-xl border border-slate-200 bg-white p-5">
          <h3 className="font-display text-base font-bold text-slate-900">Two-Wheeler &amp; Parcel Details</h3>
          <div className="mt-4 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <SelectInput
              id="booking-vehicle"
              label="Two-Wheeler Category"
              value={vehicleCategory}
              options={categories.map((c) => ({
                value: c.code,
                label: `${c.label} (max ${c.maxPayloadKg} kg)`,
              }))}
              onChange={(e) => { setVehicleCategory(e.target.value); setQuote(null); }}
            />
            <TextInput
              id="booking-weight"
              type="number"
              step="0.1"
              min="0.1"
              max={MAX_TWO_WHEELER_PAYLOAD_KG}
              label={`Parcel Weight (kg, max ${MAX_TWO_WHEELER_PAYLOAD_KG})`}
              value={estimatedWeightKg}
              onChange={(e) => setEstimatedWeightKg(e.target.value)}
              error={fieldErrors.weight}
              required
            />
            <TextInput
              id="booking-goods"
              label="Goods Description"
              placeholder="Documents, electronics, spare parts"
              maxLength={300}
              value={goodsDescription}
              onChange={(e) => setGoodsDescription(e.target.value)}
            />
            <TextInput
              id="booking-schedule"
              type="datetime-local"
              label="Schedule (Optional)"
              value={scheduledAt}
              onChange={(e) => setScheduledAt(e.target.value)}
            />
          </div>
          <div className="mt-5 flex justify-end">
            <Button type="submit" disabled={quoting || isCustomerPreview}>
              <PackagePlus className="h-4 w-4" />
              {quoting ? 'Calculating Quote…' : 'Get Fare Quote'}
            </Button>
          </div>
        </section>
      </form>

      {/* Quote Summary & Confirm */}
      {quote && (
        <section className="rounded-xl border border-brand-200 bg-white p-6 shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 pb-4">
            <div>
              <h3 className="font-display text-base font-bold text-slate-900">Server-Verified Fare Quote</h3>
              <p className="text-xs text-slate-500">
                Zone: {quote.serviceZoneCode || 'Bengaluru'} · Valid until {formatDateTime(quote.expiresAt)}
              </p>
            </div>
            <p className="font-display text-2xl font-bold text-brand-700">
              {formatCurrencyINR(quote.estimatedTotalInr)}
            </p>
          </div>
          <dl className="mt-4 grid gap-3 text-sm sm:grid-cols-4">
            <div>
              <dt className="text-xs text-slate-500">Distance / Duration</dt>
              <dd className="font-medium text-slate-900">{quote.distanceKm} km · {quote.durationMin} min</dd>
            </div>
            <div>
              <dt className="text-xs text-slate-500">Base Fare</dt>
              <dd className="font-medium text-slate-900">{formatCurrencyINR(quote.baseFareInr)}</dd>
            </div>
            <div>
              <dt className="text-xs text-slate-500">Distance Fare</dt>
              <dd className="font-medium text-slate-900">{formatCurrencyINR(quote.distanceFareInr)}</dd>
            </div>
            <div>
              <dt className="text-xs text-slate-500">Tax</dt>
              <dd className="font-medium text-slate-900">{formatCurrencyINR(quote.taxInr)}</dd>
            </div>
          </dl>
          <div className="mt-5 flex justify-end gap-3 border-t border-slate-100 pt-4">
            <Button variant="outline" size="sm" onClick={() => setQuote(null)} disabled={submitting}>
              Recalculate
            </Button>
            <Button size="sm" onClick={handleConfirmBooking} disabled={submitting || isCustomerPreview}>
              {submitting ? 'Confirming Booking…' : 'Confirm & Create Booking'}
            </Button>
          </div>
        </section>
      )}
    </div>
  );
}
