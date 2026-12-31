import { useEffect, useRef, useState } from 'react';
import { AlertTriangle, MapPin, Navigation } from 'lucide-react';
import { integrationsConfig } from '@/services/integrations/integrationsConfig';

const SCRIPT_ID = 'parcel-mithra-google-maps-js';
const BENGALURU_CENTER = { lat: 12.9716, lng: 77.5946 };

let mapsLoadPromise = null;

function loadGoogleMapsScript(apiKey) {
  if (typeof window === 'undefined') {
    return Promise.reject(new Error('Window unavailable'));
  }
  if (window.google?.maps?.Map) {
    return Promise.resolve(window.google.maps);
  }
  if (mapsLoadPromise) {
    return mapsLoadPromise;
  }

  mapsLoadPromise = new Promise((resolve, reject) => {
    const existing = document.getElementById(SCRIPT_ID);
    if (existing) {
      existing.addEventListener('load', () => {
        if (window.google?.maps?.Map) resolve(window.google.maps);
        else reject(new Error('Google Maps failed to initialize.'));
      }, { once: true });
      existing.addEventListener('error', () => {
        mapsLoadPromise = null;
        reject(new Error('Unable to load Google Maps JavaScript API.'));
      }, { once: true });
      return;
    }

    const script = document.createElement('script');
    script.id = SCRIPT_ID;
    script.src = `https://maps.googleapis.com/maps/api/js?key=${encodeURIComponent(apiKey)}`;
    script.async = true;
    script.defer = true;
    script.onload = () => {
      if (window.google?.maps?.Map) {
        resolve(window.google.maps);
      } else {
        mapsLoadPromise = null;
        reject(new Error('Google Maps JavaScript API loaded without Map constructor.'));
      }
    };
    script.onerror = () => {
      mapsLoadPromise = null;
      reject(new Error('Google Maps script failed to load (check network or API key restrictions).'));
    };
    document.head.appendChild(script);
  });

  return mapsLoadPromise;
}

function isValidCoord(lat, lng) {
  return (
    typeof lat === 'number' &&
    typeof lng === 'number' &&
    Number.isFinite(lat) &&
    Number.isFinite(lng) &&
    lat >= -90 &&
    lat <= 90 &&
    lng >= -180 &&
    lng <= 180
  );
}

/**
 * Reusable interactive Google Maps component for Customer, Agent, and Super Admin portals.
 * Uses strictly the browser-restricted {@code VITE_GOOGLE_MAPS_API_KEY} — never server keys.
 * Falls back cleanly to a coordinate/status card when unconfigured or blocked.
 */
