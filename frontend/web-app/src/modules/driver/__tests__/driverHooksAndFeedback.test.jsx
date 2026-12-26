import { act, render, renderHook, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useNetworkStatus } from '@/modules/driver/hooks/useNetworkStatus';
import { useDriverLocationPermission } from '@/modules/driver/hooks/useDriverLocationPermission';
import { SampleDataBanner } from '@/modules/driver/components/SampleDataBanner';
import {
  DriverApiErrorBanner,
  DriverLocationDeniedBanner,
  DriverOfflineBanner,
  DriverStateFeedback,
} from '@/modules/driver/components/DriverStateFeedback';

describe('Driver Phase 1 hooks and state feedback components', () => {
  const originalOnLineDescriptor = Object.getOwnPropertyDescriptor(
    window.navigator,
    'onLine'
  );
  const originalGeolocationDescriptor = Object.getOwnPropertyDescriptor(
    window.navigator,
    'geolocation'
  );
  const originalPermissionsDescriptor = Object.getOwnPropertyDescriptor(
    window.navigator,
    'permissions'
  );

  afterEach(() => {
    if (originalOnLineDescriptor) {
      Object.defineProperty(window.navigator, 'onLine', originalOnLineDescriptor);
    }
    if (originalGeolocationDescriptor) {
      Object.defineProperty(
        window.navigator,
        'geolocation',
        originalGeolocationDescriptor
      );
    }
    if (originalPermissionsDescriptor) {
      Object.defineProperty(
        window.navigator,
        'permissions',
        originalPermissionsDescriptor
      );
    }
  });

  it('tracks navigator.onLine and online/offline events in useNetworkStatus', () => {
    Object.defineProperty(window.navigator, 'onLine', {
      configurable: true,
      value: true,
    });

    const { result } = renderHook(() => useNetworkStatus());
    expect(result.current.isOnline).toBe(true);
    expect(result.current.isOffline).toBe(false);

    act(() => {
      window.dispatchEvent(new Event('offline'));
    });

    expect(result.current.isOnline).toBe(false);
    expect(result.current.isOffline).toBe(true);

    act(() => {
      window.dispatchEvent(new Event('online'));
    });

    expect(result.current.isOnline).toBe(true);
  });

  it('reports geolocation permission state honestly without faking coordinates', async () => {
    Object.defineProperty(window.navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: vi.fn((_, onError) => {
          onError({ code: 1, message: 'User denied Geolocation' });
        }),
      },
    });
    Object.defineProperty(window.navigator, 'permissions', {
      configurable: true,
      value: {
        query: vi.fn().mockResolvedValue({ state: 'prompt', onchange: null }),
      },
    });

    const { result } = renderHook(() => useDriverLocationPermission());
    await act(async () => {
      await Promise.resolve();
    });

    expect(result.current.permissionState).toBe('prompt');

    let requestedState;
    await act(async () => {
      requestedState = await result.current.requestPermission();
    });

    expect(requestedState).toBe('denied');
    expect(result.current.permissionState).toBe('denied');
    expect(result.current.error).toMatch(/denied/i);
  });

  it('renders SampleDataBanner when isSampleData is true and hides when false', () => {
    const { rerender } = render(<SampleDataBanner isSampleData />);
    expect(
      screen.getByText(/SAMPLE DATA — Development Preview Only/i)
    ).toBeInTheDocument();

    rerender(<SampleDataBanner isSampleData={false} />);
    expect(
      screen.queryByText(/SAMPLE DATA — Development Preview Only/i)
    ).not.toBeInTheDocument();
  });

  it('renders DriverStateFeedback banners and triggers retry callback', async () => {
    const user = userEvent.setup();
    const onRetry = vi.fn();

    render(
      <div>
        <DriverOfflineBanner isOffline />
        <DriverLocationDeniedBanner permissionState="denied" />
        <DriverApiErrorBanner
          error={new Error('Network Error')}
          onRetry={onRetry}
        />
        <DriverStateFeedback loading loadingLabel="Fetching Bengaluru offers…" />
      </div>
    );

    expect(screen.getByText(/You are offline/i)).toBeInTheDocument();
    expect(screen.getByText(/Location permission denied/i)).toBeInTheDocument();
    expect(screen.getByText(/Fetching Bengaluru offers/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Retry/i }));
    expect(onRetry).toHaveBeenCalledTimes(1);
  });
});
