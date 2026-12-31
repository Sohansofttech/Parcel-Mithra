import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Bike, FileText, ShieldCheck } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { TextInput } from '@/components/forms/TextInput';
import {
  DRIVER_ROUTES,
  KYC_STATUS,
  TWO_WHEELER_TYPES,
  VEHICLE_CATEGORY_TWO_WHEELER,
} from '@/constants/appConstants';
import { useDriverPortal } from '@/modules/driver/context/DriverPortalContext';
import { KycStatusBadge } from '@/modules/driver/components/DriverStatusBadges';
import {
  DriverApiErrorBanner,
  DriverLoadingState,
} from '@/modules/driver/components/DriverStateFeedback';
import {
  normalizeAlphaNumeric,
  validateVehicleForm,
} from '@/modules/driver/utils/driverValidators';
import * as driverVehicleService from '@/services/driver/driverVehicleService';
import { formatErrorMessage } from '@/utils/formatters';

const TWO_WHEELER_LABELS = {
  SCOOTER: 'Scooter',
  MOTORCYCLE: 'Motorcycle',
  ELECTRIC_TWO_WHEELER: 'Electric Two-Wheeler',
};

export function DriverVehiclePage() {
  const { isOffline } = useDriverPortal();

  const [vehicle, setVehicle] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [formValues, setFormValues] = useState({
    id: undefined,
    category: VEHICLE_CATEGORY_TWO_WHEELER,
    twoWheelerType: 'ELECTRIC_TWO_WHEELER',
    make: '',
    model: '',
    registrationNumber: '',
    payloadCapacityKg: '25',
    lengthFt: '1.6',
    widthFt: '1.3',
    heightFt: '1.4',
    insurancePolicyNumber: '',
    insuranceExpiryDate: '',
    isActive: true,
  });

  const [fieldErrors, setFieldErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState(null);
  const [saveSuccess, setSaveSuccess] = useState(null);

  const loadVehicle = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const response = await driverVehicleService.getVehicle();
      const data = response.data;
      setVehicle(data);
      if (data) {
        setFormValues({
          id: data.id,
          category: VEHICLE_CATEGORY_TWO_WHEELER,
          twoWheelerType: data.twoWheelerType || 'ELECTRIC_TWO_WHEELER',
          make: data.make || '',
          model: data.model || '',
          registrationNumber: data.registrationNumber || '',
          payloadCapacityKg:
            data.payloadCapacityKg !== undefined
              ? String(data.payloadCapacityKg)
              : '',
          lengthFt: data.lengthFt !== undefined ? String(data.lengthFt) : '',
          widthFt: data.widthFt !== undefined ? String(data.widthFt) : '',
          heightFt: data.heightFt !== undefined ? String(data.heightFt) : '',
          insurancePolicyNumber: data.insurancePolicyNumber || '',
          insuranceExpiryDate: data.insuranceExpiryDate || '',
          isActive: data.isActive !== false,
        });
      }
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadVehicle();
  }, [loadVehicle]);

  const handleFieldChange = (field) => (event) => {
    const value =
      event.target.type === 'checkbox'
        ? event.target.checked
        : event.target.value;
    setFormValues((prev) => ({
      ...prev,
      [field]: value,
      category: VEHICLE_CATEGORY_TWO_WHEELER,
    }));
    setFieldErrors((prev) => ({ ...prev, [field]: undefined }));
    setSaveError(null);
    setSaveSuccess(null);
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setSaveError(null);
    setSaveSuccess(null);

    const candidate = {
      ...formValues,
      category: VEHICLE_CATEGORY_TWO_WHEELER,
    };
    const { isValid, errors } = validateVehicleForm(candidate);
    if (!isValid) {
      setFieldErrors(errors);
      return;
    }

    setSaving(true);
    try {
      const response = await driverVehicleService.saveVehicle({
        id: formValues.id,
        category: VEHICLE_CATEGORY_TWO_WHEELER,
        twoWheelerType: formValues.twoWheelerType,
        make: formValues.make.trim(),
        model: formValues.model.trim(),
        registrationNumber: normalizeAlphaNumeric(formValues.registrationNumber),
        payloadCapacityKg: Number(formValues.payloadCapacityKg),
        lengthFt: Number(formValues.lengthFt),
        widthFt: Number(formValues.widthFt),
        heightFt: Number(formValues.heightFt),
        insurancePolicyNumber: formValues.insurancePolicyNumber.trim(),
        insuranceExpiryDate: formValues.insuranceExpiryDate,
        isActive: Boolean(formValues.isActive),
      });

      setVehicle(response.data);
      setSaveSuccess('Two-wheeler vehicle details saved.');
    } catch (err) {
      setSaveError(formatErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  if (loading && !vehicle) {
    return <DriverLoadingState label="Loading two-wheeler vehicle profile…" />;
  }

  if (error && !vehicle) {
    return (
      <DriverApiErrorBanner
        error={error}
        title="Unable to load vehicle profile"
        onRetry={loadVehicle}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h2 className="font-display text-2xl font-bold text-slate-900">
              My Two-Wheeler Vehicle
            </h2>
            <StatusBadge tone="info">{VEHICLE_CATEGORY_TWO_WHEELER}</StatusBadge>
          </div>
          <p className="mt-1 text-sm text-slate-600">
            Driver Partner Portal supports two-wheelers only (Scooter, Motorcycle, or Electric Two-Wheeler).
          </p>
        </div>

        <KycStatusBadge
          status={vehicle?.verificationStatus || KYC_STATUS.NOT_SUBMITTED}
        />
      </div>
      {vehicle?.verificationStatus === KYC_STATUS.REJECTED && vehicle?.complianceRejectionReason && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          <strong>Vehicle review feedback:</strong> {vehicle.complianceRejectionReason} Update the vehicle details or documents and resubmit for review.
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-3">
        <form
          onSubmit={handleSubmit}
          noValidate
          className="space-y-5 rounded-xl border border-slate-200 bg-white p-6 shadow-sm lg:col-span-2"
        >
          <div className="flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <Bike className="h-4 w-4 text-brand-600" />
              <h3 className="font-display text-base font-bold text-slate-900">
                Two-Wheeler Specifications
              </h3>
            </div>
            <span className="text-xs font-medium text-slate-500">
              Category locked: TWO_WHEELER
            </span>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label
                htmlFor="veh-two-wheeler-type"
                className="block text-sm font-medium text-slate-700"
              >
                Two-Wheeler Subtype
              </label>
              <select
                id="veh-two-wheeler-type"
                value={formValues.twoWheelerType}
                onChange={handleFieldChange('twoWheelerType')}
                className="block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
              >
                {TWO_WHEELER_TYPES.map((type) => (
                  <option key={type} value={type}>
                    {TWO_WHEELER_LABELS[type] || type}
                  </option>
                ))}
              </select>
              {fieldErrors.twoWheelerType && (
                <p className="text-xs text-rose-600">
                  {fieldErrors.twoWheelerType}
                </p>
              )}
            </div>

            <TextInput
              id="veh-reg-number"
              label="Registration Number"
              value={formValues.registrationNumber}
              onChange={handleFieldChange('registrationNumber')}
              error={fieldErrors.registrationNumber}
              placeholder="KA03MN4821"
              required
            />

            <TextInput
              id="veh-make"
              label="Make"
              value={formValues.make}
              onChange={handleFieldChange('make')}
              error={fieldErrors.make}
              placeholder="Ather / Honda / TVS"
              required
            />

            <TextInput
              id="veh-model"
              label="Model"
              value={formValues.model}
              onChange={handleFieldChange('model')}
              error={fieldErrors.model}
              placeholder="450X Pro / Activa 6G"
              required
            />

            <TextInput
              id="veh-payload-kg"
              type="number"
              step="0.5"
              min="1"
              max="50"
              label="Payload Capacity (kg)"
              value={formValues.payloadCapacityKg}
              onChange={handleFieldChange('payloadCapacityKg')}
              error={fieldErrors.payloadCapacityKg}
              helperText="Allowed two-wheeler range: 1–50 kg"
              required
            />

            <div className="space-y-1.5">
              <label className="block text-sm font-medium text-slate-700">
                Active Status
              </label>
              <label className="flex items-center gap-2.5 rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm text-slate-700">
                <input
                  id="veh-is-active"
                  type="checkbox"
                  checked={formValues.isActive}
                  onChange={handleFieldChange('isActive')}
                  className="h-4 w-4 rounded border-slate-300 text-brand-600 focus:ring-brand-500"
                />
                <span>Vehicle active for Bengaluru parcel dispatch</span>
              </label>
            </div>
          </div>

          <div>
            <h4 className="text-sm font-semibold text-slate-800">
              Cargo Box Dimensions (ft)
            </h4>
            <div className="mt-2 grid gap-4 sm:grid-cols-3">
              <TextInput
                id="veh-length-ft"
                type="number"
                step="0.1"
                label="Length (ft)"
                value={formValues.lengthFt}
                onChange={handleFieldChange('lengthFt')}
                error={fieldErrors.lengthFt}
                required
              />
              <TextInput
                id="veh-width-ft"
                type="number"
                step="0.1"
                label="Width (ft)"
                value={formValues.widthFt}
                onChange={handleFieldChange('widthFt')}
                error={fieldErrors.widthFt}
                required
              />
              <TextInput
                id="veh-height-ft"
                type="number"
                step="0.1"
                label="Height (ft)"
                value={formValues.heightFt}
                onChange={handleFieldChange('heightFt')}
                error={fieldErrors.heightFt}
                required
              />
            </div>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <TextInput
              id="veh-insurance-policy"
              label="Insurance Policy Number"
              value={formValues.insurancePolicyNumber}
              onChange={handleFieldChange('insurancePolicyNumber')}
              error={fieldErrors.insurancePolicyNumber}
              required
            />
            <TextInput
              id="veh-insurance-expiry"
              type="date"
              label="Insurance Expiry Date"
              value={formValues.insuranceExpiryDate}
              onChange={handleFieldChange('insuranceExpiryDate')}
              error={fieldErrors.insuranceExpiryDate}
              required
            />
          </div>

          {saveError && (
            <div
              role="alert"
              className="rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-700"
            >
              {saveError}
            </div>
          )}

          {saveSuccess && (
            <div
              role="status"
              className="rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-xs text-emerald-800"
            >
              {saveSuccess}
            </div>
          )}

          <div className="flex justify-end">
            <Button type="submit" disabled={saving || isOffline}>
              {saving ? 'Saving Vehicle…' : 'Save Two-Wheeler'}
            </Button>
          </div>
        </form>

        {/* Compliance Summary Card */}
        <aside className="space-y-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
            <ShieldCheck className="h-4 w-4 text-brand-600" />
            <h3 className="font-display text-base font-bold text-slate-900">
              Compliance Documents
            </h3>
          </div>

          <dl className="space-y-3 text-xs">
            <div>
              <dt className="text-slate-500">Verification Status</dt>
              <dd className="mt-1">
                <KycStatusBadge
                  status={vehicle?.verificationStatus || KYC_STATUS.NOT_SUBMITTED}
                />
              </dd>
            </div>
            <div>
              <dt className="text-slate-500">RC Document Path</dt>
              <dd className="mt-1 flex items-center gap-1.5 font-mono text-slate-800">
                <FileText className="h-3.5 w-3.5 shrink-0 text-brand-600" />
                <span className="truncate">
                  {vehicle?.rcDocPath || 'Not uploaded yet'}
                </span>
              </dd>
            </div>
            <div>
              <dt className="text-slate-500">Insurance Document Path</dt>
              <dd className="mt-1 flex items-center gap-1.5 font-mono text-slate-800">
                <FileText className="h-3.5 w-3.5 shrink-0 text-brand-600" />
                <span className="truncate">
                  {vehicle?.insuranceDocPath || 'Not uploaded yet'}
                </span>
              </dd>
            </div>
          </dl>

          <Link
            to={DRIVER_ROUTES.onboarding}
            className="inline-flex text-xs font-semibold text-brand-700 hover:underline"
          >
            Update RC or Insurance files in Onboarding →
          </Link>
        </aside>
      </div>
    </div>
  );
}
