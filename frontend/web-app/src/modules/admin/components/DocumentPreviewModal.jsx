import { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  Download,
  ExternalLink,
  FileText,
  RefreshCw,
  RotateCw,
  X,
  ZoomIn,
  ZoomOut,
} from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { adminApi } from '@/services/api/adminService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';

function formatBytes(bytes) {
  const num = Number(bytes);
  if (!Number.isFinite(num) || num <= 0) return '—';
  if (num < 1024) return `${num} B`;
  if (num < 1024 * 1024) return `${(num / 1024).toFixed(1)} KB`;
  return `${(num / (1024 * 1024)).toFixed(2)} MB`;
}

function inferMimeType(meta, doc) {
  const raw = String(meta?.mimeType || doc?.mimeType || '').split(';')[0].trim().toLowerCase();
  if (raw === 'application/pdf' || raw === 'image/png' || raw === 'image/jpeg' || raw === 'image/jpg') {
    return raw === 'image/jpg' ? 'image/jpeg' : raw;
  }
  const path = String(meta?.storagePath || doc?.storagePath || doc?.fileName || '').toLowerCase();
  if (path.endsWith('.pdf')) return 'application/pdf';
  if (path.endsWith('.png')) return 'image/png';
  if (path.endsWith('.jpg') || path.endsWith('.jpeg')) return 'image/jpeg';
  return 'application/octet-stream';
}

function deriveFileName(meta, doc) {
  if (meta?.fileName) return meta.fileName;
  if (doc?.fileName) return doc.fileName;
  const path = doc?.storagePath || meta?.storagePath || '';
  if (path.includes('/')) return path.slice(path.lastIndexOf('/') + 1);
  return path || `${doc?.documentType || 'document'}`;
}

