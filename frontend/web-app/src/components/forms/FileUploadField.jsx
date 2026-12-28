import { useRef } from 'react';
import { FileCheck2, Upload } from 'lucide-react';
import { StatusBadge } from '@/components/common/StatusBadge';
import { Button } from '@/components/common/Button';

const STATUS_TONE = {
  APPROVED: 'success',
  PENDING: 'warning',
  REJECTED: 'danger',
  NOT_SUBMITTED: 'neutral',
};

export function FileUploadField({
  id,
  label,
  description,
  accept = '.pdf,.jpg,.jpeg,.png',
  status = 'NOT_SUBMITTED',
  fileName,
  uploadedAt,
  error,
  disabled = false,
  onFileSelect,
}) {
  const inputRef = useRef(null);

  const handleChange = (event) => {
    const file = event.target.files?.[0];
    if (!file) return;
    onFileSelect?.(file);
    event.target.value = '';
  };

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <label htmlFor={id} className="text-sm font-semibold text-slate-900">
            {label}
          </label>
          {description && <p className="mt-0.5 text-xs text-slate-500">{description}</p>}
        </div>
        <StatusBadge tone={STATUS_TONE[status] || 'neutral'}>
          {status.replace(/_/g, ' ')}
        </StatusBadge>
      </div>

      <div className="mt-3 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-dashed border-slate-300 bg-slate-50 px-3.5 py-3">
        <div className="flex items-center gap-2.5 text-xs text-slate-600">
          <FileCheck2 className="h-4 w-4 shrink-0 text-slate-400" />
          {fileName ? (
            <div>
              <p className="font-medium text-slate-800">{fileName}</p>
              {uploadedAt && <p className="text-[11px] text-slate-500">Selected {uploadedAt}</p>}
            </div>
          ) : (
            <span>Accepted: PDF, JPG, PNG (max 5 MB)</span>
          )}
        </div>

        <input
          ref={inputRef}
          id={id}
          type="file"
          accept={accept}
          onChange={handleChange}
          disabled={disabled}
          className="sr-only"
        />
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={disabled}
          onClick={() => inputRef.current?.click()}
        >
          <Upload className="h-3.5 w-3.5" />
          {fileName ? 'Replace file' : 'Upload document'}
        </Button>
      </div>

      {error && <p className="mt-2 text-xs text-rose-600">{error}</p>}
    </div>
  );
}
