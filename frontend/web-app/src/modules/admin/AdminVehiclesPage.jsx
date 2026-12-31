import { useCallback, useEffect, useState } from 'react';
import { Bike, RefreshCw, Search } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { useAuth } from '@/hooks/useAuth';
import { adminApi } from '@/services/api/adminService';
import { LOCAL_DEMO_MODE, MAX_TWO_WHEELER_PAYLOAD_KG, TWO_WHEELER_CATEGORIES } from '@/constants/appConstants';
import { formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader, PaginationBar } from './components/AdminUi';
import { DocumentPreviewModal } from './components/DocumentPreviewModal';

export function AdminVehiclesPage() {
  const { accessToken } = useAuth();
  const demoPreview = LOCAL_DEMO_MODE && !accessToken;
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(!demoPreview);
  const [error, setError] = useState(null);
  const [selectedVehicle, setSelectedVehicle] = useState(null);
  const [vehicleDocuments, setVehicleDocuments] = useState([]);
  const [documentsLoading, setDocumentsLoading] = useState(false);
  const [previewDoc, setPreviewDoc] = useState(null);

  const load = useCallback(async (signal) => {
    if (demoPreview) {
      setLoading(false);
      setError(null);
      setResult({ items: [], totalPages: 0, totalElements: 0 });
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const res = await adminApi.getVehicles({ search, category, page, size: 20 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [demoPreview, search, category, page]);

  const openReview = async (vehicle) => {
    setSelectedVehicle(vehicle);
    setDocumentsLoading(true);
    try {
      const response = await adminApi.getVehicleDocuments(vehicle.id);
      setVehicleDocuments(Array.isArray(response.data) ? response.data : []);
    } catch (requestError) { setError(formatErrorMessage(requestError)); }
    finally { setDocumentsLoading(false); }
  };

  const reviewVehicle = async (status) => {
    if (!selectedVehicle) return;
    const reason = status === 'REJECTED' ? window.prompt('Required vehicle rejection reason') : undefined;
    if (status === 'REJECTED' && !reason) return;
    if (!window.confirm(`${status === 'APPROVED' ? 'Approve' : 'Reject'} vehicle ${selectedVehicle.registrationNumber}?`)) return;
    try { await adminApi.reviewVehicle(selectedVehicle.id, { status, reason }); setSelectedVehicle(null); await load(); }
    catch (requestError) { setError(formatErrorMessage(requestError)); }
  };

  const reviewDocument = async (document, status) => {
    const reason = status === 'REJECTED' ? window.prompt('Required document rejection reason') : undefined;
    if (status === 'REJECTED' && !reason) return;
    if (!window.confirm(`${status === 'APPROVED' ? 'Approve' : 'Reject'} ${document.documentType}?`)) return;
    try {
      await adminApi.reviewVehicleDocument(selectedVehicle.id, document.id, { status, reason });
      const response = await adminApi.getVehicleDocuments(selectedVehicle.id);
      setVehicleDocuments(response.data || []);
      await load();
    } catch (requestError) { setError(formatErrorMessage(requestError)); }
  };

  const previewDocument = (document) => {
    setPreviewDoc({
      ...document,
      vehicleId: selectedVehicle?.id,
      vehicleRegistrationNumber: selectedVehicle?.registrationNumber,
      driverName: selectedVehicle?.driverName,
      sourceType: 'VEHICLE',
    });
  };

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  return (
    <div className="space-y-6">
      <PageHeader
        title="Two-Wheeler Fleet"
        description={`Inspect registered motorcycles, scooters, and electric two-wheelers (max ${MAX_TWO_WHEELER_PAYLOAD_KG} kg payload), riders, and compliance status.`}
        actions={
          <Button variant="outline" size="sm" onClick={() => load()} disabled={loading}>
            <RefreshCw className="h-3.5 w-3.5" />
            Refresh
          </Button>
        }
      />
      <div className="flex flex-wrap gap-3 rounded-xl border border-slate-200 bg-white p-4">
        <div className="relative min-w-[220px] flex-1 max-w-md">
          <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input
            type="search"
            value={search}
            onChange={(e) => {
              setPage(0);
              setSearch(e.target.value);
            }}
            placeholder="Search registration number or driver…"
            className="w-full rounded-lg border border-slate-300 py-2 pl-9 pr-3 text-sm focus:border-[#1E6BFF] focus:outline-none focus:ring-2 focus:ring-[#1E6BFF]/20"
          />
        </div>
        <select
          value={category}
          aria-label="Filter by two-wheeler category"
          onChange={(e) => {
            setPage(0);
            setCategory(e.target.value);
          }}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
        >
          <option value="">All Two-Wheelers</option>
          {TWO_WHEELER_CATEGORIES.map((cat) => (
            <option key={cat.code} value={cat.code}>
              {cat.label}
            </option>
          ))}
        </select>
      </div>
      {demoPreview && <LocalDemoBanner moduleName="Two-Wheeler Fleet" />}
      <ApiErrorBanner message={error} onRetry={() => load()} />
      {loading && <LoadingState label="Loading two-wheeler fleet…" />}
      {!loading && !error && result.items.length === 0 && (
        <EmptyState
          icon={Bike}
          title="No two-wheelers registered"
          description="No motorcycles, scooters, or electric two-wheelers matched your filter."
        />
      )}
      {!loading && result.items.length > 0 && (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-600">
                <tr>
                  <th className="px-4 py-3">Registration</th>
                  <th className="px-4 py-3">Category</th>
                  <th className="px-4 py-3">Model</th>
                  <th className="px-4 py-3">Driver</th>
                  <th className="px-4 py-3">Payload (kg)</th>
                  <th className="px-4 py-3">Compliance</th>
                  <th className="px-4 py-3">Availability</th>
                  <th className="px-4 py-3">Review</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {result.items.map((v) => (
                  <tr key={v.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-semibold text-[#0B1F4B]">{v.registrationNumber}</td>
                    <td className="px-4 py-3">{v.categoryName}</td>
                    <td className="px-4 py-3">{[v.make,v.model].filter(Boolean).join(' ') || '—'}</td>
                    <td className="px-4 py-3">{v.driverName}</td>
                    <td className="px-4 py-3 tabular-nums">{v.payloadCapacityKg}</td>
                    <td className="px-4 py-3">
                      <StatusBadge tone={v.complianceStatus === 'APPROVED' ? 'success' : v.complianceStatus === 'REJECTED' ? 'danger' : 'warning'}>
                        {v.complianceStatus}
                      </StatusBadge>
                    </td>
                    <td className="px-4 py-3">
                      <StatusBadge tone={v.available ? 'success' : 'neutral'}>{v.available ? 'AVAILABLE' : 'UNAVAILABLE'}</StatusBadge>
                    </td>
                    <td className="px-4 py-3"><Button size="sm" variant="outline" onClick={()=>openReview(v)}>Review</Button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <PaginationBar page={page} totalPages={result.totalPages} totalElements={result.totalElements} onPageChange={setPage} />
        </div>
      )}
      {selectedVehicle && <div role="dialog" aria-modal="true" className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4"><div className="max-h-[90vh] w-full max-w-3xl overflow-y-auto rounded-xl bg-white p-5 shadow-xl"><div className="flex justify-between gap-3"><div><h3 className="text-lg font-bold">Vehicle review · {selectedVehicle.registrationNumber}</h3><p className="mt-1 text-sm text-slate-600">{selectedVehicle.driverName} · {selectedVehicle.categoryName} · {[selectedVehicle.make,selectedVehicle.model].filter(Boolean).join(' ')}</p></div><Button variant="outline" onClick={()=>setSelectedVehicle(null)}>Close</Button></div><div className="mt-4 flex flex-wrap items-center gap-3"><StatusBadge tone={selectedVehicle.complianceStatus==='APPROVED'?'success':selectedVehicle.complianceStatus==='REJECTED'?'danger':'warning'}>{selectedVehicle.complianceStatus}</StatusBadge>{selectedVehicle.complianceReviewedAt&&<span className="text-xs text-slate-500">Reviewed {new Date(selectedVehicle.complianceReviewedAt).toLocaleString()}</span>}{selectedVehicle.complianceRejectionReason&&<span className="text-sm text-rose-700">{selectedVehicle.complianceRejectionReason}</span>}</div><h4 className="mt-5 font-semibold">Vehicle documents</h4>{documentsLoading?<LoadingState label="Loading vehicle documents…"/>:vehicleDocuments.length===0?<p className="mt-2 text-sm text-slate-500">No uploaded vehicle documents.</p>:<div className="mt-2 divide-y rounded-lg border">{vehicleDocuments.map((document)=><div key={document.id} className="flex flex-wrap items-center justify-between gap-3 p-3"><div><b>{document.documentType}</b><div className="text-xs text-slate-500">{document.storagePath}</div>{document.rejectionReason&&<div className="text-xs text-rose-700">{document.rejectionReason}</div>}</div><div className="flex items-center gap-2"><StatusBadge tone={document.verificationStatus==='APPROVED'?'success':document.verificationStatus==='REJECTED'?'danger':'warning'}>{document.verificationStatus}</StatusBadge><Button size="sm" variant="outline" onClick={()=>previewDocument(document)}>Preview</Button><Button size="sm" variant="outline" disabled={document.verificationStatus==='APPROVED'} onClick={()=>reviewDocument(document,'APPROVED')}>Approve</Button><Button size="sm" variant="outline" disabled={document.verificationStatus==='REJECTED'} onClick={()=>reviewDocument(document,'REJECTED')}>Reject</Button></div></div>)}</div>}<div className="mt-5 flex justify-end gap-2 border-t pt-4"><Button variant="outline" disabled={selectedVehicle.complianceStatus==='APPROVED'} onClick={()=>reviewVehicle('APPROVED')}>Approve vehicle</Button><Button variant="outline" disabled={selectedVehicle.complianceStatus==='REJECTED'} onClick={()=>reviewVehicle('REJECTED')}>Reject vehicle</Button></div></div></div>}
      <DocumentPreviewModal open={Boolean(previewDoc)} document={previewDoc} onClose={() => setPreviewDoc(null)} />
    </div>
  );
}
