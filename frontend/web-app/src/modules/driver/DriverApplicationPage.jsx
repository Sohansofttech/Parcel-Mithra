import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, ClipboardList } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { ROUTES } from '@/constants/appConstants';
import apiClient from '@/services/api/apiClient';
import { extractApiError } from '@/services/auth/otpAuthService';

export function DriverApplicationPage() {
  const [licenseNumber, setLicenseNumber] = useState('');
  const [licenseExpiryDate, setLicenseExpiryDate] = useState('');
  const [operatingCity, setOperatingCity] = useState('Bengaluru');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [submitted, setSubmitted] = useState(false);

  async function handleSubmit(event) {
    event.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      await apiClient.post('/customers/driver-application', {
        licenseNumber: licenseNumber.trim(),
        licenseExpiryDate,
        operatingCity: operatingCity.trim(),
      });
      setSubmitted(true);
    } catch (requestError) {
      setError(extractApiError(requestError, 'Unable to submit your driver application. Please try again.'));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <main className="min-h-screen bg-slate-50 px-4 py-10 sm:px-6">
      <section className="mx-auto max-w-xl rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
        <Link to={ROUTES.CUSTOMER} className="inline-flex items-center gap-2 text-sm font-medium text-brand-700 hover:text-brand-900">
          <ArrowLeft className="h-4 w-4" /> Back to customer portal
        </Link>
        {submitted ? (
          <div className="pt-8" role="status">
            <CheckCircle2 className="h-10 w-10 text-emerald-600" />
            <h1 className="mt-4 text-2xl font-bold text-slate-900">Application submitted</h1>
            <p className="mt-2 text-sm leading-6 text-slate-600">
              Your driver application is pending Operations review. You can use the Driver portal after your application is approved and a Driver role is assigned.
            </p>
            <Link to={ROUTES.CUSTOMER} className="mt-6 inline-block text-sm font-semibold text-brand-700">Continue to customer portal</Link>
          </div>
        ) : (
          <>
            <div className="mt-7 flex items-center gap-3">
              <span className="rounded-xl bg-blue-50 p-3 text-brand-700"><ClipboardList className="h-6 w-6" /></span>
              <div>
                <h1 className="text-2xl font-bold text-slate-900">Driver partner application</h1>
                <p className="mt-1 text-sm text-slate-600">Submit your initial details for review.</p>
              </div>
            </div>
            <form className="mt-6 space-y-4" onSubmit={handleSubmit}>
              <label className="block text-sm font-medium text-slate-700">
                Driving licence number
                <input required maxLength={40} value={licenseNumber} onChange={(event) => setLicenseNumber(event.target.value)} className="mt-1.5 w-full rounded-lg border border-slate-300 px-3 py-2.5 text-slate-900 outline-none focus:border-blue-600 focus:ring-2 focus:ring-blue-600/15" />
              </label>
              <label className="block text-sm font-medium text-slate-700">
                Licence expiry date
                <input required type="date" min={new Date().toISOString().slice(0, 10)} value={licenseExpiryDate} onChange={(event) => setLicenseExpiryDate(event.target.value)} className="mt-1.5 w-full rounded-lg border border-slate-300 px-3 py-2.5 text-slate-900 outline-none focus:border-blue-600 focus:ring-2 focus:ring-blue-600/15" />
              </label>
              <label className="block text-sm font-medium text-slate-700">
                Operating city
                <input required maxLength={80} value={operatingCity} onChange={(event) => setOperatingCity(event.target.value)} className="mt-1.5 w-full rounded-lg border border-slate-300 px-3 py-2.5 text-slate-900 outline-none focus:border-blue-600 focus:ring-2 focus:ring-blue-600/15" />
              </label>
              {error && <p role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-sm text-rose-700">{error}</p>}
              <p className="text-xs leading-5 text-slate-500">Submitting an application does not grant Driver dashboard access. Operations must review and approve your KYC.</p>
              <Button type="submit" className="w-full" disabled={submitting}>{submitting ? 'Submitting…' : 'Submit application'}</Button>
            </form>
          </>
        )}
      </section>
    </main>
  );
}