export function GoogleDeliveryMap({
  pickup = null,
  drop = null,
  agent = null,
  trips = null,
  selectedBookingId = null,
  onSelectTrip = null,
  stale = false,
  heightClass = 'h-[320px]',
  title = 'Interactive Route Map',
}) {
  const containerRef = useRef(null);
  const mapRef = useRef(null);
  const overlaysRef = useRef([]);
  const [status, setStatus] = useState('idle'); // idle | ready | missing | error
  const [errorMsg, setErrorMsg] = useState('');

  const apiKey = integrationsConfig?.googleMapsApiKey || '';

  useEffect(() => {
    if (!apiKey) {
      setStatus('missing');
      return undefined;
    }

    let cancelled = false;
    const prevAuthFailure = window.gm_authFailure;
    window.gm_authFailure = () => {
      if (!cancelled) {
        setStatus('error');
        setErrorMsg('Google Maps authentication failed. Verify browser HTTP referrer restrictions and Maps JavaScript API enablement.');
      }
      if (typeof prevAuthFailure === 'function') prevAuthFailure();
    };

    loadGoogleMapsScript(apiKey)
      .then((maps) => {
        if (cancelled || !containerRef.current) return;
        if (!mapRef.current) {
          mapRef.current = new maps.Map(containerRef.current, {
            center: BENGALURU_CENTER,
            zoom: 12,
            mapTypeControl: false,
            streetViewControl: false,
            fullscreenControl: true,
          });
        }
        setStatus('ready');
      })
      .catch((err) => {
        if (!cancelled) {
          setStatus('error');
          setErrorMsg(err?.message || 'Unable to render Google Maps.');
        }
      });

    return () => {
      cancelled = true;
      window.gm_authFailure = prevAuthFailure;
    };
  }, [apiKey]);

  useEffect(() => {
    if (status !== 'ready' || !mapRef.current || !window.google?.maps) return;
    const maps = window.google.maps;
    const map = mapRef.current;

    overlaysRef.current.forEach((ov) => ov?.setMap?.(null));
    overlaysRef.current = [];

    const bounds = new maps.LatLngBounds();
    let hasPoints = false;

    const addMarker = (position, markerTitle, label, color, onClick) => {
      const marker = new maps.Marker({
        position,
        map,
        title: markerTitle,
        label: label ? { text: label, color: '#ffffff', fontSize: '11px', fontWeight: '700' } : undefined,
        icon: color
          ? {
              path: maps.SymbolPath.CIRCLE,
              scale: 10,
              fillColor: color,
              fillOpacity: 1,
              strokeColor: '#ffffff',
              strokeWeight: 2,
            }
          : undefined,
      });
      if (typeof onClick === 'function') {
        marker.addListener('click', onClick);
      }
      overlaysRef.current.push(marker);
      bounds.extend(position);
      hasPoints = true;
    };

    if (Array.isArray(trips) && trips.length > 0) {
      trips.forEach((trip) => {
        const isSelected = trip.bookingId === selectedBookingId;
        if (isValidCoord(Number(trip.pickupLatitude), Number(trip.pickupLongitude))) {
          addMarker(
            { lat: Number(trip.pickupLatitude), lng: Number(trip.pickupLongitude) },
            `Pickup: ${trip.bookingNumber}`,
            'P',
            '#1E6BFF',
            () => onSelectTrip?.(trip)
          );
        }
        if (isValidCoord(Number(trip.dropLatitude), Number(trip.dropLongitude))) {
          addMarker(
            { lat: Number(trip.dropLatitude), lng: Number(trip.dropLongitude) },
            `Drop: ${trip.bookingNumber}`,
            'D',
            '#059669',
            () => onSelectTrip?.(trip)
          );
        }
        if (isValidCoord(Number(trip.currentLatitude), Number(trip.currentLongitude))) {
          addMarker(
            { lat: Number(trip.currentLatitude), lng: Number(trip.currentLongitude) },
            `Agent: ${trip.agentName || trip.bookingNumber}`,
            'A',
            trip.staleLocation ? '#D97706' : '#0B1F4B',
            () => onSelectTrip?.(trip)
          );
        }
        if (
          isSelected &&
          isValidCoord(Number(trip.pickupLatitude), Number(trip.pickupLongitude)) &&
          isValidCoord(Number(trip.dropLatitude), Number(trip.dropLongitude))
        ) {
          const path = [
            { lat: Number(trip.pickupLatitude), lng: Number(trip.pickupLongitude) },
            ...(isValidCoord(Number(trip.currentLatitude), Number(trip.currentLongitude))
              ? [{ lat: Number(trip.currentLatitude), lng: Number(trip.currentLongitude) }]
              : []),
            { lat: Number(trip.dropLatitude), lng: Number(trip.dropLongitude) },
          ];
          const line = new maps.Polyline({
            path,
            geodesic: true,
            strokeColor: '#1E6BFF',
            strokeOpacity: 0.85,
            strokeWeight: 4,
            map,
          });
          overlaysRef.current.push(line);
        }
      });
    } else {
      const pLat = Number(pickup?.latitude);
      const pLng = Number(pickup?.longitude);
      const dLat = Number(drop?.latitude);
      const dLng = Number(drop?.longitude);
      const aLat = Number(agent?.latitude);
      const aLng = Number(agent?.longitude);

      const hasPickup = pickup?.latitude != null && isValidCoord(pLat, pLng);
      const hasDrop = drop?.latitude != null && isValidCoord(dLat, dLng);
      const hasAgent = agent?.latitude != null && isValidCoord(aLat, aLng);

      if (hasPickup) addMarker({ lat: pLat, lng: pLng }, pickup.label || 'Pickup', 'P', '#1E6BFF');
      if (hasDrop) addMarker({ lat: dLat, lng: dLng }, drop.label || 'Drop-off', 'D', '#059669');
      if (hasAgent) addMarker({ lat: aLat, lng: aLng }, agent.label || 'Agent', 'A', stale ? '#D97706' : '#0B1F4B');

      if (hasPickup && hasDrop) {
        const line = new maps.Polyline({
          path: [
            { lat: pLat, lng: pLng },
            ...(hasAgent ? [{ lat: aLat, lng: aLng }] : []),
            { lat: dLat, lng: dLng },
          ],
          geodesic: true,
          strokeColor: '#1E6BFF',
          strokeOpacity: 0.85,
          strokeWeight: 4,
          map,
        });
        overlaysRef.current.push(line);
      }
    }

    if (hasPoints) {
      map.fitBounds(bounds, 48);
    } else {
      map.setCenter(BENGALURU_CENTER);
      map.setZoom(12);
    }
  }, [status, pickup, drop, agent, trips, selectedBookingId, stale, onSelectTrip]);

  if (status === 'missing' || status === 'error') {
    const pValid = pickup?.latitude != null && isValidCoord(Number(pickup.latitude), Number(pickup.longitude));
    const dValid = drop?.latitude != null && isValidCoord(Number(drop.latitude), Number(drop.longitude));
    const aValid = agent?.latitude != null && isValidCoord(Number(agent.latitude), Number(agent.longitude));
    return (
      <div className={`flex ${heightClass} flex-col items-center justify-center rounded-xl border border-dashed border-slate-300 bg-slate-50 p-5 text-center`}>
        {status === 'error' ? (
          <AlertTriangle className="mb-2 h-7 w-7 text-amber-600" />
        ) : (
          <Navigation className="mb-2 h-7 w-7 text-[#1E6BFF]" />
        )}
        <p className="text-sm font-semibold text-[#0B1F4B]">{title}</p>
        <p className="mt-1 max-w-md text-xs text-slate-600">
          {status === 'missing'
            ? 'Configure VITE_GOOGLE_MAPS_API_KEY (browser-restricted Maps JavaScript API key) to render the embedded interactive map.'
            : errorMsg}
        </p>
        {(pValid || dValid || aValid) && (
          <div className="mt-3 flex flex-wrap items-center justify-center gap-2 font-mono text-[11px] text-slate-600">
            {pValid && (
              <span className="inline-flex items-center gap-1 rounded bg-white px-2 py-1 ring-1 ring-slate-200">
                <MapPin className="h-3 w-3 text-[#1E6BFF]" />
                P: {Number(pickup.latitude).toFixed(4)}, {Number(pickup.longitude).toFixed(4)}
              </span>
            )}
            {aValid && (
              <span className="inline-flex items-center gap-1 rounded bg-white px-2 py-1 ring-1 ring-slate-200">
                <Navigation className={`h-3 w-3 ${stale ? 'text-amber-600' : 'text-[#0B1F4B]'}`} />
                A: {Number(agent.latitude).toFixed(4)}, {Number(agent.longitude).toFixed(4)}
              </span>
            )}
            {dValid && (
              <span className="inline-flex items-center gap-1 rounded bg-white px-2 py-1 ring-1 ring-slate-200">
                <MapPin className="h-3 w-3 text-emerald-600" />
                D: {Number(drop.latitude).toFixed(4)}, {Number(drop.longitude).toFixed(4)}
              </span>
            )}
          </div>
        )}
      </div>
    );
  }

  return (
    <div className="relative overflow-hidden rounded-xl border border-slate-200 bg-slate-100">
      <div ref={containerRef} aria-label={title} className={`w-full ${heightClass}`} />
      <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 bg-white px-3 py-1.5 text-[11px] text-slate-600">
        <span className="flex items-center gap-3">
          <span><strong className="text-[#1E6BFF]">P</strong> Pickup</span>
          <span><strong className="text-[#0B1F4B]">A</strong> Agent</span>
          <span><strong className="text-emerald-600">D</strong> Drop-off</span>
        </span>
        <span className="text-slate-500">
          Browser GPS pauses in background tabs / locked screens.
        </span>
      </div>
    </div>
  );
}
