import { useId, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Camera,
  FileText,
  Loader2,
  RefreshCw,
  Upload,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DRIVER_ROUTES, KYC_STATUS } from '@/constants/appConstants';
import { KycStatusBadge } from '@/modules/driver/components/DriverStatusBadges';
import { getDocumentFileError } from '@/modules/driver/utils/driverValidators';
import { cn } from '@/utils/formatters';

function formatBytes(sizeBytes) {
  if (!sizeBytes || typeof sizeBytes !== 'number') return '';
  if (sizeBytes < 1024) return `${sizeBytes} B`;
  if (sizeBytes < 1024 * 1024) return `${(sizeBytes / 1024).toFixed(1)} KB`;
  return `${(sizeBytes / (1024 * 1024)).toFixed(2)} MB`;
}

export function DocumentUploadCard({
  documentType,
  title,
  description,
  required = false,
  status = KYC_STATUS.NOT_SUBMITTED,
  rejectionReason = null,
  fileName = '',
  mimeType = '',
  sizeBytes = 0,
  uploadedAt = null,
  accept = 'image/jpeg,image/png,application/pdf',
  capture = undefined,
  uploading = false,
  uploadError = null,
  disabled = false,
  onSelectFile,
  onRetry,
}) {
  const inputId = useId();
  const fileInputRef = useRef(null);
  const [localError, setLocalError] = useState(null);
  const [lastFile, setLastFile] = useState(null);

  const handleFileChange = async (event) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;

    setLocalError(null);
    const validationError = getDocumentFileError(file);
    if (validationError) {
      setLocalError(validationError);
      return;
    }

    setLastFile(file);
    if (typeof onSelectFile === 'function') {
      await onSelectFile(documentType, file);
    }
  };

  const handleRetryClick = async () => {
    if (!lastFile) {
      fileInputRef.current?.click();
      return;
    }
    if (typeof onRetry === 'function') {
      await onRetry(documentType, lastFile);
    } else if (typeof onSelectFile === 'function') {
      await onSelectFile(documentType, lastFile);
    }
  };

  const isRejected = status === KYC_STATUS.REJECTED;
  const displayError = localError || uploadError;

  return (
    <div
      className={cn(
        'rounded-xl border bg-white p-4 shadow-sm transition',
        isRejected ? 'border-rose-300 bg-rose-50/30' : 'border-slate-200'
      )}
    >
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="space-y-0.5">
          <div className="flex flex-wrap items-center gap-2">
            <h4 className="text-sm font-semibold text-slate-900">{title}</h4>
            <span className="text-[11px] font-medium text-slate-500">
              {required ? 'Required' : 'Optional'}
            </span>
          </div>
          {description && (
            <p className="text-xs text-slate-500">{description}</p>
          )}
        </div>
        <KycStatusBadge status={status} />
      </div>

      {isRejected && rejectionReason && (
        <div
          role="alert"
          className="mt-3 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-800"
        >
          <span className="font-semibold">Admin review note: </span>
          {rejectionReason}
        </div>
      )}

      {fileName && (
        <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-700">
          <div className="flex min-w-0 items-center gap-2">
            <FileText className="h-4 w-4 shrink-0 text-brand-600" />
            <span className="truncate font-medium">{fileName}</span>
            {sizeBytes > 0 && (
              <span className="shrink-0 text-slate-500">
                ({formatBytes(sizeBytes)})
              </span>
            )}
          </div>
          {mimeType && (
            <span className="shrink-0 font-mono text-[11px] text-slate-500">
              {mimeType}
            </span>
          )}
        </div>
      )}

      {uploadedAt && (
        <p className="mt-1.5 text-[11px] text-slate-400">
          Uploaded {new Date(uploadedAt).toLocaleString('en-IN')}
        </p>
      )}

      {displayError && (
        <div
          role="alert"
          className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700"
        >
          <span>{displayError}</span>
          <div className="flex flex-wrap items-center gap-2">
            {/register your two-wheeler|VEHICLE_NOT_REGISTERED/i.test(displayError) && (
              <Link
                to={DRIVER_ROUTES.vehicle}
                className="rounded-md bg-brand-600 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-brand-700"
              >
                Register Two-Wheeler →
              </Link>
            )}
            {uploadError && !localError && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={handleRetryClick}
                disabled={uploading || disabled}
                className="border-rose-300 bg-white text-rose-800 hover:bg-rose-100"
              >
                <RefreshCw className="h-3.5 w-3.5" />
                Retry Upload
              </Button>
            )}
          </div>
        </div>
      )}

      <div className="mt-3 flex flex-wrap items-center justify-between gap-2">
        <span className="text-[11px] text-slate-500">
          JPEG, PNG, or PDF · Max 5 MB
        </span>

        <div className="flex items-center gap-2">
          <input
            ref={fileInputRef}
            id={inputId}
            type="file"
            accept={accept}
            capture={capture}
            onChange={handleFileChange}
            disabled={uploading || disabled}
            className="sr-only"
          />
          <label
            htmlFor={inputId}
            className={cn(
              'inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-brand-900 transition hover:bg-slate-50',
              (uploading || disabled) && 'pointer-events-none opacity-50'
            )}
          >
            {uploading ? (
              <>
                <Loader2 className="h-3.5 w-3.5 animate-spin text-brand-600" />
                Uploading…
              </>
            ) : capture ? (
              <>
                <Camera className="h-3.5 w-3.5 text-brand-600" />
                {fileName ? 'Retake / Replace' : 'Capture / Upload'}
              </>
            ) : (
              <>
                <Upload className="h-3.5 w-3.5 text-brand-600" />
                {fileName ? 'Replace File' : 'Upload Document'}
              </>
            )}
          </label>
        </div>
      </div>
    </div>
  );
}
