/* Parcel-Mithra Service Worker for Native-Style Mobile & Desktop Web Push */
self.addEventListener('install', () => {
  self.skipWaiting();
});

self.addEventListener('activate', (event) => {
  event.waitUntil(self.clients.claim());
});

function toSafeRelativePath(candidate, fallback) {
  if (typeof candidate === 'string' && candidate.startsWith('/') && !candidate.startsWith('//')) {
    return candidate;
  }
  return fallback;
}

self.addEventListener('push', (event) => {
  let payload = {
    title: 'Parcel Mithra Update',
    body: 'You have a new delivery status update.',
    icon: '/parcel-mithra-logo.png',
    badge: '/favicon-48.png',
    url: '/customer/bookings',
  };
  try {
    if (event.data) {
      payload = { ...payload, ...event.data.json() };
    }
  } catch {
    // Fallback to default payload
  }

  const fallbackUrl = payload.bookingId ? `/customer/tracking?bookingId=${payload.bookingId}` : '/customer/bookings';
  const targetUrl = toSafeRelativePath(payload.url, fallbackUrl);

  const bodyText =
    payload.bookingNumber && payload.body && !String(payload.body).includes(payload.bookingNumber)
      ? `[${payload.bookingNumber}] ${payload.body}`
      : payload.body;

  event.waitUntil(
    self.registration.showNotification(payload.title || 'Parcel Mithra Update', {
      body: bodyText,
      icon: payload.icon || '/parcel-mithra-logo.png',
      badge: payload.badge || '/favicon-48.png',
      tag: payload.tag || (payload.bookingId ? `booking-${payload.bookingId}` : 'parcel-mithra-update'),
      renotify: Boolean(payload.tag),
      data: {
        url: targetUrl,
        bookingId: payload.bookingId || null,
        bookingNumber: payload.bookingNumber || null,
      },
    })
  );
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const data = event.notification?.data || {};
  const fallbackUrl = data.bookingId ? `/customer/tracking?bookingId=${data.bookingId}` : '/customer/bookings';
  const targetUrl = toSafeRelativePath(data.url, fallbackUrl);

  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((clients) => {
      for (const client of clients) {
        if ('focus' in client) {
          if ('navigate' in client) {
            client.navigate(targetUrl);
          }
          return client.focus();
        }
      }
      if (self.clients.openWindow) {
        return self.clients.openWindow(targetUrl);
      }
      return undefined;
    })
  );
});
