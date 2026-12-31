import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { DRIVER_AVAILABILITY, KYC_STATUS } from '@/constants/appConstants';
import { supabase } from '@/services/auth/supabaseClient';
import * as driverProfileService from '@/services/driver/driverProfileService';
import * as driverJobService from '@/services/driver/driverJobService';
import { reportDriverLocation } from '@/services/driver/driverTrackingService';
import { useNetworkStatus } from '@/modules/driver/hooks/useNetworkStatus';
import { useDriverLocationPermission } from '@/modules/driver/hooks/useDriverLocationPermission';
import { playNewOfferChime } from '@/modules/driver/utils/offerAlertSound';

const DriverPortalContext = createContext(null);
const GPS_PUBLISH_MIN_INTERVAL_MS = 10000;
const OFFER_POLL_INTERVAL_MS = 10000;
const SOUND_PREF_STORAGE_KEY = 'pm_driver_offer_sound';

function readInitialSoundPref() {
  if (typeof window === 'undefined' || !window.localStorage) return true;
  try {
    return window.localStorage.getItem(SOUND_PREF_STORAGE_KEY) !== 'false';
  } catch {
    return true;
  }
}

export function DriverPortalProvider({ children }) {
  const [profile, setProfile] = useState(null);
  const [activeTripId, setActiveTripId] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [updatingAvailability, setUpdatingAvailability] = useState(false);
  const [updatingServiceAreas, setUpdatingServiceAreas] = useState(false);
  const [availableOffers, setAvailableOffers] = useState([]);
  const [lastOffersSyncedAt, setLastOffersSyncedAt] = useState(null);
  const [hasNewOfferAlert, setHasNewOfferAlert] = useState(false);
  const [soundAlertsEnabled, setSoundAlertsEnabled] = useState(readInitialSoundPref);
  const [gpsSyncStatus, setGpsSyncStatus] = useState('idle');
  const [lastGpsSyncedAt, setLastGpsSyncedAt] = useState(null);
  const [gpsSyncError, setGpsSyncError] = useState(null);
  const [lastKnownCoords, setLastKnownCoords] = useState(null);
  const lastPublishedAtRef = useRef(0);
  const pendingLocationRef = useRef(null);
  const knownOfferIdsRef = useRef(null);
  const soundEnabledRef = useRef(soundAlertsEnabled);
  soundEnabledRef.current = soundAlertsEnabled;

  const networkStatus = useNetworkStatus();
  const effectiveKycStatus = profile?.kycStatus || KYC_STATUS.NOT_SUBMITTED;
  const rawAvailabilityStatus =
    profile?.availabilityStatus || DRIVER_AVAILABILITY.OFFLINE;
  const availabilityStatus =
    effectiveKycStatus !== KYC_STATUS.APPROVED &&
    rawAvailabilityStatus === DRIVER_AVAILABILITY.ONLINE
      ? DRIVER_AVAILABILITY.OFFLINE
      : rawAvailabilityStatus;

  const publishTelemetryPayload = useCallback(
    async (payload) => {
      if (!payload?.bookingId) {
        return false;
      }
      if (!networkStatus.isOnline) {
        pendingLocationRef.current = payload;
        setGpsSyncStatus('offline_queued');
        return false;
      }

      setGpsSyncStatus('syncing');
      try {
        const res = await reportDriverLocation(payload);
        pendingLocationRef.current = null;
        setGpsSyncError(null);
        setGpsSyncStatus('synced');
        setLastGpsSyncedAt(res?.data?.recordedAt || new Date().toISOString());
        return true;
      } catch (err) {
        pendingLocationRef.current = payload;
        setGpsSyncStatus('error');
        setGpsSyncError(err?.message || 'Unable to sync GPS telemetry.');
        return false;
      }
    },
    [networkStatus.isOnline]
  );

  const handleLocationSample = useCallback(
    (coords) => {
      if (!coords) {
        return;
      }
      const lat = Number(coords.latitude);
      const lng = Number(coords.longitude);
      if (!Number.isFinite(lat) || !Number.isFinite(lng)) {
        return;
      }
      setLastKnownCoords({ latitude: lat, longitude: lng });

      if (!activeTripId) {
        return;
      }
      const payload = {
        bookingId: activeTripId,
        latitude: lat,
        longitude: lng,
        headingDeg:
          coords.heading !== null && coords.heading !== undefined && Number.isFinite(coords.heading)
            ? Number(coords.heading)
            : null,
        speedKmph:
          coords.speed !== null && coords.speed !== undefined && Number.isFinite(coords.speed)
            ? Number((coords.speed * 3.6).toFixed(2))
            : null,
        accuracyM:
          coords.accuracy !== null && coords.accuracy !== undefined && Number.isFinite(coords.accuracy)
            ? Number(coords.accuracy)
            : null,
      };

      if (!networkStatus.isOnline) {
        pendingLocationRef.current = payload;
        setGpsSyncStatus('offline_queued');
        return;
      }

      const now = Date.now();
      if (now - lastPublishedAtRef.current < GPS_PUBLISH_MIN_INTERVAL_MS) {
        return;
      }
      lastPublishedAtRef.current = now;
      publishTelemetryPayload(payload);
    },
    [activeTripId, networkStatus.isOnline, publishTelemetryPayload]
  );

  const locationState = useDriverLocationPermission({
    trackLive:
      availabilityStatus !== DRIVER_AVAILABILITY.OFFLINE &&
      networkStatus.isOnline,
    onLocationSample: handleLocationSample,
  });

  useEffect(() => {
    if (!activeTripId) {
      pendingLocationRef.current = null;
      setGpsSyncStatus('idle');
      setGpsSyncError(null);
      return;
    }
    if (networkStatus.isOnline && pendingLocationRef.current?.bookingId === activeTripId) {
      publishTelemetryPayload(pendingLocationRef.current);
    }
  }, [activeTripId, networkStatus.isOnline, publishTelemetryPayload]);

  const retryGpsSync = useCallback(async () => {
    if (pendingLocationRef.current && pendingLocationRef.current.bookingId === activeTripId) {
      return publishTelemetryPayload(pendingLocationRef.current);
    }
    if (activeTripId && lastKnownCoords) {
      return publishTelemetryPayload({
        bookingId: activeTripId,
        latitude: lastKnownCoords.latitude,
        longitude: lastKnownCoords.longitude,
      });
    }
    if (typeof locationState.requestPermission === 'function') {
      await locationState.requestPermission();
    }
    return false;
  }, [activeTripId, lastKnownCoords, locationState, publishTelemetryPayload]);

  const refreshProfile = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const response = await driverProfileService.getProfile();
      const loadedProfile = response.data;
      const normalizedProfile =
        loadedProfile &&
        loadedProfile.kycStatus !== KYC_STATUS.APPROVED &&
        loadedProfile.availabilityStatus === DRIVER_AVAILABILITY.ONLINE
          ? {
              ...loadedProfile,
              availabilityStatus: DRIVER_AVAILABILITY.OFFLINE,
            }
          : loadedProfile;
      setProfile(normalizedProfile);
      if (normalizedProfile?.availabilityStatus === DRIVER_AVAILABILITY.ON_TRIP) {
        try {
          const tripRes = await driverJobService.getActiveTrip();
          setActiveTripId(tripRes?.data?.id || null);
        } catch {
          setActiveTripId(null);
        }
      } else {
        setActiveTripId(null);
      }
      return response;
    } catch (err) {
      setError(err);
      return null;
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refreshProfile();
  }, [refreshProfile]);

  useEffect(() => {
    if (typeof document === 'undefined') return undefined;

    const handleVisibilityChange = () => {
      if (document.visibilityState === 'visible') {
        refreshProfile();
      }
    };

    document.addEventListener('visibilitychange', handleVisibilityChange);
    return () => {
      document.removeEventListener('visibilitychange', handleVisibilityChange);
    };
  }, [refreshProfile]);

  const refreshAvailableOffers = useCallback(async () => {
    if (!profile?.id || !networkStatus.isOnline) {
      return [];
    }
    try {
      const response = await driverJobService.listJobOffers({ status: 'AVAILABLE' });
      const items = Array.isArray(response?.data) ? response.data : [];
      const availableOnly = items.filter((item) => item?.offerStatus === 'AVAILABLE');
      setAvailableOffers(availableOnly);
      setLastOffersSyncedAt(new Date().toISOString());

      const nextIds = new Set(availableOnly.map((item) => item.id));
      if (knownOfferIdsRef.current !== null) {
        const hasFreshOffer = availableOnly.some(
          (item) => !knownOfferIdsRef.current.has(item.id)
        );
        if (hasFreshOffer) {
          setHasNewOfferAlert(true);
          if (soundEnabledRef.current) {
            playNewOfferChime();
          }
        }
      }
      knownOfferIdsRef.current = nextIds;
      if (availableOnly.length === 0) {
        setHasNewOfferAlert(false);
      }
      return availableOnly;
    } catch {
      return [];
    }
  }, [profile?.id, networkStatus.isOnline]);

  useEffect(() => {
    if (availabilityStatus !== DRIVER_AVAILABILITY.ONLINE || !profile?.id) {
      if (availabilityStatus !== DRIVER_AVAILABILITY.ONLINE) {
        setAvailableOffers([]);
        setHasNewOfferAlert(false);
        knownOfferIdsRef.current = null;
      }
      return undefined;
    }

    refreshAvailableOffers();

    const intervalId = setInterval(() => {
      if (typeof document === 'undefined' || document.visibilityState === 'visible') {
        refreshAvailableOffers();
      }
    }, OFFER_POLL_INTERVAL_MS);

    const handleVisibility = () => {
      if (document.visibilityState === 'visible') {
        refreshAvailableOffers();
      }
    };
    if (typeof document !== 'undefined') {
      document.addEventListener('visibilitychange', handleVisibility);
    }

    let channel = null;
    const isTestEnv = import.meta.env?.MODE === 'test';
    if (!isTestEnv && supabase && typeof supabase.channel === 'function') {
      try {
        channel = supabase
          .channel(`driver-assignments-${profile.id}`)
          .on(
            'postgres_changes',
            {
              event: '*',
              schema: 'public',
              table: 'driver_assignments',
              filter: `driver_id=eq.${profile.id}`,
            },
            () => {
              refreshAvailableOffers();
            }
          )
          .subscribe();
      } catch {
        channel = null;
      }
    }

    return () => {
      clearInterval(intervalId);
      if (typeof document !== 'undefined') {
        document.removeEventListener('visibilitychange', handleVisibility);
      }
      if (channel && supabase && typeof supabase.removeChannel === 'function') {
        supabase.removeChannel(channel);
      }
    };
  }, [availabilityStatus, profile?.id, refreshAvailableOffers]);

  const toggleSoundAlerts = useCallback(() => {
    setSoundAlertsEnabled((prev) => {
      const next = !prev;
      if (typeof window !== 'undefined' && window.localStorage) {
        try {
          window.localStorage.setItem(SOUND_PREF_STORAGE_KEY, String(next));
        } catch {
          // Ignore storage quota/security errors.
        }
      }
      return next;
    });
  }, []);

  const dismissNewOfferAlert = useCallback(() => {
    setHasNewOfferAlert(false);
  }, []);

  const toggleAvailability = useCallback(
    async (explicitStatus) => {
      if (!profile) {
        throw new Error('Driver profile is not loaded yet.');
      }

      const currentStatus = profile.availabilityStatus || DRIVER_AVAILABILITY.OFFLINE;
      if (currentStatus === DRIVER_AVAILABILITY.ON_TRIP) {
        throw new Error('Duty status cannot be changed while on an active trip.');
      }

      const nextStatus =
        explicitStatus ||
        (currentStatus === DRIVER_AVAILABILITY.ONLINE
          ? DRIVER_AVAILABILITY.OFFLINE
          : DRIVER_AVAILABILITY.ONLINE);

      setUpdatingAvailability(true);
      try {
        const response = await driverProfileService.updateAvailability(nextStatus);
        setProfile(response.data);
        return response;
      } finally {
        setUpdatingAvailability(false);
      }
    },
    [profile]
  );

  const updateServiceAreas = useCallback(async (payload) => {
    setUpdatingServiceAreas(true);
    try {
      const response = await driverProfileService.updateServiceAreas(payload);
      setProfile(response.data);
      return response;
    } finally {
      setUpdatingServiceAreas(false);
    }
  }, []);

  const updateProfile = useCallback(async (payload) => {
    const response = await driverProfileService.updateProfile(payload);
    setProfile(response.data);
    return response;
  }, []);

  const value = useMemo(
    () => ({
      profile,
      activeTripId,
      setActiveTripId,
      availabilityStatus,
      serviceAreas: profile?.serviceAreas || [],
      serviceRadiusKm: profile?.serviceRadiusKm ?? 5,
      kycStatus: effectiveKycStatus,
      isSampleData: false,
      loading,
      error,
      updatingAvailability,
      updatingServiceAreas,
      isOnline: networkStatus.isOnline,
      isOffline: networkStatus.isOffline,
      locationPermission: locationState.permissionState,
      isLocationSupported: locationState.isSupported,
      isRequestingLocation: locationState.isRequesting,
      lastLocationAt: locationState.lastLocationAt,
      latestCoords: locationState.latestCoords,
      locationError: locationState.error,
      requestLocationPermission: locationState.requestPermission,
      gpsSyncStatus,
      lastGpsSyncedAt,
      gpsSyncError,
      lastKnownCoords,
      retryGpsSync,
      availableOffers,
      availableOffersCount: availableOffers.length,
      lastOffersSyncedAt,
      hasNewOfferAlert,
      soundAlertsEnabled,
      refreshAvailableOffers,
      toggleSoundAlerts,
      dismissNewOfferAlert,
      refreshProfile,
      toggleAvailability,
      updateServiceAreas,
      updateProfile,
    }),
    [
      profile,
      activeTripId,
      availabilityStatus,
      effectiveKycStatus,
      loading,
      error,
      updatingAvailability,
      updatingServiceAreas,
      networkStatus.isOnline,
      networkStatus.isOffline,
      locationState.permissionState,
      locationState.isSupported,
      locationState.isRequesting,
      locationState.lastLocationAt,
      locationState.latestCoords,
      locationState.error,
      locationState.requestPermission,
      gpsSyncStatus,
      lastGpsSyncedAt,
      gpsSyncError,
      lastKnownCoords,
      retryGpsSync,
      availableOffers,
      lastOffersSyncedAt,
      hasNewOfferAlert,
      soundAlertsEnabled,
      refreshAvailableOffers,
      toggleSoundAlerts,
      dismissNewOfferAlert,
      refreshProfile,
      toggleAvailability,
      updateServiceAreas,
      updateProfile,
    ]
  );

  return (
    <DriverPortalContext.Provider value={value}>
      {children}
    </DriverPortalContext.Provider>
  );
}

export function useDriverPortal() {
  const context = useContext(DriverPortalContext);
  if (!context) {
    throw new Error('useDriverPortal must be used within a DriverPortalProvider.');
  }
  return context;
}
