const STORAGE_NOTIFICATIONS_KEY = 'pm_customer_notifications_v1';
const STORAGE_PREFS_KEY = 'pm_customer_notification_prefs_v1';

export const NOTIFICATION_EVENTS = Object.freeze({
  BOOKING_CREATED: 'BOOKING_CREATED',
  PAYMENT_SUCCESS: 'PAYMENT_SUCCESS',
  DRIVER_ASSIGNED: 'DRIVER_ASSIGNED',
  DRIVER_ACCEPTED: 'DRIVER_ACCEPTED',
  DRIVER_APPROACHING: 'DRIVER_APPROACHING',
  PACKAGE_PICKED_UP: 'PACKAGE_PICKED_UP',
  PACKAGE_IN_TRANSIT: 'PACKAGE_IN_TRANSIT',
  DELIVERY_COMPLETED: 'DELIVERY_COMPLETED',
  BOOKING_CANCELLED: 'BOOKING_CANCELLED',
  PAYMENT_FAILED: 'PAYMENT_FAILED',
});

const DEFAULT_PREFS = {
  inAppEnabled: true,
  browserPushEnabled: false,
  soundEnabled: true,
  orderUpdates: true,
  paymentAlerts: true,
};

const SEED_NOTIFICATIONS = [
  {
    id: 'notif-1001',
    eventType: NOTIFICATION_EVENTS.PACKAGE_IN_TRANSIT,
    category: 'TRACKING',
    bookingId: 'demo-bk-1001',
    bookingNumber: 'PM-2026-1001',
    title: 'Package in transit',
    description: 'Your two-wheeler parcel PM-2026-1001 is on the way to Koramangala.',
    read: false,
    createdAt: new Date(Date.now() - 12 * 60 * 1000).toISOString(),
  },
  {
    id: 'notif-1000',
    eventType: NOTIFICATION_EVENTS.PAYMENT_SUCCESS,
    category: 'PAYMENT',
    bookingId: 'demo-bk-1001',
    bookingNumber: 'PM-2026-1001',
    title: 'Payment successful',
    description: 'Payment of INR 104.37 for PM-2026-1001 was verified.',
    read: true,
    createdAt: new Date(Date.now() - 44 * 60 * 1000).toISOString(),
  },
  {
    id: 'notif-999',
    eventType: NOTIFICATION_EVENTS.DELIVERY_COMPLETED,
    category: 'BOOKING',
    bookingId: 'demo-bk-1000',
    bookingNumber: 'PM-2026-1000',
    title: 'Delivery completed',
    description: 'Booking PM-2026-1000 was delivered at Jayanagar 4th Block.',
    read: true,
    createdAt: new Date(Date.now() - 25 * 60 * 60 * 1000).toISOString(),
  },
];

export function readNotifications() {
  try {
    const raw = localStorage.getItem(STORAGE_NOTIFICATIONS_KEY);
    if (!raw) {
      localStorage.setItem(STORAGE_NOTIFICATIONS_KEY, JSON.stringify(SEED_NOTIFICATIONS));
      return SEED_NOTIFICATIONS;
    }
    return JSON.parse(raw);
  } catch {
    return SEED_NOTIFICATIONS;
  }
}

export function writeNotifications(list) {
  try {
    localStorage.setItem(STORAGE_NOTIFICATIONS_KEY, JSON.stringify(list));
  } catch {
    // Ignore storage errors
  }
}

export function readNotificationPrefs() {
  try {
    const raw = localStorage.getItem(STORAGE_PREFS_KEY);
    return raw ? { ...DEFAULT_PREFS, ...JSON.parse(raw) } : DEFAULT_PREFS;
  } catch {
    return DEFAULT_PREFS;
  }
}

export function writeNotificationPrefs(prefs) {
  try {
    localStorage.setItem(STORAGE_PREFS_KEY, JSON.stringify(prefs));
  } catch {
    // Ignore storage errors
  }
}

export async function registerNotificationServiceWorker() {
  if (typeof navigator === 'undefined' || !('serviceWorker' in navigator)) {
    return { supported: false, registration: null };
  }
  try {
    const registration = await navigator.serviceWorker.register('/sw.js');
    return { supported: true, registration };
  } catch {
    return { supported: false, registration: null };
  }
}

export async function requestBrowserNotificationPermission() {
  if (typeof window === 'undefined' || !('Notification' in window)) {
    return 'unsupported';
  }
  const permission = await window.Notification.requestPermission();
  if (permission === 'granted') {
    await registerNotificationServiceWorker();
  }
  return permission;
}

export function playNotificationChime() {
  try {
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = 'sine';
    osc.frequency.setValueAtTime(880, ctx.currentTime);
    gain.gain.setValueAtTime(0.06, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.18);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 0.18);
  } catch {
    // Ignore audio context restriction
  }
}

export async function dispatchBrowserNotification(item) {
  if (typeof window === 'undefined' || !('Notification' in window)) return;
  if (window.Notification.permission !== 'granted') return;

  const targetUrl = item.bookingId ? `/customer/tracking?bookingId=${item.bookingId}` : '/customer/notifications';
  try {
    const { registration } = await registerNotificationServiceWorker();
    if (registration?.showNotification) {
      await registration.showNotification(item.title, {
        body: item.description,
        icon: '/parcel-mithra-logo.png',
        data: { url: targetUrl },
      });
      return;
    }
  } catch {
    // Fallback to standard Notification API
  }

  const notif = new window.Notification(item.title, {
    body: item.description,
    icon: '/parcel-mithra-logo.png',
  });
  notif.onclick = () => {
    window.focus();
    window.location.assign(targetUrl);
  };
}
