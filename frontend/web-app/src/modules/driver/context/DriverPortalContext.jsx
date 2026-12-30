import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from 'react';
import { DRIVER_AVAILABILITY, KYC_STATUS } from '@/constants/appConstants';
import * as driverProfileService from '@/services/driver/driverProfileService';
import { useNetworkStatus } from '@/modules/driver/hooks/useNetworkStatus';
import { useDriverLocationPermission } from '@/modules/driver/hooks/useDriverLocationPermission';

const DriverPortalContext = createContext(null);

export function DriverPortalProvider({ children }) {
  const [profile, setProfile] = useState(null);
  const [isSampleData, setIsSampleData] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [updatingAvailability, setUpdatingAvailability] = useState(false);
  const [updatingServiceAreas, setUpdatingServiceAreas] = useState(false);

  const networkStatus = useNetworkStatus();
  const availabilityStatus =
    profile?.availabilityStatus || DRIVER_AVAILABILITY.OFFLINE;
  const locationState = useDriverLocationPermission({
    trackLive:
      availabilityStatus !== DRIVER_AVAILABILITY.OFFLINE &&
      networkStatus.isOnline,
  });

  const refreshProfile = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const response = await driverProfileService.getProfile();
      setProfile(response.data);
      setIsSampleData(Boolean(response.isSampleData));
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
        setIsSampleData(Boolean(response.isSampleData));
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
      setIsSampleData(Boolean(response.isSampleData));
      return response;
    } finally {
      setUpdatingServiceAreas(false);
    }
  }, []);

  const updateProfile = useCallback(async (payload) => {
    const response = await driverProfileService.updateProfile(payload);
    setProfile(response.data);
    setIsSampleData(Boolean(response.isSampleData));
    return response;
  }, []);

  const value = useMemo(
    () => ({
      profile,
      availabilityStatus:
        profile?.availabilityStatus || DRIVER_AVAILABILITY.OFFLINE,
      serviceAreas: profile?.serviceAreas || [],
      serviceRadiusKm: profile?.serviceRadiusKm ?? 5,
      kycStatus: profile?.kycStatus || KYC_STATUS.NOT_SUBMITTED,
      isSampleData,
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
      refreshProfile,
      toggleAvailability,
      updateServiceAreas,
      updateProfile,
    }),
    [
      profile,
      isSampleData,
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
