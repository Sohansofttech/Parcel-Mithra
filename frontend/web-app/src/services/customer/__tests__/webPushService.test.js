import { beforeEach, describe, expect, it, vi } from 'vitest';
import apiClient from '@/services/api/apiClient';
import { webPushService } from '@/services/customer/webPushService';

vi.mock('@/services/api/apiClient', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    delete: vi.fn(),
  },
}));

describe('webPushService', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('handles unsupported browsers gracefully without calling backend', async () => {
    const origSW = navigator.serviceWorker;
    Object.defineProperty(navigator, 'serviceWorker', { value: undefined, configurable: true });

    const res = await webPushService.enablePushNotifications();
    expect(res.supported).toBe(false);
    expect(res.subscribed).toBe(false);
    expect(apiClient.post).not.toHaveBeenCalled();

    Object.defineProperty(navigator, 'serviceWorker', { value: origSW, configurable: true });
  });

  it('handles denied notification permission without subscribing', async () => {
    Object.defineProperty(navigator, 'serviceWorker', {
      value: { register: vi.fn(), ready: Promise.resolve({}) },
      configurable: true,
    });
    window.PushManager = function PushManager() {};
    window.Notification = {
      permission: 'default',
      requestPermission: vi.fn().mockResolvedValue('denied'),
    };

    const res = await webPushService.enablePushNotifications();
    expect(res.supported).toBe(true);
    expect(res.subscribed).toBe(false);
    expect(res.permission).toBe('denied');
    expect(apiClient.post).not.toHaveBeenCalled();
  });

  it('registers push subscription with backend when permission is granted', async () => {
    const mockSub = {
      toJSON: () => ({
        endpoint: 'https://fcm.googleapis.com/fcm/send/sub-1',
        keys: { p256dh: 'p256-key', auth: 'auth-key' },
      }),
    };
    const mockReg = {
      pushManager: {
        getSubscription: vi.fn().mockResolvedValue(null),
        subscribe: vi.fn().mockResolvedValue(mockSub),
      },
    };
    Object.defineProperty(navigator, 'serviceWorker', {
      value: {
        register: vi.fn().mockResolvedValue(mockReg),
        ready: Promise.resolve(mockReg),
      },
      configurable: true,
    });
    window.PushManager = function PushManager() {};
    window.Notification = {
      permission: 'granted',
      requestPermission: vi.fn().mockResolvedValue('granted'),
    };

    // Valid 65-byte uncompressed VAPID public key base64url
    const vapidKey = 'B'.repeat(87);
    apiClient.get.mockResolvedValueOnce({ data: { data: { configured: true, publicKey: vapidKey } } });
    apiClient.post.mockResolvedValueOnce({
      data: { data: { configured: true, subscribed: true, pushEnabled: true, subscriptionCount: 1 } },
    });

    const res = await webPushService.enablePushNotifications();
    expect(res.subscribed).toBe(true);
    expect(apiClient.post).toHaveBeenCalledWith('/notifications/push/subscribe', {
      endpoint: 'https://fcm.googleapis.com/fcm/send/sub-1',
      keys: { p256dh: 'p256-key', auth: 'auth-key' },
    });
  });
});
