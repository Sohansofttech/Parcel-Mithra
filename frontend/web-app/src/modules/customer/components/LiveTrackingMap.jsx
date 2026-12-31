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

const RAPIDO_MINIMAL_MAP_STYLES = [
  { featureType: 'poi', stylers: [{ visibility: 'off' }] },
  { featureType: 'transit', stylers: [{ visibility: 'off' }] },
  { featureType: 'road', elementType: 'labels.icon', stylers: [{ visibility: 'off' }] },
];

function createRedPinIcon(maps) {
  if (maps?.SymbolPath?.CIRCLE) {
    return {
      path: maps.SymbolPath.CIRCLE,
      scale: 14,
      fillColor: '#DC2626',
      fillOpacity: 1,
      strokeColor: '#FFFFFF',
      strokeWeight: 2.5,
    };
  }
  return undefined;
}

function createBikeMarkerIcon(maps, isDemoMarker) {
  const bg = isDemoMarker ? '#1E6BFF' : '#0B1F4B';
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="44" height="44" viewBox="0 0 44 44">
    <circle cx="22" cy="22" r="19" fill="${bg}" stroke="#FFFFFF" stroke-width="3"/>
    <text x="22" y="28" text-anchor="middle" font-size="20">🏍️</text>
  </svg>`;
  const icon = {
    url: `data:image/svg+xml;charset=UTF-8,${encodeURIComponent(svg)}`,
  };
  if (typeof maps?.Size === 'function') {
    icon.scaledSize = new maps.Size(44, 44);
  }
  if (typeof maps?.Point === 'function') {
    icon.anchor = new maps.Point(22, 22);
    icon.labelOrigin = new maps.Point(22, 50);
  }
  return icon;
}

function computeMidpoint(stops) {
  if (!Array.isArray(stops) || stops.length < 2) return null;
  const first = stops[0];
  const last = stops[stops.length - 1];
  return {
    latitude: Number(((Number(first.latitude) + Number(last.latitude)) / 2).toFixed(6)),
    longitude: Number(((Number(first.longitude) + Number(last.longitude)) / 2).toFixed(6)),
  };
}

/**
 * Rapido-style live tracking map displaying red P (Pickup) and D (Drop) markers,
 * a route polyline between stops, and smooth driver marker movement when real
 * backend GPS coordinates are available. Never invents fake live GPS coordinates.
 */
export function LiveTrackingMap({
  stops = [],
  latestLocation = null,
  isActiveTrip = false,
  isDemo = false,
}) {
  const mapContainerRef = useRef(null);
  const mapInstanceRef = useRef(null);
  const markersRef = useRef([]);
  const driverMarkerRef = useRef(null);
  const driverAnimFrameRef = useRef(null);
  const routePolylineRef = useRef(null);
  const directionsRendererRef = useRef(null);
  const lastDriverPosRef = useRef(null);

  const [mapReady, setMapReady] = useState(false);
  const [mapLoadError, setMapLoadError] = useState(false);

  const isMapsConfigured = integrationsConfig.isGoogleMapsConfigured;
  const validStops = Array.isArray(stops) ? stops.filter(hasValidCoords) : [];
  const effectiveLocation = isActiveTrip ? latestLocation : null;
  const hasRealDriverLocation = hasValidCoords(effectiveLocation);
  const demoBikeLocation =
    !hasRealDriverLocation && isDemo && isActiveTrip ? computeMidpoint(validStops) : null;
  const hasDriverLocation = hasRealDriverLocation;
  const markerDriverLocation = hasRealDriverLocation ? effectiveLocation : demoBikeLocation;
  const isSimulatedBike = Boolean(demoBikeLocation && !hasRealDriverLocation);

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
    if (routePolylineRef.current) {
      routePolylineRef.current.setMap(null);
      routePolylineRef.current = null;
    }

    const points = [
      ...validStops.map((s) => ({ lat: Number(s.latitude), lng: Number(s.longitude) })),
      ...(markerDriverLocation
        ? [{ lat: Number(markerDriverLocation.latitude), lng: Number(markerDriverLocation.longitude) }]
        : []),
    ];

    if (points.length === 0 || !mapContainerRef.current) {
      if (driverMarkerRef.current) {
        driverMarkerRef.current.setMap(null);
        driverMarkerRef.current = null;
      }
      if (directionsRendererRef.current) {
        directionsRendererRef.current.setMap(null);
        directionsRendererRef.current = null;
      }
      lastDriverPosRef.current = null;
      mapInstanceRef.current = null;
      return;
    }

    if (!mapInstanceRef.current) {
      mapInstanceRef.current = new maps.Map(mapContainerRef.current, {
        center: points[0],
        zoom: 13,
        styles: RAPIDO_MINIMAL_MAP_STYLES,
        mapTypeControl: false,
        streetViewControl: false,
        fullscreenControl: false,
      });
    }

    const bounds = new maps.LatLngBounds();
    const redPinIcon = createRedPinIcon(maps);

    validStops.forEach((stop, index) => {
      const position = { lat: Number(stop.latitude), lng: Number(stop.longitude) };
      bounds.extend(position);
      const isPickupOrDrop = stop.stopType === 'PICKUP' || stop.stopType === 'DROP';
      const labelText =
        stop.stopType === 'PICKUP'
          ? 'P'
          : stop.stopType === 'DROP'
            ? 'D'
            : String(index + 1);
      markersRef.current.push(
        new maps.Marker({
          position,
          map: mapInstanceRef.current,
          icon: isPickupOrDrop ? redPinIcon : undefined,
          label: isPickupOrDrop && redPinIcon
            ? { text: labelText, color: '#FFFFFF', fontWeight: '700', fontSize: '12px' }
            : labelText,
          zIndex: isPickupOrDrop ? 100 : 50,
          optimized: false,
          title: `${stop.stopType}: ${stop.addressLine || ''}`,
        })
      );
    });

    // Draw road route or fallback polyline between P and D
    if (validStops.length >= 2) {
      const stopCoords = validStops.map((s) => ({
        lat: Number(s.latitude),
        lng: Number(s.longitude),
      }));
      const drawFallbackPolyline = () => {
        if (typeof maps.Polyline === 'function' && mapInstanceRef.current) {
          routePolylineRef.current = new maps.Polyline({
            path: stopCoords,
            geodesic: true,
            strokeColor: '#1E6BFF',
            strokeOpacity: 0.9,
            strokeWeight: 4,
            map: mapInstanceRef.current,
          });
        }
      };

      if (
        typeof maps.DirectionsService === 'function' &&
        typeof maps.DirectionsRenderer === 'function'
      ) {
        if (!directionsRendererRef.current) {
          directionsRendererRef.current = new maps.DirectionsRenderer({
            map: mapInstanceRef.current,
            suppressMarkers: true,
            preserveViewport: true,
            polylineOptions: { strokeColor: '#1E6BFF', strokeWeight: 5, strokeOpacity: 0.92 },
          });
        }
        const directionsService = new maps.DirectionsService();
        directionsService.route(
          {
            origin: stopCoords[0],
            destination: stopCoords[stopCoords.length - 1],
            travelMode: maps.TravelMode?.TWO_WHEELER || maps.TravelMode?.DRIVING || 'DRIVING',
          },
          (result, status) => {
            if (status === 'OK' && result && directionsRendererRef.current) {
              directionsRendererRef.current.setDirections(result);
            } else {
              drawFallbackPolyline();
            }
          }
        );
      } else {
        drawFallbackPolyline();
      }
    }

    if (markerDriverLocation) {
      const driverPos = {
        lat: Number(markerDriverLocation.latitude),
        lng: Number(markerDriverLocation.longitude),
      };
      bounds.extend(driverPos);
      const bikeIcon = createBikeMarkerIcon(maps, isSimulatedBike);

      if (!driverMarkerRef.current) {
        driverMarkerRef.current = new maps.Marker({
          position: driverPos,
          map: mapInstanceRef.current,
          icon: bikeIcon,
          label: isSimulatedBike
            ? { text: 'DEMO', color: '#1E3A8A', fontWeight: '700', fontSize: '11px' }
            : undefined,
          zIndex: 200,
          optimized: false,
          title: isSimulatedBike
            ? 'Demo Bike Marker (Simulated Preview — Not Live GPS)'
            : 'Driver Live Location',
        });
        lastDriverPosRef.current = driverPos;
      } else {
        driverMarkerRef.current?.setIcon?.(bikeIcon);
        const startPos = lastDriverPosRef.current || driverPos;
        lastDriverPosRef.current = driverPos;
        if (driverAnimFrameRef.current) {
          cancelAnimationFrame(driverAnimFrameRef.current);
        }
        const durationMs = 600;
        const startTime = typeof performance !== 'undefined' ? performance.now() : Date.now();
        const animate = (now) => {
          const elapsed = (now || Date.now()) - startTime;
          const t = Math.min(1, elapsed / durationMs);
          const lat = startPos.lat + (driverPos.lat - startPos.lat) * t;
          const lng = startPos.lng + (driverPos.lng - startPos.lng) * t;
          driverMarkerRef.current?.setPosition?.({ lat, lng });
          if (t < 1) {
            driverAnimFrameRef.current = requestAnimationFrame(animate);
          }
        };
        if (typeof requestAnimationFrame === 'function') {
          driverAnimFrameRef.current = requestAnimationFrame(animate);
        } else {
          driverMarkerRef.current?.setPosition?.(driverPos);
        }
      }
    } else if (driverMarkerRef.current) {
      driverMarkerRef.current.setMap(null);
      driverMarkerRef.current = null;
      lastDriverPosRef.current = null;
    }

    if (points.length > 1) {
      mapInstanceRef.current.fitBounds(bounds, 56);
    } else {
      mapInstanceRef.current.setCenter(points[0]);
      mapInstanceRef.current.setZoom(14);
    }
  }, [mapReady, validStops, markerDriverLocation, isSimulatedBike]);

  useEffect(() => {
    return () => {
      if (driverAnimFrameRef.current && typeof cancelAnimationFrame === 'function') {
        cancelAnimationFrame(driverAnimFrameRef.current);
      }
      markersRef.current.forEach((marker) => marker.setMap(null));
      markersRef.current = [];
      if (driverMarkerRef.current) {
        driverMarkerRef.current.setMap(null);
        driverMarkerRef.current = null;
      }
      if (routePolylineRef.current) {
        routePolylineRef.current.setMap(null);
        routePolylineRef.current = null;
      }
      if (directionsRendererRef.current) {
        directionsRendererRef.current.setMap(null);
        directionsRendererRef.current = null;
      }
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
          className="h-72 w-full overflow-hidden rounded-xl border border-slate-200 bg-slate-100 sm:h-80 lg:h-96"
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
      ) : isSimulatedBike ? (
        <div className="rounded-lg border border-brand-200 bg-brand-50/70 px-3.5 py-2.5 text-xs text-brand-900">
          <strong>DEMO Bike Marker:</strong> Displayed at a sample midpoint between P and D for local preview (simulated — not live driver GPS).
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
