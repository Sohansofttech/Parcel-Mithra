import { useEffect, useState } from 'react';
import { Check, MapPin } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { BENGALURU_SERVICE_ZONES } from '@/constants/appConstants';
import { cn, formatErrorMessage } from '@/utils/formatters';

const RADIUS_OPTIONS = [3, 5, 8, 10];

export function ServiceAreaSelector({
  serviceAreas = [],
  serviceRadiusKm = 5,
  isOffline = false,
  saving = false,
  onSaveServiceAreas,
}) {
  const [selectedZones, setSelectedZones] = useState(serviceAreas);
  const [radiusKm, setRadiusKm] = useState(serviceRadiusKm);
  const [validationError, setValidationError] = useState(null);
  const [saveMessage, setSaveMessage] = useState(null);

  useEffect(() => {
    setSelectedZones(serviceAreas);
  }, [serviceAreas]);

  useEffect(() => {
    setRadiusKm(serviceRadiusKm);
  }, [serviceRadiusKm]);

  const toggleZone = (zone) => {
    setValidationError(null);
    setSaveMessage(null);
    setSelectedZones((prev) =>
      prev.includes(zone) ? prev.filter((item) => item !== zone) : [...prev, zone]
    );
  };

  const handleSave = async (event) => {
    event.preventDefault();
    setValidationError(null);
    setSaveMessage(null);

    if (selectedZones.length === 0) {
      setValidationError('Select at least one Bengaluru delivery zone.');
      return;
    }

    try {
      await onSaveServiceAreas({
        serviceAreas: selectedZones,
        serviceRadiusKm: radiusKm,
      });
      setSaveMessage('Preferred service areas and pickup radius saved.');
    } catch (err) {
      setValidationError(formatErrorMessage(err));
    }
  };

  return (
    <form
      onSubmit={handleSave}
      className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm"
    >
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
            <MapPin className="h-4 w-4 text-brand-600" />
            Bengaluru Service Areas
          </h2>
          <p className="mt-1 text-xs text-slate-500">
            Choose preferred two-wheeler zones and maximum pickup radius.
          </p>
        </div>
        <span className="rounded-full bg-brand-50 px-2.5 py-1 text-xs font-medium text-brand-700">
          {selectedZones.length} selected · {radiusKm} km radius
        </span>
      </div>

      <div className="mt-4 flex flex-wrap gap-2">
        {BENGALURU_SERVICE_ZONES.map((zone) => {
          const active = selectedZones.includes(zone);
          return (
            <button
              key={zone}
              type="button"
              onClick={() => toggleZone(zone)}
              aria-pressed={active}
              className={cn(
                'inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-medium transition',
                active
                  ? 'border-brand-600 bg-brand-50 text-brand-800'
                  : 'border-slate-200 bg-white text-slate-600 hover:border-slate-300 hover:bg-slate-50'
              )}
            >
              {active && <Check className="h-3.5 w-3.5 text-brand-600" />}
              <span>{zone}</span>
            </button>
          );
        })}
      </div>

      <div className="mt-5">
        <p className="text-xs font-medium text-slate-700">Max Pickup Radius</p>
        <div className="mt-2 flex flex-wrap gap-2">
          {RADIUS_OPTIONS.map((km) => {
            const active = Number(radiusKm) === km;
            return (
              <button
                key={km}
                type="button"
                onClick={() => {
                  setRadiusKm(km);
                  setSaveMessage(null);
                }}
                aria-pressed={active}
                className={cn(
                  'rounded-lg border px-3 py-1.5 text-xs font-semibold tabular-nums transition',
                  active
                    ? 'border-brand-600 bg-brand-600 text-white'
                    : 'border-slate-200 bg-slate-50 text-slate-700 hover:bg-slate-100'
                )}
              >
                {km} km
              </button>
            );
          })}
        </div>
      </div>

      {validationError && (
        <p role="alert" className="mt-3 text-xs text-rose-600">
          {validationError}
        </p>
      )}
      {saveMessage && (
        <p role="status" className="mt-3 text-xs text-emerald-700">
          {saveMessage}
        </p>
      )}

      <div className="mt-4 flex justify-end">
        <Button type="submit" size="sm" disabled={saving || isOffline}>
          {saving ? 'Saving…' : 'Save Service Areas'}
        </Button>
      </div>
    </form>
  );
}
