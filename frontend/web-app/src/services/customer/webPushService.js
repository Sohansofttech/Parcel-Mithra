import apiClient from '@/services/api/apiClient';

export function isWebPushSupported() {
  return (
    typeof window !== 'undefined' &&
    'serviceWorker' in navigator &&
    'PushManager' in window &&
    'Notification' in window
  );
}

export function getNotificationPermission() {
  if (typeof window === 'undefined' || !('Notification' in window)) {
    return 'unsupported';
  }
  return Notification.permission;
}

export function urlBase64ToUint8Array(base64String) {
  const padding = '='.repeat((4 - (base64String.length % 4)) % 4);
  const base64 = (base64String + padding).replace(/-/g, '+').replace(/_/g, '/');
  const rawData = window.atob(base64);
  const outputArray = new Uint8Array(rawData.length);
  for (let i = 0; i < rawData.length; i += 1) {
    outputArray[i] = rawData.charCodeAt(i);
  }
  return outputArray;
}

export const webPushService = {
  async getVapidPublicKey() {
    const { data } = await apiClient.get('/notifications/push/vapid-public-key');
    return data?.data ?? data;
  },

  async getStatus() {
    const { data } = await apiClient.get('/notifications/push/status');
    return data?.data ?? data;
  },

  async enablePushNotifications() {
    if (!isWebPushSupported()) {
      return {
        supported: false,
        subscribed: false,
        permission: 'unsupported',
        reason: 'Push notifications are not supported in this browser. On iOS, install Parcel Mithra to your Home Screen first.',
      };
    }

    const permission = await Notification.requestPermission();
    if (permission !== 'granted') {
      return {
        supported: true,
        subscribed: false,
        permission,
        reason:
          permission === 'denied'
            ? 'Notifications are blocked in browser settings. Allow notifications for this site and try again.'
            : 'Notification permission was dismissed.',
      };
    }

    const keyInfo = await this.getVapidPublicKey();
    if (!keyInfo?.configured || !keyInfo?.publicKey) {
      return {
        supported: true,
        subscribed: false,
        permission,
        reason: 'Push notification VAPID keys are not configured on the server yet.',
      };
    }

    const registration = await navigator.serviceWorker.register('/sw.js');
    await navigator.serviceWorker.ready;

    let subscription = await registration.pushManager.getSubscription();
    if (!subscription) {
      subscription = await registration.pushManager.subscribe({
        userVisibleOnly: true,
        applicationServerKey: urlBase64ToUint8Array(keyInfo.publicKey),
      });
    }

    const json = typeof subscription.toJSON === 'function' ? subscription.toJSON() : subscription;
    const { data } = await apiClient.post('/notifications/push/subscribe', {
      endpoint: json.endpoint,
      keys: {
        p256dh: json.keys?.p256dh,
        auth: json.keys?.auth,
      },
    });

    return {
      supported: true,
      permission,
      subscribed: true,
      status: data?.data ?? data,
    };
  },

  async disablePushNotifications() {
    let endpoint = null;
    if (isWebPushSupported()) {
      const registration = await navigator.serviceWorker.getRegistration('/sw.js');
      const subscription = await registration?.pushManager?.getSubscription();
      if (subscription) {
        endpoint = subscription.endpoint;
        await subscription.unsubscribe().catch(() => {});
      }
    }
    const { data } = await apiClient.delete('/notifications/push/unsubscribe', {
      params: endpoint ? { endpoint } : undefined,
    });
    return data?.data ?? data;
  },

  async updatePreference(pushEnabled) {
    const { data } = await apiClient.put('/notifications/push/preferences', { pushEnabled });
    return data?.data ?? data;
  },
};
