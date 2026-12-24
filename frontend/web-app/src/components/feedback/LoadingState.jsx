import { Loader2 } from 'lucide-react';

export function LoadingState({ label = 'Loading PARCEL MITHRA…' }) {
  return (
    <div className="flex items-center justify-center gap-2.5 py-12 text-sm text-slate-600">
      <Loader2 className="h-4 w-4 animate-spin text-brand-600" />
      <span>{label}</span>
    </div>
  );
}
