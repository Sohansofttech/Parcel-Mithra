import { useEffect, useId, useState } from 'react';
import { Camera, CheckCircle2, RefreshCw, Trash2 } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { TextInput } from '@/components/forms/TextInput';
import { MAX_DOCUMENT_SIZE_BYTES } from '@/services/driver/driverOnboardingService';
import { SignaturePad } from './SignaturePad';
import { formatErrorMessage } from '@/utils/formatters';

const ALLOWED_POD_PHOTO_TYPES = ['image/jpeg', 'image/png'];

export function ProofOfDeliveryForm({
  defaultRecipientName = '',
  paymentMethod = 'RAZORPAY_UPI',
  collectCashInr = 0,
  isOffline = false,
  onSubmitPod,
}) {
  const photoInputId = useId();
  const [recipientName, setRecipientName] = useState(defaultRecipientName);
  const [handoverReference, setHandoverReference] = useState('');
  const [cashCollectedConfirmed, setCashCollectedConfirmed] = useState(false);
  const [photoFile, setPhotoFile] = useState(null);
  const [photoPreviewUrl, setPhotoPreviewUrl] = useState(null);
  const [signatureDataUrl, setSignatureDataUrl] = useState(null);

  const [validationError, setValidationError] = useState(null);
  const [submitError, setSubmitError] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    return () => {
      if (photoPreviewUrl) {
        URL.revokeObjectURL(photoPreviewUrl);
      }
    };
  }, [photoPreviewUrl]);

  const handlePhotoChange = (event) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;

    setValidationError(null);
    setSubmitError(null);

    if (!ALLOWED_POD_PHOTO_TYPES.includes(file.type)) {
      setValidationError('POD photo must be a JPEG or PNG image.');
      return;
    }

    if (file.size <= 0 || file.size > MAX_DOCUMENT_SIZE_BYTES) {
      setValidationError('POD photo must be non-empty and 5 MB or smaller.');
      return;
    }

    if (photoPreviewUrl) {
      URL.revokeObjectURL(photoPreviewUrl);
    }

    const preview =
      typeof URL.createObjectURL === 'function'
        ? URL.createObjectURL(file)
        : null;
    setPhotoFile(file);
    setPhotoPreviewUrl(preview);
  };

  const handleRemovePhoto = () => {
    if (photoPreviewUrl) {
      URL.revokeObjectURL(photoPreviewUrl);
    }
    setPhotoFile(null);
    setPhotoPreviewUrl(null);
  };

  const handleSubmit = async (event) => {
    event?.preventDefault();
    setValidationError(null);
    setSubmitError(null);

    if (!recipientName.trim()) {
      setValidationError('Enter the recipient name for delivery handover.');
      return;
    }

    if (!handoverReference.trim()) {
      setValidationError('Enter a handover reference or delivery OTP code.');
      return;
    }

    if (!photoFile && !signatureDataUrl) {
      setValidationError(
        'Provide at least a delivery photo or a recipient signature.'
      );
      return;
    }

    const isCod = paymentMethod === 'CASH_ON_DELIVERY';
    if (isCod && !cashCollectedConfirmed) {
      setValidationError(
        `Confirm collecting ₹${Number(collectCashInr || 0).toFixed(2)} cash from the receiver.`
      );
      return;
    }

    setSubmitting(true);
    try {
      await onSubmitPod({
        recipientName: recipientName.trim(),
        handoverReference: handoverReference.trim(),
        cashCollectedConfirmed: isCod ? cashCollectedConfirmed : false,
        photoFile,
        photoName: photoFile?.name || null,
        signatureDataUrl,
      });
    } catch (err) {
      setSubmitError(formatErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <form
      onSubmit={handleSubmit}
      noValidate
      className="space-y-5 rounded-xl border border-brand-200 bg-white p-5 shadow-sm"
    >
      <div>
        <h3 className="font-display text-base font-bold text-slate-900">
          Proof of Delivery (POD)
        </h3>
        <p className="mt-1 text-xs text-slate-500">
          Complete handover details plus a photo and/or recipient signature to mark this trip Delivered.
        </p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2">
        <TextInput
          id="pod-recipient-name"
          label="Recipient Name"
          value={recipientName}
          onChange={(e) => {
            setRecipientName(e.target.value);
            setValidationError(null);
          }}
          placeholder="Priya Deshmukh"
          required
        />
        <TextInput
          id="pod-handover-reference"
          label="Delivery Code (OTP) / Handover Reference"
          value={handoverReference}
          onChange={(e) => {
            setHandoverReference(e.target.value);
            setValidationError(null);
          }}
          placeholder="4-digit delivery code or POD ref"
          helperText="Recorded in delivery_proofs. Enter the receiver's delivery code or handover note."
          required
        />
      </div>

      {paymentMethod === 'CASH_ON_DELIVERY' && (
        <div className="rounded-xl border border-amber-200 bg-signal-50 p-4 text-xs text-amber-950">
          <p className="font-semibold">
            Cash-on-Delivery Order — Collect ₹{Number(collectCashInr || 0).toFixed(2)}
          </p>
          <p className="mt-1 text-amber-800">
            Collect full cash from the receiver before handing over the parcel. Platform commission will be recorded in your cash ledger.
          </p>
          <label className="mt-3 flex items-center gap-2 font-medium">
            <input
              id="pod-cash-collected"
              type="checkbox"
              checked={cashCollectedConfirmed}
              onChange={(e) => {
                setCashCollectedConfirmed(e.target.checked);
                setValidationError(null);
              }}
              className="h-4 w-4 rounded border-amber-400 text-brand-600 focus:ring-brand-500"
            />
            <span>
              I have collected ₹{Number(collectCashInr || 0).toFixed(2)} in cash from the receiver
            </span>
          </label>
        </div>
      )}

      {/* Photo Capture / Upload */}
      <div className="space-y-2">
        <span className="block text-sm font-medium text-slate-700">
          Delivery Photo (JPEG / PNG, max 5 MB)
        </span>

        {photoFile ? (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 bg-slate-50 p-3">
            <div className="flex items-center gap-3">
              {photoPreviewUrl && (
                <img
                  src={photoPreviewUrl}
                  alt="Proof of delivery preview"
                  className="h-16 w-16 rounded-lg object-cover ring-1 ring-slate-200"
                />
              )}
              <div className="text-xs">
                <p className="font-semibold text-slate-800">{photoFile.name}</p>
                <p className="text-slate-500">
                  {(photoFile.size / 1024).toFixed(1)} KB
                </p>
              </div>
            </div>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleRemovePhoto}
              disabled={submitting}
            >
              <Trash2 className="h-3.5 w-3.5" />
              Remove / Retake
            </Button>
          </div>
        ) : (
          <div>
            <input
              id={photoInputId}
              type="file"
              accept="image/jpeg,image/png"
              capture="environment"
              onChange={handlePhotoChange}
              disabled={submitting}
              className="sr-only"
            />
            <label
              htmlFor={photoInputId}
              className="inline-flex cursor-pointer items-center gap-2 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-brand-900 transition hover:bg-slate-50"
            >
              <Camera className="h-4 w-4 text-brand-600" />
              Capture or Upload Photo
            </label>
          </div>
        )}
      </div>

      {/* Signature Pad */}
      <SignaturePad
        onChange={(dataUrl) => {
          setSignatureDataUrl(dataUrl);
          setValidationError(null);
        }}
        disabled={submitting}
      />

      {isOffline && (
        <div
          role="status"
          className="rounded-lg border border-amber-200 bg-signal-50 px-3 py-2 text-xs text-amber-950"
        >
          Reconnect to the internet before submitting Proof of Delivery. Your photo, signature, and handover details remain preserved on this screen.
        </div>
      )}

      {validationError && (
        <div
          role="alert"
          className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700"
        >
          {validationError}
        </div>
      )}

      {submitError && (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700"
        >
          <span>{submitError}</span>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => handleSubmit()}
            disabled={submitting || isOffline}
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Retry Submit
          </Button>
        </div>
      )}

      <div className="flex justify-end">
        <Button type="submit" disabled={submitting || isOffline}>
          <CheckCircle2 className="h-4 w-4" />
          {submitting ? 'Submitting POD…' : 'Submit POD & Mark Delivered'}
        </Button>
      </div>
    </form>
  );
}
