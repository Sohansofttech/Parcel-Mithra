import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { useAuth } from '@/hooks/useAuth';
import { adminApi } from '@/services/api/adminService';
import { refreshAccessToken } from '@/services/api/apiClient';

const AdminRealtimeContext = createContext({
  unreadCount: 0,
  connected: false,
  connectionStatus: 'idle',
  lastNotification: null,
  refreshVersion: 0,
  refreshUnreadCount: () => {},
  decrementUnread: () => {},
  setUnreadCount: () => {},
});

function parseSseChunk(chunk) {
  const lines = chunk.split(/\r?\n/);
  let eventName = 'message';
  const dataLines = [];
  for (const line of lines) {
    if (!line || line.startsWith(':')) continue;
    if (line.startsWith('event:')) {
      eventName = line.slice(6).trim();
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trim());
    }
  }
  if (dataLines.length === 0) return null;
  try {
    return { event: eventName, data: JSON.parse(dataLines.join('\n')) };
  } catch {
    return { event: eventName, data: dataLines.join('\n') };
  }
}

export function AdminRealtimeProvider({ children }) {
  const { accessToken, role, isAuthenticated } = useAuth();
  const enabled = Boolean(isAuthenticated && accessToken && role === 'SUPER_ADMIN');
  const [unreadCount, setUnreadCount] = useState(0);
  const [connectionStatus, setConnectionStatus] = useState('idle');
  const [lastNotification, setLastNotification] = useState(null);
  const [refreshVersion, setRefreshVersion] = useState(0);
  const retryTimerRef = useRef(null);
  const tokenRef = useRef(accessToken);
  tokenRef.current = accessToken;

  const refreshUnreadCount = useCallback(async (signal) => {
    if (!enabled || typeof adminApi.getUnreadNotificationCount !== 'function') return;
    try {
      const res = await adminApi.getUnreadNotificationCount(signal);
      const count = res?.data?.unreadCount ?? res?.unreadCount ?? 0;
      setUnreadCount(Number.isFinite(Number(count)) ? Number(count) : 0);
    } catch {
      // Non-fatal: keep existing badge state on transient errors
    }
  }, [enabled]);

  const decrementUnread = useCallback((by = 1) => {
    setUnreadCount((prev) => Math.max(0, prev - by));
  }, []);

  useEffect(() => {
    if (!enabled) {
      setConnectionStatus('idle');
      setUnreadCount(0);
      return undefined;
    }
    const controller = new AbortController();
    refreshUnreadCount(controller.signal);

    // Light fallback poll only while SSE is disconnected (e.g. restrictive proxies)
    const fallbackInterval = window.setInterval(() => {
      refreshUnreadCount();
    }, 60_000);

    return () => {
      controller.abort();
      window.clearInterval(fallbackInterval);
    };
  }, [enabled, refreshUnreadCount]);

  useEffect(() => {
    if (!enabled || typeof fetch !== 'function' || typeof adminApi.getNotificationsStreamUrl !== 'function') {
      return undefined;
    }
    const streamUrl = adminApi.getNotificationsStreamUrl();
    if (!streamUrl) return undefined;

    let cancelled = false;
    let activeController = null;
    let attempt = 0;

    const connect = async () => {
      if (cancelled) return;
      let token = tokenRef.current;
      if (!token) return;

      activeController = new AbortController();
      setConnectionStatus(attempt === 0 ? 'connecting' : 'reconnecting');

      try {
        const response = await fetch(streamUrl, {
          method: 'GET',
          headers: {
            Accept: 'text/event-stream',
            Authorization: `Bearer ${token}`,
          },
          signal: activeController.signal,
        });

        if (response.status === 401) {
          // Attempt single-flight refresh once before backing off
          try {
            const nextToken = await refreshAccessToken();
            if (nextToken && nextToken !== token && !cancelled) {
              tokenRef.current = nextToken;
              attempt = 0;
              retryTimerRef.current = window.setTimeout(connect, 500);
              return;
            }
          } catch {
            // Leave session clearing to apiClient; back off cleanly
          }
          throw new Error('SSE stream unauthorized (HTTP 401)');
        }
        if (response.status === 403) {
          // Forbidden role — do not retry loop
          setConnectionStatus('disconnected');
          return;
        }
        if (!response.ok || !response.body) {
          throw new Error(`SSE stream returned HTTP ${response.status}`);
        }

        attempt = 0;
        setConnectionStatus('live');

        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = '';

        while (!cancelled) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer += decoder.decode(value, { stream: true });
          const frames = buffer.split(/\r?\n\r?\n/);
          buffer = frames.pop() || '';

          for (const frame of frames) {
            const parsed = parseSseChunk(frame);
            if (!parsed) continue;
            if (parsed.event === 'notification' && parsed.data) {
              setLastNotification(parsed.data);
              setUnreadCount((prev) => prev + (parsed.data.read ? 0 : 1));
              setRefreshVersion((prev) => prev + 1);
            } else if (parsed.event === 'dashboard-refresh') {
              setRefreshVersion((prev) => prev + 1);
            }
          }
        }

        // Reconnect cleanly after server emitter timeout / graceful close
        if (!cancelled) {
          setConnectionStatus('reconnecting');
          retryTimerRef.current = window.setTimeout(connect, 1_000);
        }
      } catch (err) {
        if (cancelled || err?.name === 'AbortError') return;
        setConnectionStatus('disconnected');
        attempt = Math.min(attempt + 1, 6);
        const delayMs = Math.min(30_000, 2_000 * attempt);
        retryTimerRef.current = window.setTimeout(connect, delayMs);
      }
    };

    connect();

    return () => {
      cancelled = true;
      if (retryTimerRef.current) {
        window.clearTimeout(retryTimerRef.current);
      }
      if (activeController) {
        activeController.abort();
      }
    };
  }, [enabled]);

  const value = useMemo(
    () => ({
      unreadCount,
      connected: connectionStatus === 'live',
      connectionStatus,
      lastNotification,
      refreshVersion,
      refreshUnreadCount,
      decrementUnread,
      setUnreadCount,
    }),
    [unreadCount, connectionStatus, lastNotification, refreshVersion, refreshUnreadCount, decrementUnread]
  );

  return <AdminRealtimeContext.Provider value={value}>{children}</AdminRealtimeContext.Provider>;
}

export function useAdminRealtime() {
  return useContext(AdminRealtimeContext);
}
