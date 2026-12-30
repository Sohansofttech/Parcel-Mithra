import { useEffect, useRef, useState } from 'react';
import { ExternalLink, MapPin, Navigation } from 'lucide-react';
import { integrationsConfig } from '@/services/integrations/integrationsConfig';
import { formatDateTime } from '@/utils/formatters';

let googleMapsScriptPromise = null;

function loadGoogleMapsScript(apiKey) {
  if (typeof window === 'undefined') {
    return Promise.reject(new Error('Window is not available.'));
  }
  if (window.google?.maps) {
    return Promise.resolve(window.google.maps);
  }
  if (googleMapsScriptPromise) {
    return googleMapsScriptPromise;
  }

  googleMapsScriptPromise = new Promise((resolve, reject) => {
    const existing = document.querySelector('script[data-parcel-mithra-gmaps="true"]');
    if (existing) {
      if (window.google?.maps) {
        resolve(window.google.maps);
        return;
      }
      const handleLoad = () => {
        existing.removeEventListener('load', handleLoad);
        existing.removeEventListener('error', handleError);
        if (window.google?.maps) {
          resolve(window.google.maps);
        } else {
          googleMapsScriptPromise = null;
          reject(new Error('Google Maps SDK unavailable after script load.'));
        }
      };
      const handleError = () => {
        existing.removeEventListener('load', handleLoad);
        existing.removeEventListener('error', handleError);
        googleMapsScriptPromise = null;
        existing.remove();
        reject(new Error('Failed to load Google Maps script.'));
      };
      existing.addEventListener('load', handleLoad);
      existing.addEventListener('error', handleError);
      return;
    }

    const script = document.createElement('script');
    script.src = `https://maps.googleapis.com/maps/api/js?key=${encodeURIComponent(apiKey)}`;
    script.async = true;
    script.defer = true;
    script.dataset.parcelMithraGmaps = 'true';
    script.onload = () => {
      if (window.google?.maps) {
        resolve(window.google.maps);
      } else {
        googleMapsScriptPromise = null;
        script.remove();
        reject(new Error('Google Maps SDK unavailable after script load.'));
      }
    };
    script.onerror = () => {
      googleMapsScriptPromise = null;
      script.remove();
      reject(new Error('Failed to load Google Maps script.'));
    };
    document.head.appendChild(script);
  });

  return googleMapsScriptPromise;
}

function buildGoogleMapsPinUrl(lat, lng) {
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${lat},${lng}`)}`;
}

function isPresentNumeric(value) {
  if (value === null || value === undefined || typeof value === 'boolean') {
    return false;
  }
  if (typeof value === 'string' && value.trim() === '') {
    return false;
  }
  return Number.isFinite(Number(value));
}

function hasValidCoords(point) {
  if (!point || !isPresentNumeric(point.latitude) || !isPresentNumeric(point.longitude)) {
    return false;
  }
  const lat = Number(point.latitude);
  const lng = Number(point.longitude);
  return lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180;
}

/**
 * Displays route stops (PICKUP, WAYPOINT, DROP) and the driver's latest GPS location
 * using Google Maps when `VITE_GOOGLE_MAPS_API_KEY` is configured, with a graceful
 * coordinate & external link fallback otherwise. Never invents fake GPS coordinates.
 */