export function DocumentPreviewModal({ open, document: doc, onClose }) {
  const [loading, setLoading] = useState(false);
  const [downloading, setDownloading] = useState(false);
  const [error, setError] = useState('');
  const [meta, setMeta] = useState(null);
  const [blobUrl, setBlobUrl] = useState('');
  const [resolvedMime, setResolvedMime] = useState('');
  const [zoom, setZoom] = useState(1);
  const [rotation, setRotation] = useState(0);
  const [secondsLeft, setSecondsLeft] = useState(null);

  const isVehicle = doc?.sourceType === 'VEHICLE' || Boolean(doc?.vehicleId && !doc?.driverId);
  const ownerId = isVehicle ? doc?.vehicleId : doc?.driverId;
  const docId = doc?.id;

  const revokeBlobUrl = useCallback((url) => {
    if (url && typeof URL !== 'undefined' && typeof URL.revokeObjectURL === 'function') {
      URL.revokeObjectURL(url);
    }
  }, []);

  const loadDocument = useCallback(
    async (signal) => {
      if (!open || !doc || !ownerId || !docId) return;
      setLoading(true);
      setError('');
      setZoom(1);
      setRotation(0);

      try {
        const previewRes = isVehicle
          ? await adminApi.getVehicleDocumentPreview(ownerId, docId)
          : await adminApi.getDriverDocumentPreview(ownerId, docId);
        const previewData = previewRes?.data || null;
        if (signal?.aborted) return;
        setMeta(previewData);

        if (previewData?.expiresInSeconds) {
          setSecondsLeft(Number(previewData.expiresInSeconds));
        }

        const expectedMime = inferMimeType(previewData, doc);
        setResolvedMime(expectedMime);

        // Fetch binary content via authenticated backend proxy so PDFs and images render
        // securely inside the modal with correct Content-Type (no public bucket needed).
        try {
          const fileFetcher = isVehicle ? adminApi.getVehicleDocumentFile : adminApi.getDriverDocumentFile;
          if (typeof fileFetcher === 'function') {
            const fileRes = await fileFetcher(ownerId, docId, false, signal);
            if (signal?.aborted) return;
            const headerMime = fileRes?.headers?.['content-type']?.split(';')[0]?.trim()?.toLowerCase();
            const finalMime =
              headerMime && headerMime !== 'application/octet-stream' ? headerMime : expectedMime;
            setResolvedMime(finalMime);
            const rawBlob = fileRes?.data;
            const typedBlob =
              rawBlob instanceof Blob
                ? new Blob([rawBlob], { type: finalMime })
                : new Blob([rawBlob], { type: finalMime });
            const nextUrl = URL.createObjectURL(typedBlob);
            setBlobUrl((prev) => {
              revokeBlobUrl(prev);
              return nextUrl;
            });
            return;
          }
        } catch (fileErr) {
          if (signal?.aborted || fileErr?.name === 'CanceledError' || fileErr?.code === 'ERR_CANCELED') return;
          // If backend returned signed URL (e.g. legacy backend or mock), fall back safely to signedUrl
          if (!previewData?.signedUrl) {
            throw fileErr;
          }
        }

        if (!previewData?.signedUrl) {
          throw new Error('Private document preview URL was not returned.');
        }
      } catch (err) {
        if (signal?.aborted || err?.name === 'CanceledError' || err?.code === 'ERR_CANCELED') return;
        setError(formatErrorMessage(err));
        setBlobUrl((prev) => {
          revokeBlobUrl(prev);
          return '';
        });
      } finally {
        if (!signal?.aborted) setLoading(false);
      }
    },
    [open, doc, ownerId, docId, isVehicle, revokeBlobUrl]
  );

  useEffect(() => {
    if (!open) {
      setBlobUrl((prev) => {
        revokeBlobUrl(prev);
        return '';
      });
      setMeta(null);
      setError('');
      setSecondsLeft(null);
      return undefined;
    }
    const controller = new AbortController();
    loadDocument(controller.signal);
    return () => {
      controller.abort();
    };
  }, [open, loadDocument, revokeBlobUrl]);

  // Signed URL expiry countdown
  useEffect(() => {
    if (!open || secondsLeft === null || secondsLeft <= 0) return undefined;
    const timer = window.setInterval(() => {
      setSecondsLeft((prev) => (prev !== null && prev > 0 ? prev - 1 : 0));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [open, secondsLeft]);

  // Escape key closes modal
  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, onClose]);

  const handleDownload = async () => {
    if (!ownerId || !docId) return;
    setDownloading(true);
    try {
      const fileName = deriveFileName(meta, doc);
      const fileFetcher = isVehicle ? adminApi.getVehicleDocumentFile : adminApi.getDriverDocumentFile;
      if (typeof fileFetcher === 'function') {
        const res = await fileFetcher(ownerId, docId, true);
        const url = URL.createObjectURL(res.data);
        const link = window.document.createElement('a');
        link.href = url;
        link.download = fileName;
        window.document.body.appendChild(link);
        link.click();
        link.remove();
        window.setTimeout(() => URL.revokeObjectURL(url), 1000);
      } else if (meta?.signedUrl) {
        window.open(meta.signedUrl, '_blank', 'noopener,noreferrer');
      }
    } catch (err) {
      setError(formatErrorMessage(err));
    } finally {
      setDownloading(false);
    }
  };

  if (!open || !doc) return null;

  const fileName = deriveFileName(meta, doc);
  const effectiveUrl = blobUrl || meta?.signedUrl || '';
  const isPdf = resolvedMime === 'application/pdf';
  const isImage = resolvedMime.startsWith('image/');
  const expired = secondsLeft === 0;
  const driverLabel = meta?.ownerName || doc.driverName || doc.vehicleRegistrationNumber || 'Driver';

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={`Document preview for ${fileName}`}
      className="fixed inset-0 z-[70] flex items-center justify-center bg-slate-950/70 p-3 sm:p-6"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="flex max-h-[92vh] w-full max-w-5xl flex-col overflow-hidden rounded-2xl bg-white shadow-2xl">
        {/* Header */}
        <div className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-200 px-5 py-4">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <FileText className="h-4 w-4 shrink-0 text-[#1E6BFF]" />
              <h3 className="truncate text-base font-bold text-[#0B1F4B]">{fileName}</h3>
              <StatusBadge
                tone={
                  doc.verificationStatus === 'APPROVED'
                    ? 'success'
                    : doc.verificationStatus === 'REJECTED'
                      ? 'danger'
                      : 'warning'
                }
              >
                {doc.verificationStatus || 'PENDING'}
              </StatusBadge>
              <StatusBadge tone="neutral">{isVehicle ? 'VEHICLE' : 'DRIVER KYC'}</StatusBadge>
            </div>
            <p className="mt-1 text-xs text-slate-600">
              <span className="font-semibold text-slate-800">{driverLabel}</span>
              {' · '}
              {doc.documentType}
              {doc.vehicleRegistrationNumber ? ` · ${doc.vehicleRegistrationNumber}` : ''}
              {' · '}
              Submitted {formatDateTime(meta?.submittedAt || doc.createdAt)}
              {' · '}
              Bucket: <code>{meta?.storageBucket || doc.storageBucket || (isVehicle ? 'vehicle-documents' : 'driver-documents')}</code>
              {' · '}
              {formatBytes(meta?.fileSizeBytes || doc.fileSizeBytes)}
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {secondsLeft !== null && (
              <span
                className={`rounded-full border px-2.5 py-1 text-[11px] font-semibold ${
                  expired
                    ? 'border-rose-200 bg-rose-50 text-rose-700'
                    : 'border-slate-200 bg-slate-50 text-slate-600'
                }`}
              >
                {expired ? 'Link expired' : `Expires in ${Math.floor(secondsLeft / 60)}:${String(secondsLeft % 60).padStart(2, '0')}`}
              </span>
            )}
            <Button variant="outline" size="sm" onClick={() => loadDocument()} disabled={loading}>
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh URL
            </Button>
            <Button variant="primary" size="sm" onClick={handleDownload} disabled={loading || downloading || (!effectiveUrl && !error)}>
              <Download className="h-3.5 w-3.5" />
              {downloading ? 'Downloading…' : 'Download'}
            </Button>
            <button
              type="button"
              aria-label="Close preview"
              onClick={onClose}
              className="rounded-lg border border-slate-200 p-2 text-slate-600 hover:bg-slate-100"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </div>

        {/* Viewer toolbar for images */}
        {!loading && !error && effectiveUrl && isImage && (
          <div className="flex items-center justify-between gap-2 border-b border-slate-100 bg-slate-50 px-5 py-2 text-xs">
            <span className="font-medium text-slate-600">Image controls ({Math.round(zoom * 100)}%)</span>
            <div className="flex items-center gap-1.5">
              <Button variant="outline" size="sm" onClick={() => setZoom((z) => Math.max(0.5, Number((z - 0.25).toFixed(2))))}>
                <ZoomOut className="h-3.5 w-3.5" />
                Zoom out
              </Button>
              <Button variant="outline" size="sm" onClick={() => setZoom(1)}>
                Reset
              </Button>
              <Button variant="outline" size="sm" onClick={() => setZoom((z) => Math.min(3, Number((z + 0.25).toFixed(2))))}>
                <ZoomIn className="h-3.5 w-3.5" />
                Zoom in
              </Button>
              <Button variant="outline" size="sm" onClick={() => setRotation((r) => (r + 90) % 360)}>
                <RotateCw className="h-3.5 w-3.5" />
                Rotate
              </Button>
            </div>
          </div>
        )}

        {/* Content body */}
        <div className="relative flex min-h-[420px] flex-1 items-center justify-center overflow-auto bg-slate-100 p-4">
          {loading && <LoadingState label="Loading private document securely…" />}

          {!loading && error && (
            <div className="max-w-md rounded-xl border border-rose-200 bg-white p-6 text-center shadow-sm">
              <AlertTriangle className="mx-auto h-8 w-8 text-rose-600" />
              <h4 className="mt-3 text-sm font-bold text-slate-900">Document preview unavailable</h4>
              <p className="mt-1.5 text-xs text-slate-600">{error}</p>
              <div className="mt-4 flex justify-center gap-2">
                <Button variant="outline" size="sm" onClick={() => loadDocument()}>
                  <RefreshCw className="h-3.5 w-3.5" />
                  Retry
                </Button>
                {meta?.signedUrl && (
                  <a
                    href={meta.signedUrl}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                  >
                    <ExternalLink className="h-3.5 w-3.5" />
                    Open signed link
                  </a>
                )}
              </div>
            </div>
          )}

          {!loading && !error && !effectiveUrl && (
            <div className="text-center text-sm text-slate-600">
              No preview data returned for this document. Click <strong>Refresh URL</strong> to try again.
            </div>
          )}

          {!loading && !error && effectiveUrl && isPdf && (
            <iframe
              src={effectiveUrl}
              title={`PDF preview: ${fileName}`}
              className="h-[68vh] w-full rounded-lg border border-slate-200 bg-white"
            />
          )}

          {!loading && !error && effectiveUrl && isImage && (
            <div className="flex max-h-[68vh] w-full items-center justify-center overflow-auto">
              <img
                src={effectiveUrl}
                alt={`${doc.documentType} for ${driverLabel}`}
                style={{
                  transform: `scale(${zoom}) rotate(${rotation}deg)`,
                  transformOrigin: 'center center',
                  transition: 'transform 150ms ease',
                }}
                className="max-h-[64vh] max-w-full rounded-lg border border-slate-200 bg-white object-contain shadow-sm"
                onError={() => setError('Unable to render image preview. The signed link may have expired or the file may be corrupted.')}
              />
            </div>
          )}

          {!loading && !error && effectiveUrl && !isPdf && !isImage && (
            <div className="max-w-md rounded-xl border border-slate-200 bg-white p-6 text-center shadow-sm">
              <FileText className="mx-auto h-8 w-8 text-slate-500" />
              <p className="mt-3 text-sm font-semibold text-slate-900">Inline preview not supported for this file type</p>
              <p className="mt-1 text-xs text-slate-600">MIME type: {resolvedMime}. Use Download to inspect the file safely.</p>
              <Button variant="primary" size="sm" className="mt-4" onClick={handleDownload}>
                <Download className="h-3.5 w-3.5" />
                Download file
              </Button>
            </div>
          )}
        </div>

        {/* Footer */}
        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 bg-white px-5 py-3 text-xs text-slate-500">
          <span>Private storage access is restricted to authenticated SUPER_ADMIN sessions. Signed URLs expire automatically.</span>
          {meta?.signedUrl && (
            <a
              href={meta.signedUrl}
              target="_blank"
              rel="noreferrer"
              className="inline-flex items-center gap-1 font-medium text-[#1E6BFF] hover:underline"
            >
              <ExternalLink className="h-3 w-3" />
              Open in new tab
            </a>
          )}
        </div>
      </div>
    </div>
  );
}
