import { Bike, MapPin, PackagePlus } from 'lucide-react';
import { Link } from 'react-router-dom';
import { EmptyState } from '@/components/feedback/EmptyState';
import { Button } from '@/components/common/Button';

export function CustomerHomePage() {
  return (
    <div className="space-y-6">
      <div className="grid gap-4 sm:grid-cols-3">
        {[
          { label: 'Active Shipments', value: '—', note: 'Connects to GET /api/v1/bookings' },
          { label: 'Saved Locations', value: '—', note: 'Managed per customer account' },
          { label: 'Pending Invoices', value: '—', note: 'Razorpay integration planned' },
        ].map((card) => (
          <div key={card.label} className="rounded-xl border border-slate-200 bg-white p-5">
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{card.label}</p>
            <p className="mt-2 font-display text-2xl font-bold text-slate-900 tabular-nums">
              {card.value}
            </p>
            <p className="mt-1 text-xs text-slate-500">{card.note}</p>
          </div>
        ))}
      </div>

      <EmptyState
        icon={Bike}
        title="PARCEL MITHRA two-wheeler workspace ready"
        description="Once fare estimation and Google Maps geocoding are connected, you will book motorcycles, scooters, and electric two-wheelers (up to 50 kg) across Bengaluru here."
        action={
          <div className="flex flex-wrap justify-center gap-3">
            <Link to="/customer/book">
              <Button size="sm">
                <PackagePlus className="h-4 w-4" />
                View booking route
              </Button>
            </Link>
            <Link to="/customer/tracking">
              <Button variant="outline" size="sm">
                <MapPin className="h-4 w-4" />
                View tracking route
              </Button>
            </Link>
          </div>
        }
      />
    </div>
  );
}