export function LiveTrackingMap({ stops = [], latestLocation = null, isActiveTrip = false }) {
  const mapContainerRef = useRef(null);
  const mapInstanceRef = useRef(null);
  const markersRef = useRef([]);

  const [mapReady, setMapReady] = useState(false);
  const [mapLoadError, setMapLoadError] = useState(false);

  const isMapsConfigured = integrationsConfig.isGoogleMapsConfigured;
  const validStops = Array.isArray(stops) ? stops.filter(hasValidCoords) : [];
  const effectiveLocation = isActiveTrip ? latestLocation : null;
  const hasDriverLocation = hasValidCoords(effectiveLocation);

  useEffect(() => {
    if (!isMapsConfigured) {
      return undefined;
    }

    let cancelled = false;
    loadGoogleMapsScript(integrationsConfig.googleMapsApiKey)
      .then(() => {
        if (!cancelled) {
          setMapReady(true);
          setMapLoadError(false);
        }
      })
      .catch(() => {
        if (!cancelled) {
          setMapLoadError(true);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [isMapsConfigured]);

  useEffect(() => {
    if (!mapReady || !window.google?.maps) {
      return;
    }

    const maps = window.google.maps;
    markersRef.current.forEach((marker) => marker.setMap(null));
    markersRef.current = [];

    const points = [
      ...validStops.map((s) => ({ lat: Number(s.latitude), lng: Number(s.longitude) })),
      ...(hasDriverLocation
        ? [{ lat: Number(effectiveLocation.latitude), lng: Number(effectiveLocation.longitude) }]
        : []),
    ];

    if (points.length === 0 || !mapContainerRef.current) {
      mapInstanceRef.current = null;
      return;
    }

    if (!mapInstanceRef.current) {
      mapInstanceRef.current = new maps.Map(mapContainerRef.current, {
        center: points[0],
        zoom: 13,
        mapTypeControl: false,
        streetViewControl: false,
        fullscreenControl: false,
      });
    }

    const bounds = new maps.LatLngBounds();

    validStops.forEach((stop, index) => {
      const position = { lat: Number(stop.latitude), lng: Number(stop.longitude) };
      bounds.extend(position);
      const label =
        stop.stopType === 'PICKUP'
          ? 'P'
          : stop.stopType === 'DROP'
            ? 'D'
            : String(index + 1);
      markersRef.current.push(
        new maps.Marker({
          position,
          map: mapInstanceRef.current,
          label,
          title: `${stop.stopType}: ${stop.addressLine || ''}`,
        })
      );
    });

    if (hasDriverLocation) {
      const driverPos = {
        lat: Number(effectiveLocation.latitude),
        lng: Number(effectiveLocation.longitude),
      };
      bounds.extend(driverPos);
      markersRef.current.push(
        new maps.Marker({
          position: driverPos,
          map: mapInstanceRef.current,
          label: '🛵',
          title: 'Driver Latest Location',
        })
      );
    }

    if (points.length > 1) {
      mapInstanceRef.current.fitBounds(bounds, 48);
    } else {
      mapInstanceRef.current.setCenter(points[0]);
      mapInstanceRef.current.setZoom(14);
    }
  }, [mapReady, validStops, hasDriverLocation, effectiveLocation]);

  useEffect(() => {
    return () => {
      markersRef.current.forEach((marker) => marker.setMap(null));
      markersRef.current = [];
      mapInstanceRef.current = null;
    };
  }, []);

  return (
    <div className="space-y-3">
      {isMapsConfigured && !mapLoadError && (validStops.length > 0 || hasDriverLocation) ? (
        <div
          key="google-map"
          ref={mapContainerRef}
          data-testid="live-tracking-google-map"
          className="h-64 w-full overflow-hidden rounded-xl border border-slate-200 bg-slate-100"
        />
      ) : (
        <div
          key="map-fallback"
          data-testid="live-tracking-map-fallback"
          className="rounded-xl border border-slate-200 bg-slate-50 p-4 text-xs text-slate-700"
        >
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2 font-semibold text-slate-900">
              <MapPin className="h-4 w-4 text-brand-600" />
              <span>
                {!isMapsConfigured
                  ? 'Interactive map preview unavailable (Google Maps API key not configured)'
                  : mapLoadError
                    ? 'Unable to load Google Maps right now'
                    : 'No route coordinates available'}
              </span>
            </div>
            {hasDriverLocation && (
              <a
                href={buildGoogleMapsPinUrl(effectiveLocation.latitude, effectiveLocation.longitude)}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center gap-1 rounded-lg border border-brand-200 bg-white px-2.5 py-1 text-xs font-semibold text-brand-700 hover:bg-brand-50"
              >
                Open Driver Pin in Google Maps
                <ExternalLink className="h-3 w-3" />
              </a>
            )}
          </div>
        </div>
      )}

      {hasDriverLocation ? (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-xs text-emerald-900">
          <div className="flex items-center gap-2">
            <Navigation className="h-3.5 w-3.5 text-emerald-700" />
            <span>
              Driver GPS:{' '}
              <strong className="font-mono">
                {Number(effectiveLocation.latitude).toFixed(5)},{' '}
                {Number(effectiveLocation.longitude).toFixed(5)}
              </strong>
              {effectiveLocation.speedKmph != null && (
                <> · {Number(effectiveLocation.speedKmph).toFixed(1)} km/h</>
              )}
            </span>
          </div>
          {effectiveLocation.recordedAt && (
            <span className="text-emerald-800">
              Updated {formatDateTime(effectiveLocation.recordedAt)}
            </span>
          )}
        </div>
      ) : (
        <div className="rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-xs text-slate-600">
          {isActiveTrip
            ? 'Driver GPS location is not yet available. Coordinates will appear automatically once the assigned driver sends a location update.'
            : 'Live driver GPS coordinates are only shared while a trip is actively assigned or in transit.'}
        </div>
      )}
    </div>
  );
}
