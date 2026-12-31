import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { AuthContext } from '@/context/AuthContext';
import { customerService } from '@/services/api/customerService';
import { customerBookingService } from '@/services/customer/customerBookingService';
import { customerPaymentService } from '@/services/customer/customerPaymentService';
import {
  dispatchBrowserNotification,
  playNotificationChime,
  readNotificationPrefs,
  readNotifications,
  requestBrowserNotificationPermission,
  writeNotificationPrefs,
  writeNotifications,
} from '@/services/customer/customerNotificationService';

const CustomerPortalContext = createContext(null);

export function CustomerPortalProvider({ children }) {
  const auth = useContext(AuthContext);
  const authLoading = Boolean(auth?.loading);
  const isAuthenticated = Boolean(auth?.isAuthenticated);
  const isCustomerPreview = Boolean(auth?.isCustomerPreview);
  const [profile, setProfile] = useState(null);
  const [addresses, setAddresses] = useState([]);
  const [bookings, setBookings] = useState([]);
  const [transactions, setTransactions] = useState([]);
  const [notifications, setNotifications] = useState(() => readNotifications());
  const [notificationPrefs, setNotificationPrefs] = useState(() => readNotificationPrefs());
  const [isDemo, setIsDemo] = useState(false);
  const [isLocalPreview, setIsLocalPreview] = useState(false);
  const [isProfileDemo, setIsProfileDemo] = useState(false);
  const [isAddressesDemo, setIsAddressesDemo] = useState(false);
  const [isBookingsDemo, setIsBookingsDemo] = useState(false);
  const [isPaymentsDemo, setIsPaymentsDemo] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [paymentsError, setPaymentsError] = useState('');

  const refreshAll = useCallback(async () => {
    if (authLoading) {
      return;
    }
    setLoading(true);
    setError('');
    setPaymentsError('');
    try {
      const [profileRes, addressesRes, bookingsRes, txResult] = await Promise.all([
        customerService.getProfile(),
        customerService.getSavedAddresses(),
        customerBookingService.listBookings(),
        customerPaymentService.listTransactions().then(
          (res) => ({ ok: true, res }),
          (err) => ({ ok: false, err })
        ),
      ]);
      setProfile(profileRes.data);
      setAddresses(addressesRes.data || []);
      setBookings(bookingsRes.data || []);
      if (txResult.ok) {
        setTransactions(txResult.res.data || []);
        setIsPaymentsDemo(Boolean(txResult.res.isDemo));
      } else {
        setTransactions([]);
        setIsPaymentsDemo(false);
        setPaymentsError(
          txResult.err?.response?.data?.message ||
            txResult.err?.message ||
            'Unable to load payment transactions.'
        );
      }
      setIsProfileDemo(Boolean(profileRes.isDemo));
      setIsLocalPreview(Boolean(profileRes.isPreview));
      setIsAddressesDemo(Boolean(addressesRes.isDemo));
      setIsBookingsDemo(Boolean(bookingsRes.isDemo));
      setIsDemo(
        Boolean(
          profileRes.isDemo ||
            addressesRes.isDemo ||
            bookingsRes.isDemo ||
            (txResult.ok && txResult.res.isDemo)
        )
      );
    } catch (err) {
      const status = err?.response?.status;
      if (status === 401) {
        setError('Your session is not authenticated. Please sign in to load your customer profile.');
      } else if (status === 403) {
        setError('Access denied. Your account does not have permission to view this customer workspace.');
      } else {
        setError(err?.response?.data?.message || err.message || 'Unable to load customer portal.');
      }
    } finally {
      setLoading(false);
    }
  }, [authLoading, isAuthenticated, isCustomerPreview]);

  useEffect(() => {
    if (!authLoading) {
      refreshAll();
    }
  }, [authLoading, refreshAll]);

  const addNotification = useCallback(
    ({ eventType, category = 'BOOKING', bookingId = null, bookingNumber = '', title, description }) => {
      const entry = {
        id: `notif-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
        eventType,
        category,
        bookingId,
        bookingNumber,
        title,
        description,
        read: false,
        createdAt: new Date().toISOString(),
      };
      setNotifications((prev) => {
        const next = [entry, ...prev].slice(0, 50);
        writeNotifications(next);
        return next;
      });
      if (notificationPrefs.soundEnabled) {
        playNotificationChime();
      }
      if (notificationPrefs.browserPushEnabled) {
        dispatchBrowserNotification(entry);
      }
      return entry;
    },
    [notificationPrefs.browserPushEnabled, notificationPrefs.soundEnabled]
  );

  const markNotificationRead = useCallback((id) => {
    setNotifications((prev) => {
      const next = prev.map((n) => (n.id === id ? { ...n, read: true } : n));
      writeNotifications(next);
      return next;
    });
  }, []);

  const markAllNotificationsRead = useCallback(() => {
    setNotifications((prev) => {
      const next = prev.map((n) => ({ ...n, read: true }));
      writeNotifications(next);
      return next;
    });
  }, []);

  const clearNotifications = useCallback(() => {
    writeNotifications([]);
    setNotifications([]);
  }, []);

  const updateNotificationPrefs = useCallback((patch) => {
    setNotificationPrefs((prev) => {
      const next = { ...prev, ...patch };
      writeNotificationPrefs(next);
      return next;
    });
  }, []);

  const enableBrowserNotifications = useCallback(async () => {
    const permission = await requestBrowserNotificationPermission();
    const granted = permission === 'granted';
    updateNotificationPrefs({ browserPushEnabled: granted });
    return permission;
  }, [updateNotificationPrefs]);

  const unreadCount = useMemo(
    () => notifications.filter((n) => !n.read).length,
    [notifications]
  );

  const value = useMemo(
    () => ({
      profile,
      addresses,
      bookings,
      transactions,
      notifications,
      unreadCount,
      notificationPrefs,
      isDemo,
      isLocalPreview,
      isProfileDemo,
      isAddressesDemo,
      isBookingsDemo,
      isPaymentsDemo,
      loading,
      error,
      paymentsError,
      refreshAll,
      addNotification,
      markNotificationRead,
      markAllNotificationsRead,
      clearNotifications,
      updateNotificationPrefs,
      enableBrowserNotifications,
    }),
    [
      profile,
      addresses,
      bookings,
      transactions,
      notifications,
      unreadCount,
      notificationPrefs,
      isDemo,
      isLocalPreview,
      isProfileDemo,
      isAddressesDemo,
      isBookingsDemo,
      isPaymentsDemo,
      loading,
      error,
      paymentsError,
      refreshAll,
      addNotification,
      markNotificationRead,
      markAllNotificationsRead,
      clearNotifications,
      updateNotificationPrefs,
      enableBrowserNotifications,
    ]
  );

  return <CustomerPortalContext.Provider value={value}>{children}</CustomerPortalContext.Provider>;
}

export function useOptionalCustomerPortal() {
  return useContext(CustomerPortalContext);
}

export function useCustomerPortal() {
  const ctx = useContext(CustomerPortalContext);
  if (!ctx) {
    throw new Error('useCustomerPortal must be used inside CustomerPortalProvider.');
  }
  return ctx;
}
