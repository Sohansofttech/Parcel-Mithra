import { useCallback, useEffect, useRef, useState } from 'react';

const VALID_STATES = new Set(['granted', 'prompt', 'denied']);

function isGeolocationSupported() {
  return typeof navigator !== 'undefined' && Boolean(navigator.geolocation);
}

export function useDriverLocationPermission({ trackLive = false, onLocationSample } = {}) {
  const supported = isGeolocationSupported();
  const [permissionState, setPermissionState] = useState(
    supported ? 'unknown' : 'unsupported'
  );
  const [isRequesting, setIsRequesting] = useState(false);
  const [lastLocationAt, setLastLocationAt] = useState(null);
  const [error, setError] = useState(null);
  const sampleCallbackRef = useRef(onLocationSample);
  sampleCallbackRef.current = onLocationSample;

  useEffect(() => {
    if (!isGeolocationSupported()) {
      setPermissionState('unsupported');
      return undefined;
    }

    if (!navigator.permissions || typeof navigator.permissions.query !== 'function') {
      setPermissionState('unknown');
      return undefined;
    }

    let isMounted = true;
    let permissionStatus = null;

    const syncState = (nextState) => {
      if (!isMounted) return;
      setPermissionState(VALID_STATES.has(nextState) ? nextState : 'unknown');
    };

    navigator.permissions
      .query({ name: 'geolocation' })
      .then((status) => {
        if (!isMounted) return;
        permissionStatus = status;
        syncState(status.state);
        status.onchange = () => syncState(status.state);
      })
      .catch(() => {
        if (isMounted) {
          setPermissionState('unknown');
        }
      });

    return () => {
      isMounted = false;
      if (permissionStatus) {
        permissionStatus.onchange = null;
      }
    };
  }, []);

  const requestPermission = useCallback(() => {
    if (!isGeolocationSupported()) {
      setPermissionState('unsupported');
      setError('Geolocation is not supported by this browser.');
      return Promise.resolve('unsupported');
    }

    setIsRequesting(true);
    setError(null);

    return new Promise((resolve) => {
      navigator.geolocation.getCurrentPosition(
        (position) => {
          setIsRequesting(false);
          setPermissionState('granted');
          setLastLocationAt(new Date().toISOString());
          if (position?.coords && typeof sampleCallbackRef.current === 'function') {
            sampleCallbackRef.current(position.coords);
          }
          resolve('granted');
        },
        (geoError) => {
          setIsRequesting(false);
          if (geoError?.code === 1) {
            setPermissionState('denied');
            setError(
              'Location permission is denied. Enable location access in your browser settings to go online.'
            );
            resolve('denied');
            return;
          }

          setError(
            geoError?.message ||
              'Unable to confirm device location right now. Check GPS and try again.'
          );
          resolve('unknown');
        },
        {
          enableHighAccuracy: false,
          timeout: 8000,
          maximumAge: 60000,
        }
      );
    });
  }, []);

  useEffect(() => {
    if (
      !trackLive ||
      permissionState !== 'granted' ||
      !isGeolocationSupported() ||
      typeof navigator.geolocation.watchPosition !== 'function'
    ) {
      return undefined;
    }

    const watchId = navigator.geolocation.watchPosition(
      (position) => {
        setLastLocationAt(new Date().toISOString());
        setError(null);
        if (position?.coords && typeof sampleCallbackRef.current === 'function') {
          sampleCallbackRef.current(position.coords);
        }
      },
      (geoError) => {
        if (geoError?.code === 1) {
          setPermissionState('denied');
        }
      },
      { enableHighAccuracy: false, maximumAge: 10000, timeout: 10000 }
    );

    return () => {
      if (typeof navigator.geolocation.clearWatch === 'function') {
        navigator.geolocation.clearWatch(watchId);
      }
    };
  }, [trackLive, permissionState]);

  return {
    permissionState,
    isSupported: supported,
    isRequesting,
    lastLocationAt,
    error,
    requestPermission,
  };
}
