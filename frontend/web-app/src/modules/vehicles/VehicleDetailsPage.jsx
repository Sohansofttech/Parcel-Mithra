import { useEffect, useMemo, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, Download, Edit3, FileText, Save, ShieldCheck, Truck, X } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { DemoDataBanner } from '@/components/common/DemoDataBanner';
import { StatusBadge } from '@/components/common/StatusBadge';
import { EmptyState } from '@/components/feedback/EmptyState';
import { LoadingState } from '@/components/feedback/LoadingState';
import { FileUploadField } from '@/components/forms/FileUploadField';
import { SelectInput } from '@/components/forms/SelectInput';
import { TextInput } from '@/components/forms/TextInput';
import { vehicleService } from '@/services/api/vehicleService';
import { COMPLIANCE_STATUS, VEHICLE_DOCUMENT_TYPES } from '@/constants/appConstants';

const COMPLIANCE_TONE = {
  [COMPLIANCE_STATUS.APPROVED]: 'success',
  [COMPLIANCE_STATUS.PENDING]: 'warning',
  [COMPLIANCE_STATUS.REJECTED]: 'danger',
  [COMPLIANCE_STATUS.NOT_SUBMITTED]: 'neutral',
};

const MAX_FILE_BYTES = 10 * 1024 * 1024;
const ALLOWED_TYPES = ['application/pdf', 'image/jpeg', 'image/png'];

