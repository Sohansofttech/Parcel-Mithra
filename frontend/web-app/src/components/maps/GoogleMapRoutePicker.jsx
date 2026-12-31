import { useEffect, useRef, useState } from 'react';
import { AlertCircle, Crosshair, MapPin, Navigation } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { integrationsConfig } from '@/services/integrations/integrationsConfig';

const BENGALURU_CENTER = { lat: 12.9716, lng: 77.5946 };

let mapsScriptPromise = null;

function loadGoogleMapsScript(apiKey) {
  if (typeof window === 'undefined') return Promise.reject(new Error('Window unavailable'));
  if (window.google?.maps?.places) return Promise.resolve(window.google.maps);
  if (mapsScriptPromise) return mapsScriptPromise;

  mapsScriptPromise = new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = `https://maps.googleapis.com/maps/api/js?key=${encodeURIComponent(apiKey)}&libraries=places`;
    script.async = true;
    script.defer = true;
    script.onload = () => {
      if (window.google?.maps) resolve(window.google.maps);
      else reject(new Error('Google Maps loaded without maps namespace.'));
    };
    script.onerror = () => reject(new Error('Failed to load Google Maps JavaScript API.'));
    document.head.appendChild(script);
  });
  return mapsScriptPromise;
}

export function GoogleMapRoutePicker({
  pickup,
  drop,
  driverLocation = null,
  activePinMode = 'pickup',
  onSelectPickup,
  onSelectDrop,
  onRouteComputed,
}) {
  const mapContainerRef = useRef(null);
  const pickupInputRef = useRef(null);
  const dropInputRef = useRef(null);
  const mapRef = useRef(null);
  const pickupMarkerRef = useRef(null);
  const dropMarkerRef = useRef(null);
  const driverMarkerRef = useRef(null);
  const directionsRendererRef = useRef(null);
  const activeModeRef = useRef(activePinMode);

  const [mapsReady, setMapsReady] = useState(false);
  const [mapsError, setMapsError] = useState('');
  const [locating, setLocating] = useState(false);
  const [locationError, setLocationError] = useState('');

  activeModeRef.current = activePinMode;

  useEffect(() => {
    if (!integrationsConfig.isGoogleMapsConfigured) return undefined;
    let mounted = true;
    loadGoogleMapsScript(integrationsConfig.googleMapsApiKey)
      .then(() => {
        if (mounted) setMapsReady(true);
      })
      .catch((err) => {
        if (mounted) setMapsError(err.message || 'Unable to initialize Google Maps.');
      });
    return () => {
      mounted = false;
    };
  }, []);

  useEffect(() => {
    if (!mapsReady || !mapContainerRef.current || mapRef.current) return;
    const gmaps = window.google.maps;
    const map = new gmaps.Map(mapContainerRef.current, {
      center: BENGALURU_CENTER,
      zoom: 12,
      mapTypeControl: false,
      streetViewControl: false,
      fullscreenControl: false,
    });
    mapRef.current = map;

    const renderer = new gmaps.DirectionsRenderer({
      map,
      suppressMarkers: true,
      polylineOptions: { strokeColor: '#1E6BFF', strokeWeight: 5 },
    });
    directionsRendererRef.current = renderer;

    const geocoder = new gmaps.Geocoder();
    map.addListener('click', (event) => {
      const lat = Number(event.latLng.lat().toFixed(6));
      const lng = Number(event.latLng.lng().toFixed(6));
      geocoder.geocode({ location: { lat, lng } }, (results, status) => {
        const formatted =
          status === 'OK' && results?.[0]?.formatted_address
            ? results[0].formatted_address
            : `${lat}, ${lng}`;
        const placeId = results?.[0]?.place_id || '';
        const payload = { addressLine: formatted, latitude: lat, longitude: lng, googlePlaceId: placeId };
        if (activeModeRef.current === 'drop') {
          onSelectDrop?.(payload);
        } else {
          onSelectPickup?.(payload);
        }
      });
    });

    if (pickupInputRef.current && gmaps.places?.Autocomplete) {
      const pickupAuto = new gmaps.places.Autocomplete(pickupInputRef.current, {
        componentRestrictions: { country: 'in' },
        fields: ['formatted_address', 'geometry', 'place_id', 'name'],
      });
      pickupAuto.addListener('place_changed', () => {
        const place = pickupAuto.getPlace();
        const loc = place?.geometry?.location;
        if (!loc) return;
        onSelectPickup?.({
          addressLine: place.formatted_address || place.name || '',
          latitude: Number(loc.lat().toFixed(6)),
          longitude: Number(loc.lng().toFixed(6)),
          googlePlaceId: place.place_id || '',
        });
      });
    }

    if (dropInputRef.current && gmaps.places?.Autocomplete) {
      const dropAuto = new gmaps.places.Autocomplete(dropInputRef.current, {
        componentRestrictions: { country: 'in' },
        fields: ['formatted_address', 'geometry', 'place_id', 'name'],
      });
      dropAuto.addListener('place_changed', () => {
        const place = dropAuto.getPlace();
        const loc = place?.geometry?.location;
        if (!loc) return;
        onSelectDrop?.({
          addressLine: place.formatted_address || place.name || '',
          latitude: Number(loc.lat().toFixed(6)),
          longitude: Number(loc.lng().toFixed(6)),
          googlePlaceId: place.place_id || '',
        });
      });
    }
  }, [mapsReady, onSelectDrop, onSelectPickup]);

  useEffect(() => {
    if (!mapsReady || !mapRef.current) return;
    const gmaps = window.google.maps;
    const map = mapRef.current;

    if (pickup?.latitude && pickup?.longitude) {
      const pos = { lat: Number(pickup.latitude), lng: Number(pickup.longitude) };
      if (!pickupMarkerRef.current) {
        pickupMarkerRef.current = new gmaps.Marker({ map, position: pos, label: 'P', title: 'Pickup' });
      } else {
        pickupMarkerRef.current.setPosition(pos);
      }
      map.panTo(pos);
    }

    if (drop?.latitude && drop?.longitude) {
      const pos = { lat: Number(drop.latitude), lng: Number(drop.longitude) };
      if (!dropMarkerRef.current) {
        dropMarkerRef.current = new gmaps.Marker({ map, position: pos, label: 'D', title: 'Drop' });
      } else {
        dropMarkerRef.current.setPosition(pos);
      }
    }

    if (driverLocation?.latitude && driverLocation?.longitude) {
      const dPos = { lat: Number(driverLocation.latitude), lng: Number(driverLocation.longitude) };
      if (!driverMarkerRef.current) {
        driverMarkerRef.current = new gmaps.Marker({ map, position: dPos, label: 'R', title: 'Driver Location' });
      } else {
        driverMarkerRef.current.setPosition(dPos);
      }
    }

    if (pickup?.latitude && pickup?.longitude && drop?.latitude && drop?.longitude && directionsRendererRef.current) {
      const service = new gmaps.DirectionsService();
      service.route(
        {
          origin: { lat: Number(pickup.latitude), lng: Number(pickup.longitude) },
          destination: { lat: Number(drop.latitude), lng: Number(drop.longitude) },
          travelMode: gmaps.TravelMode.TWO_WHEELER || gmaps.TravelMode.DRIVING,
        },
        (result, status) => {
          if (status === 'OK' && result) {
            directionsRendererRef.current.setDirections(result);
            const leg = result.routes?.[0]?.legs?.[0];
            if (leg) {
              onRouteComputed?.({
                distanceKm: Number(((leg.distance?.value || 0) / 1000).toFixed(2)),
                durationMin: Math.max(1, Math.round((leg.duration?.value || 0) / 60)),
              });
            }
          }
        }
      );
    }
  }, [mapsReady, pickup?.latitude, pickup?.longitude, drop?.latitude, drop?.longitude, onRouteComputed]);

  const handleUseCurrentLocation = () => {
    setLocationError('');
    if (!navigator.geolocation) {
      setLocationError('Geolocation is not supported by your browser.');
      return;
    }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const lat = Number(pos.coords.latitude.toFixed(6));
        const lng = Number(pos.coords.longitude.toFixed(6));
        if (window.google?.maps?.Geocoder) {
          const geocoder = new window.google.maps.Geocoder();
          geocoder.geocode({ location: { lat, lng } }, (results, status) => {
            setLocating(false);
            const formatted =
              status === 'OK' && results?.[0]?.formatted_address
                ? results[0].formatted_address
                : `Current Location (${lat}, ${lng})`;
            onSelectPickup?.({
              addressLine: formatted,
              latitude: lat,
              longitude: lng,
              googlePlaceId: results?.[0]?.place_id || '',
            });
          });
        } else {
          setLocating(false);
          onSelectPickup?.({
            addressLine: `Current Location (${lat}, ${lng})`,
            latitude: lat,
            longitude: lng,
            googlePlaceId: '',
          });
        }
      },
      (err) => {
        setLocating(false);
        setLocationError(err.message || 'Location permission denied.');
      },
      { enableHighAccuracy: true, timeout: 8000 }
    );
  };

  if (!integrationsConfig.isGoogleMapsConfigured || mapsError) {
    return (
      <div className="space-y-3 rounded-xl border border-amber-200 bg-amber-50/70 p-4 text-xs text-amber-900">
        <div className="flex items-start gap-2.5">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
          <div>
            <p className="font-semibold">
              {mapsError || 'Google Maps API key is not configured'}
            </p>
            <p className="mt-0.5 text-amber-800">
              Set <code className="rounded bg-white px-1 py-0.5 font-mono">VITE_GOOGLE_MAPS_API_KEY</code> in{' '}
              <code className="rounded bg-white px-1 py-0.5 font-mono">frontend/web-app/.env</code> to enable live
              interactive map, Places Autocomplete, and Directions routing. You can still select saved addresses,
              Bengaluru presets, or detect your current GPS coordinates below.
            </p>
          </div>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Button type="button" size="sm" variant="outline" onClick={handleUseCurrentLocation} disabled={locating}>
            <Crosshair className="h-3.5 w-3.5" />
            {locating ? 'Detecting location…' : 'Use Current GPS Location for Pickup'}
          </Button>
          {locationError && <span className="text-rose-700">{locationError}</span>}
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-3">
      <div className="grid gap-3 sm:grid-cols-2">
        <div>
          <label htmlFor="gmap-pickup-search" className="mb-1 flex items-center gap-1.5 text-xs font-semibold text-slate-700">
            <MapPin className="h-3.5 w-3.5 text-emerald-600" /> Search Pickup (Google Places)
          </label>
          <input
            id="gmap-pickup-search"
            ref={pickupInputRef}
            type="text"
            placeholder="Search Bengaluru pickup address…"
            className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
          />
        </div>
        <div>
          <label htmlFor="gmap-drop-search" className="mb-1 flex items-center gap-1.5 text-xs font-semibold text-slate-700">
            <Navigation className="h-3.5 w-3.5 text-rose-600" /> Search Drop (Google Places)
          </label>
          <input
            id="gmap-drop-search"
            ref={dropInputRef}
            type="text"
            placeholder="Search Bengaluru drop address…"
            className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
          />
        </div>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-600">
        <span>Click anywhere on the map to set the <strong>{activePinMode === 'drop' ? 'Drop (D)' : 'Pickup (P)'}</strong> pin.</span>
        <Button type="button" size="sm" variant="outline" onClick={handleUseCurrentLocation} disabled={locating}>
          <Crosshair className="h-3.5 w-3.5" />
          {locating ? 'Locating…' : 'Use Current Location'}
        </Button>
      </div>
      {locationError && <p className="text-xs text-rose-600">{locationError}</p>}

      <div
        ref={mapContainerRef}
        className="h-64 w-full rounded-xl border border-slate-200 bg-slate-100"
        aria-label="Google Maps route picker"
      />
    </div>
  );
}