export function VehicleDetailsPage({ backPath = '/driver/vehicle' }) {
  const { id } = useParams();
  const [vehicle, setVehicle] = useState(null);
  const [categories, setCategories] = useState([]);
  const [documents, setDocuments] = useState([]);
  const [form, setForm] = useState(null);
  const [isDemo, setIsDemo] = useState(false);
  const [loading, setLoading] = useState(true);
  const [isEditing, setIsEditing] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [successMsg, setSuccessMsg] = useState('');

  const [docType, setDocType] = useState(VEHICLE_DOCUMENT_TYPES[0].value);
  const [docExpiry, setDocExpiry] = useState('');
  const [docError, setDocError] = useState('');
  const [uploadingDoc, setUploadingDoc] = useState(false);

  const loadVehicle = async () => {
    setLoading(true);
    setError('');
    try {
      const [vehRes, catRes, docsRes] = await Promise.all([
        vehicleService.getVehicleById(id),
        vehicleService.getCategories(),
        vehicleService.getDocuments(id),
      ]);
      setVehicle(vehRes.data);
      setForm(vehRes.data);
      setCategories(catRes.data || []);
      setDocuments(docsRes.data || []);
      setIsDemo(Boolean(vehRes.isDemo || catRes.isDemo || docsRes.isDemo));
    } catch (err) {
      setError(
        err?.response?.data?.message || err.message || 'Unable to load vehicle details.'
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadVehicle();
  }, [id]);

  const categoryMap = useMemo(() => {
    const map = new Map();
    categories.forEach((c) => map.set(c.id, c));
    return map;
  }, [categories]);

  const validate = () => {
    const errors = {};
    if (!form.categoryId) errors.categoryId = 'Vehicle category is required.';
    if (!form.registrationNumber?.trim()) {
      errors.registrationNumber = 'Registration number is required.';
    } else if (form.registrationNumber.trim().length > 25) {
      errors.registrationNumber = 'Registration number must not exceed 25 characters.';
    }
    if (form.manufactureYear !== '' && form.manufactureYear != null) {
      const year = Number(form.manufactureYear);
      if (!Number.isInteger(year) || year < 1995 || year > 2035) {
        errors.manufactureYear = 'Manufacture year must be between 1995 and 2035.';
      }
    }
    const selectedCat = categoryMap.get(form.categoryId);
    const maxAllowed = selectedCat ? Math.min(50, Number(selectedCat.maxPayloadKg)) : 50;
    const cap = Number(form.payloadCapacityKg);
    if (!form.payloadCapacityKg || Number.isNaN(cap) || cap <= 0) {
      errors.payloadCapacityKg = 'Payload capacity must be greater than 0 kg.';
    } else if (cap > maxAllowed) {
      errors.payloadCapacityKg = `Payload capacity must not exceed ${maxAllowed} kg.`;
    }
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSave = async (event) => {
    event.preventDefault();
    setError('');
    setSuccessMsg('');
    if (!validate()) return;

    setSaving(true);
    try {
      const res = await vehicleService.updateVehicle(id, form);
      setVehicle(res.data);
      setForm(res.data);
      setIsDemo(res.isDemo);
      setIsEditing(false);
      setSuccessMsg('Vehicle information updated successfully.');
    } catch (err) {
      setError(
        err?.response?.data?.message || err.message || 'Failed to update vehicle.'
      );
    } finally {
      setSaving(false);
    }
  };

  const handleDocumentUpload = async (file) => {
    setDocError('');
    setSuccessMsg('');
    if (!ALLOWED_TYPES.includes(file.type)) {
      setDocError('Unsupported file type. Upload PDF, JPG, or PNG.');
      return;
    }
    if (file.size <= 0 || file.size > MAX_FILE_BYTES) {
      setDocError('File size must be between 1 byte and 10 MB.');
      return;
    }

    setUploadingDoc(true);
    try {
      const res = await vehicleService.registerDocument(id, {
        documentType: docType,
        file,
        expiryDate: docExpiry || null,
      });
      setDocuments((prev) => [res.data, ...prev]);
      setDocExpiry('');
      setSuccessMsg(
        res.uploadedToStorage
          ? `${docType} document uploaded and queued for review.`
          : `${docType} metadata registered (Storage upload skipped because signedUploadUrl is not configured).`
      );
    } catch (err) {
      setDocError(
        err?.response?.data?.message || err.message || 'Failed to register vehicle document.'
      );
    } finally {
      setUploadingDoc(false);
    }
  };

  const handleDownloadDocument = async (docId) => {
    setDocError('');
    try {
      const res = await vehicleService.getDocumentDownloadUrl(id, docId);
      if (res?.signedUrl) {
        window.open(res.signedUrl, '_blank', 'noopener,noreferrer');
      }
    } catch (err) {
      setDocError(
        err?.response?.data?.message || err.message || 'Unable to generate signed download URL.'
      );
    }
  };

  if (loading) return <LoadingState label="Loading vehicle details…" />;

  if (!vehicle) {
    return (
      <EmptyState
        icon={Truck}
        title="Vehicle not found"
        description="The requested vehicle record could not be located."
        action={
          <Link to={backPath}>
            <Button size="sm" variant="outline">
              <ArrowLeft className="h-4 w-4" />
              Back to Vehicles
            </Button>
          </Link>
        }
      />
    );
  }

  const category = categoryMap.get(vehicle.categoryId);

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      {isDemo && <DemoDataBanner endpoint={`GET / PUT /api/v1/vehicles/${id}`} />}

      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <Link
            to={backPath}
            className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-slate-200 bg-white text-slate-600 hover:bg-slate-50"
            aria-label="Back to vehicle list"
          >
            <ArrowLeft className="h-4 w-4" />
          </Link>
          <div>
            <div className="flex flex-wrap items-center gap-2.5">
              <h2 className="font-mono text-xl font-bold text-brand-900">
                {vehicle.registrationNumber}
              </h2>
              <StatusBadge tone={COMPLIANCE_TONE[vehicle.complianceStatus] || 'neutral'}>
                <ShieldCheck className="h-3.5 w-3.5" />
                {(vehicle.complianceStatus || 'PENDING').replace(/_/g, ' ')}
              </StatusBadge>
            </div>
            <p className="text-sm text-slate-500">
              {[vehicle.make, vehicle.model].filter(Boolean).join(' ') || 'Vehicle'} ·{' '}
              {category ? category.displayName : vehicle.categoryId}
            </p>
          </div>
        </div>

        {!isEditing && (
          <Button size="sm" onClick={() => setIsEditing(true)}>
            <Edit3 className="h-4 w-4" />
            Edit Vehicle
          </Button>
        )}
      </div>

      {successMsg && (
        <div role="status" className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800">
          <CheckCircle2 className="h-4 w-4 text-emerald-600" />
          {successMsg}
        </div>
      )}

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          {error}
        </div>
      )}

      {isEditing ? (
        <form onSubmit={handleSave} noValidate className="space-y-5 rounded-xl border border-slate-200 bg-white p-6">
          <h3 className="font-display text-base font-bold text-slate-900">Edit Vehicle Specifications</h3>
          <div className="grid gap-4 sm:grid-cols-2">
            <SelectInput
              id="edit-cat"
              label="Vehicle Category"
              value={form.categoryId || ''}
              options={
                categories.length > 0
                  ? categories.map((c) => ({
                      value: c.id,
                      label: `${c.displayName} (max ${c.maxPayloadKg} kg)`,
                    }))
                  : [{ value: form.categoryId || '', label: form.categoryId || 'Current category' }]
              }
              onChange={(e) => setForm({ ...form, categoryId: e.target.value })}
              error={fieldErrors.categoryId}
              required
            />
            <TextInput
              id="edit-reg"
              label="Registration Number"
              maxLength={25}
              value={form.registrationNumber || ''}
              onChange={(e) => setForm({ ...form, registrationNumber: e.target.value.toUpperCase() })}
              error={fieldErrors.registrationNumber}
              required
            />
            <TextInput
              id="edit-make"
              label="Make"
              maxLength={80}
              value={form.make || ''}
              onChange={(e) => setForm({ ...form, make: e.target.value })}
            />
            <TextInput
              id="edit-model"
              label="Model"
              maxLength={80}
              value={form.model || ''}
              onChange={(e) => setForm({ ...form, model: e.target.value })}
            />
            <TextInput
              id="edit-year"
              type="number"
              label="Manufacture Year (1995–2035)"
              value={form.manufactureYear ?? ''}
              onChange={(e) => setForm({ ...form, manufactureYear: e.target.value })}
              error={fieldErrors.manufactureYear}
            />
            <TextInput
              id="edit-cap"
              type="number"
              step="0.01"
              label="Payload Capacity (kg, max 50)"
              value={form.payloadCapacityKg ?? ''}
              onChange={(e) => setForm({ ...form, payloadCapacityKg: e.target.value })}
              error={fieldErrors.payloadCapacityKg}
              required
            />
          </div>

          <label className="inline-flex cursor-pointer items-center gap-2 text-sm text-slate-700">
            <input
              type="checkbox"
              checked={Boolean(form.isAvailable)}
              disabled={vehicle.complianceStatus !== COMPLIANCE_STATUS.APPROVED}
              onChange={(e) => setForm({ ...form, isAvailable: e.target.checked })}
              className="h-4 w-4 rounded border-slate-300 text-brand-600 focus:ring-brand-500 disabled:opacity-50"
            />
            <span>
              Available for dispatch{' '}
              {vehicle.complianceStatus !== COMPLIANCE_STATUS.APPROVED &&
                '(requires APPROVED compliance)'}
            </span>
          </label>

          <div className="flex justify-end gap-2.5 border-t border-slate-100 pt-4">
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => {
                setForm(vehicle);
                setFieldErrors({});
                setIsEditing(false);
              }}
              disabled={saving}
            >
              <X className="h-4 w-4" />
              Cancel
            </Button>
            <Button type="submit" size="sm" disabled={saving}>
              <Save className="h-4 w-4" />
              {saving ? 'Saving…' : 'Save Vehicle'}
            </Button>
          </div>
        </form>
      ) : (
        <section className="rounded-xl border border-slate-200 bg-white p-6">
          <h3 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
            <Truck className="h-5 w-5 text-brand-600" />
            Vehicle Specifications
          </h3>
          <dl className="mt-4 grid gap-4 text-sm sm:grid-cols-2">
            {[
              { label: 'Registration Number', value: vehicle.registrationNumber },
              { label: 'Category', value: category ? category.displayName : vehicle.categoryId },
              { label: 'Make', value: vehicle.make || '—' },
              { label: 'Model', value: vehicle.model || '—' },
              { label: 'Manufacture Year', value: vehicle.manufactureYear || '—' },
              { label: 'Payload Capacity', value: `${vehicle.payloadCapacityKg} kg` },
              { label: 'Compliance Status', value: vehicle.complianceStatus || 'PENDING' },
              { label: 'Dispatch Availability', value: vehicle.isAvailable ? 'Available' : 'Unavailable' },
            ].map((item) => (
              <div key={item.label} className="flex justify-between gap-4 border-b border-slate-100 pb-2">
                <dt className="text-slate-500">{item.label}</dt>
                <dd className="font-medium text-slate-900">{item.value}</dd>
              </div>
            ))}
          </dl>
        </section>
      )}

      {/* Vehicle Compliance Documents */}
      <section className="space-y-4 rounded-xl border border-slate-200 bg-white p-6">
        <div className="flex items-center gap-2">
          <FileText className="h-5 w-5 text-brand-600" />
          <h3 className="font-display text-base font-bold text-slate-900">
            Vehicle Compliance Documents
          </h3>
        </div>

        <div className="grid gap-4 sm:grid-cols-2">
          <SelectInput
            id="vdoc-type"
            label="Document Type"
            value={docType}
            options={VEHICLE_DOCUMENT_TYPES}
            onChange={(e) => setDocType(e.target.value)}
          />
          <TextInput
            id="vdoc-expiry"
            type="date"
            label="Expiry Date (Optional)"
            value={docExpiry}
            onChange={(e) => setDocExpiry(e.target.value)}
          />
        </div>

        <FileUploadField
          id="vdoc-file"
          label={`Upload ${docType} Document`}
          description="PDF, JPG, or PNG up to 10 MB (stored in private vehicle-documents bucket)"
          status={COMPLIANCE_STATUS.NOT_SUBMITTED}
          disabled={uploadingDoc}
          error={docError}
          onFileSelect={handleDocumentUpload}
        />

        {documents.length > 0 && (
          <ul className="divide-y divide-slate-100 rounded-xl border border-slate-200">
            {documents.map((doc) => (
              <li key={doc.id} className="flex flex-wrap items-center justify-between gap-3 p-4">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="text-sm font-semibold text-slate-900">{doc.documentType}</span>
                    <StatusBadge tone={COMPLIANCE_TONE[doc.verificationStatus] || 'neutral'}>
                      {doc.verificationStatus}
                    </StatusBadge>
                  </div>
                  <p className="mt-0.5 text-xs text-slate-500">
                    {doc.mimeType} · {Math.round((doc.fileSizeBytes || 0) / 1024)} KB
                    {doc.expiryDate ? ` · Expires ${doc.expiryDate}` : ''}
                  </p>
                  {doc.rejectionReason && (
                    <p className="mt-1 text-xs text-rose-600">Rejection reason: {doc.rejectionReason}</p>
                  )}
                </div>

                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => handleDownloadDocument(doc.id)}
                >
                  <Download className="h-3.5 w-3.5" />
                  Download
                </Button>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}
