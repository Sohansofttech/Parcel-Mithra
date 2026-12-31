import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { BOOKING_STATUS, ROLES } from '@/constants/appConstants';
import { AuthContext } from '@/context/AuthContext';
import apiClient from '@/services/api/apiClient';
import { customerService } from '@/services/api/customerService';

let forceMapsUnconfigured = false;
vi.mock('@/services/integrations/integrationsConfig', async (importOriginal) => {
  const actual = await importOriginal();
  return {
    integrationsConfig: {
      ...actual.integrationsConfig,
      get googleMapsApiKey() {
        return forceMapsUnconfigured ? '' : actual.integrationsConfig.googleMapsApiKey;
      },
      get isGoogleMapsConfigured() {
        return forceMapsUnconfigured ? false : actual.integrationsConfig.isGoogleMapsConfigured;
      },
    },
  };
});
import { CustomerTrackingPage } from '@/modules/customer/CustomerTrackingPage';
import { LiveTrackingMap } from '@/modules/customer/components/LiveTrackingMap';

const authContextValue = (overrides = {}) => ({
  isAuthenticated: true,
  isAuthConfigured: true,
  isCustomerPreview: false,
  role: ROLES.CUSTOMER,
  loading: false,
  ...overrides,
});

const baseBookingListItem = {
  bookingId: 'bk-live-1',
  bookingNumber: 'PM-TRACK-101',
  status: BOOKING_STATUS.IN_TRANSIT,
  vehicleCategory: 'SCOOTER',
  createdAt: '2026-12-29T09:00:00Z',
  stops: [
    { stopType: 'PICKUP', sequenceOrder: 0, addressLine: 'Indiranagar 100ft Rd', latitude: 12.97, longitude: 77.64 },
    { stopType: 'DROP', sequenceOrder: 2, addressLine: 'HSR Sector 2', latitude: 12.91, longitude: 77.64 },
  ],
};

const fullTrackingPayload = {
  bookingId: 'bk-live-1',
  bookingNumber: 'PM-TRACK-101',
  status: BOOKING_STATUS.IN_TRANSIT,
  vehicleCategory: 'SCOOTER',
  estimatedDistanceKm: 8.4,
  estimatedDurationMin: 24,
  startedAt: '2026-12-29T09:10:00Z',
  completedAt: null,
  driver: {
    driverName: 'Kiran Kumar',
    ratingAvg: 4.8,
    vehicleRegistrationNumber: 'KA01AB1234',
    vehicleMake: 'Honda',
    vehicleModel: 'Activa 6G',
  },
  stops: [
    {
      stopId: 'stop-1',
      stopType: 'PICKUP',
      sequenceOrder: 0,
      addressLine: 'Indiranagar 100ft Rd',
      landmark: 'Near Metro',
      latitude: 12.97,
      longitude: 77.64,
      arrivedAt: '2026-12-29T09:05:00Z',
      completedAt: '2026-12-29T09:10:00Z',
    },
    {
      stopId: 'stop-2',
      stopType: 'WAYPOINT',
      sequenceOrder: 1,
      addressLine: 'Koramangala 4th Block',
      landmark: 'Sony Signal',
      latitude: 12.93,
      longitude: 77.62,
      arrivedAt: null,
      completedAt: null,
    },
    {
      stopId: 'stop-3',
      stopType: 'DROP',
      sequenceOrder: 2,
      addressLine: 'HSR Sector 2',
      landmark: null,
      latitude: 12.91,
      longitude: 77.64,
      arrivedAt: null,
      completedAt: null,
    },
  ],
  events: [
    {
      eventId: 'evt-1',
      eventType: 'IN_TRANSIT',
      description: 'Trip started and in transit to drop',
      latitude: 12.95,
      longitude: 77.63,
      recordedAt: '2026-12-29T09:10:00Z',
    },
  ],
  latestLocation: {
    latitude: 12.94567,
    longitude: 77.6321,
    headingDeg: 180,
    speedKmph: 32.5,
    accuracyM: 10,
    recordedAt: '2026-12-29T09:12:00Z',
  },
};

describe('Stage D4 — Customer Live Tracking Integration', () => {
  afterEach(() => {
    forceMapsUnconfigured = false;
    vi.restoreAllMocks();
    vi.useRealTimers();
    delete window.google;
    document.querySelectorAll('script[data-parcel-mithra-gmaps="true"]').forEach((el) => el.remove());
    Object.defineProperty(document, 'visibilityState', {
      configurable: true,
      value: 'visible',
    });
  });

  it('customerService.getBookingTracking calls GET /customers/bookings/{id}/tracking and rejects missing ID', async () => {
    await expect(customerService.getBookingTracking('')).rejects.toThrow(/Booking ID is required/i);

    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValueOnce({
      data: { data: fullTrackingPayload },
    });

    const result = await customerService.getBookingTracking('bk-live-1');
    expect(getSpy).toHaveBeenCalledWith('/customers/bookings/bk-live-1/tracking');
    expect(result.data).toEqual(fullTrackingPayload);
    expect(result.isDemo).toBe(false);
  });

  it('requests a customer-owned delivery completion OTP from the backend', async () => {
    await expect(customerService.requestDeliveryOtp('')).rejects.toThrow(/Booking ID is required/i);
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValueOnce({
      data: { success: true, data: { bookingId: 'bk-live-1', otp: '123456', channel: 'IN_APP' } },
    });

    const result = await customerService.requestDeliveryOtp('bk-live-1');

    expect(postSpy).toHaveBeenCalledWith('/customers/bookings/bk-live-1/delivery-otp');
    expect(result.data).toEqual({ bookingId: 'bk-live-1', otp: '123456', channel: 'IN_APP' });
  });

  it('requests a 4-digit pickup OTP from /customers/bookings/{id}/pickup-otp and renders POD + review when completed', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValueOnce({
      data: { success: true, data: { bookingId: 'bk-live-1', otpType: 'PICKUP', otp: '4829' } },
    });
    const pickupRes = await customerService.generatePickupOtp('bk-live-1');
    expect(postSpy).toHaveBeenCalledWith('/customers/bookings/bk-live-1/pickup-otp');
    expect(pickupRes.data.otp).toBe('4829');

    vi.spyOn(customerService, 'getBookings').mockResolvedValue({
      data: {
        items: [{ ...baseBookingListItem, status: BOOKING_STATUS.COMPLETED }],
        totalElements: 1,
        totalPages: 1,
      },
    });
    vi.spyOn(customerService, 'getBookingTracking').mockResolvedValue({
      data: {
        ...fullTrackingPayload,
        status: BOOKING_STATUS.COMPLETED,
        driver: { ...fullTrackingPayload.driver, phone: '******3210' },
        proofOfDelivery: {
          recipientName: 'Suresh',
          handoverReference: 'POD-REF-01',
          hasPhoto: true,
          hasSignature: true,
          deliveredAt: '2026-12-29T10:15:00Z',
        },
        review: {
          id: 'rev-1',
          rating: 5,
          comment: 'Fast delivery',
        },
      },
      isDemo: false,
    });

    render(
      <AuthContext.Provider value={authContextValue()}>
        <MemoryRouter initialEntries={['/customer/tracking?bookingId=bk-live-1']}>
          <CustomerTrackingPage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    expect(await screen.findByText('Suresh')).toBeInTheDocument();
    expect(screen.getByText(/Delivery photo · Recipient signature/i)).toBeInTheDocument();
    expect(screen.getByText('******3210')).toBeInTheDocument();
    expect(screen.getByText(/Fast delivery/i)).toBeInTheDocument();
  });

  it('renders driver/vehicle summary, PICKUP/WAYPOINT/DROP stops, tracking timeline, and GPS coordinates', async () => {
    vi.spyOn(customerService, 'getBookings').mockResolvedValue({
      data: { items: [baseBookingListItem], totalElements: 1, totalPages: 1 },
    });
    vi.spyOn(customerService, 'getBookingTracking').mockResolvedValue({
      data: fullTrackingPayload,
      isDemo: false,
    });
    const requestOtp = vi.spyOn(customerService, 'requestDeliveryOtp').mockResolvedValue({
      data: { bookingId: 'bk-live-1', otp: '123456', expiresAt: '2026-12-29T09:30:00Z', channel: 'IN_APP' },
    });

    render(
      <AuthContext.Provider value={authContextValue()}>
        <MemoryRouter initialEntries={['/customer/tracking?bookingId=bk-live-1']}>
          <CustomerTrackingPage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    expect(await screen.findByText('PM-TRACK-101')).toBeInTheDocument();
    await userEvent.click(await screen.findByRole('button', { name: /Generate Delivery OTP/i }));
    expect(requestOtp).toHaveBeenCalledWith('bk-live-1');
    expect(await screen.findByText('123456')).toBeInTheDocument();
    expect(screen.getByText('Kiran Kumar')).toBeInTheDocument();
    expect(screen.getByText(/Honda Activa 6G · KA01AB1234/)).toBeInTheDocument();
    expect(screen.getByText('4.8')).toBeInTheDocument();
    expect(screen.getByText('Pickup Location')).toBeInTheDocument();
    expect(screen.getByText('Waypoint 1')).toBeInTheDocument();
    expect(screen.getByText('Delivery Location')).toBeInTheDocument();
    expect(screen.getByText('Koramangala 4th Block')).toBeInTheDocument();
    expect(screen.getByText('Tracking Timeline')).toBeInTheDocument();
    expect(screen.getByText('Trip started and in transit to drop')).toBeInTheDocument();
    expect(screen.getByText(/12\.94567, 77\.63210/)).toBeInTheDocument();
  });

  it('shows clear GPS-unavailable message when latestLocation is null on an active trip', async () => {
    vi.spyOn(customerService, 'getBookings').mockResolvedValue({
      data: { items: [baseBookingListItem], totalElements: 1, totalPages: 1 },
    });
    vi.spyOn(customerService, 'getBookingTracking').mockResolvedValue({
      data: { ...fullTrackingPayload, latestLocation: null },
      isDemo: false,
    });

    render(
      <AuthContext.Provider value={authContextValue()}>
        <MemoryRouter initialEntries={['/customer/tracking']}>
          <CustomerTrackingPage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    expect(
      await screen.findByText(/Driver GPS location is not yet available/i)
    ).toBeInTheDocument();
  });

  it('polls every 8s for active trips and stops polling when trip becomes COMPLETED or page is hidden', async () => {
    vi.useFakeTimers();

    vi.spyOn(customerService, 'getBookings').mockResolvedValue({
      data: { items: [baseBookingListItem], totalElements: 1, totalPages: 1 },
    });
    const trackingSpy = vi
      .spyOn(customerService, 'getBookingTracking')
      .mockResolvedValueOnce({ data: fullTrackingPayload, isDemo: false })
      .mockResolvedValueOnce({ data: fullTrackingPayload, isDemo: false })
      .mockResolvedValueOnce({
        data: {
          ...fullTrackingPayload,
          status: BOOKING_STATUS.COMPLETED,
          latestLocation: null,
        },
        isDemo: false,
      });

    render(
      <AuthContext.Provider value={authContextValue()}>
        <MemoryRouter initialEntries={['/customer/tracking']}>
          <CustomerTrackingPage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
    });
    expect(trackingSpy).toHaveBeenCalledTimes(1);

    // Hide page -> polling should pause
    Object.defineProperty(document, 'visibilityState', {
      configurable: true,
      value: 'hidden',
    });
    act(() => {
      document.dispatchEvent(new Event('visibilitychange'));
    });
    act(() => {
      vi.advanceTimersByTime(16000);
    });
    expect(trackingSpy).toHaveBeenCalledTimes(1);

    // Restore visibility -> poll runs on next 8s interval
    Object.defineProperty(document, 'visibilityState', {
      configurable: true,
      value: 'visible',
    });
    act(() => {
      document.dispatchEvent(new Event('visibilitychange'));
    });
    await act(async () => {
      vi.advanceTimersByTime(8000);
      await Promise.resolve();
    });
    expect(trackingSpy).toHaveBeenCalledTimes(2);

    // Next poll returns COMPLETED -> polling must stop
    await act(async () => {
      vi.advanceTimersByTime(8000);
      await Promise.resolve();
    });
    expect(trackingSpy).toHaveBeenCalledTimes(3);

    await act(async () => {
      vi.advanceTimersByTime(24000);
      await Promise.resolve();
    });
    expect(trackingSpy).toHaveBeenCalledTimes(3);
  });

  it('prevents duplicate concurrent tracking requests and stops polling on 401/403', async () => {
    vi.useFakeTimers();

    vi.spyOn(customerService, 'getBookings').mockResolvedValue({
      data: { items: [baseBookingListItem], totalElements: 1, totalPages: 1 },
    });

    let resolvePending;
    const trackingSpy = vi
      .spyOn(customerService, 'getBookingTracking')
      .mockResolvedValueOnce({ data: fullTrackingPayload, isDemo: false })
      .mockImplementationOnce(
        () =>
          new Promise((resolve) => {
            resolvePending = resolve;
          })
      )
      .mockRejectedValueOnce({ response: { status: 403, data: { message: 'Forbidden' } } });

    render(
      <AuthContext.Provider value={authContextValue()}>
        <MemoryRouter initialEntries={['/customer/tracking']}>
          <CustomerTrackingPage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
    });
    expect(trackingSpy).toHaveBeenCalledTimes(1);

    // Trigger in-flight poll #2
    await act(async () => {
      vi.advanceTimersByTime(8000);
    });
    expect(trackingSpy).toHaveBeenCalledTimes(2);

    // While #2 is still pending, another 8s tick must NOT fire a duplicate request
    await act(async () => {
      vi.advanceTimersByTime(8000);
    });
    expect(trackingSpy).toHaveBeenCalledTimes(2);

    await act(async () => {
      resolvePending({ data: fullTrackingPayload, isDemo: false });
      await Promise.resolve();
    });

    // Poll #3 returns 403 -> stops further polling
    await act(async () => {
      vi.advanceTimersByTime(8000);
      await Promise.resolve();
    });
    expect(trackingSpy).toHaveBeenCalledTimes(3);

    await act(async () => {
      vi.advanceTimersByTime(16000);
      await Promise.resolve();
    });
    expect(trackingSpy).toHaveBeenCalledTimes(3);
  });

  it('LiveTrackingMap renders graceful fallback when Google Maps API key is unavailable', async () => {
    vi.resetModules();
    vi.doMock('@/services/integrations/integrationsConfig', () => ({
      integrationsConfig: {
        googleMapsApiKey: '',
        isGoogleMapsConfigured: false,
      },
    }));
    const { LiveTrackingMap: UnconfiguredMap } = await import(
      '@/modules/customer/components/LiveTrackingMap'
    );
    render(
      <UnconfiguredMap
        stops={fullTrackingPayload.stops}
        latestLocation={fullTrackingPayload.latestLocation}
        isActiveTrip={true}
      />
    );

    expect(screen.getByTestId('live-tracking-map-fallback')).toBeInTheDocument();
    expect(
      screen.getByRole('link', { name: /Open Driver Pin in Google Maps/i })
    ).toHaveAttribute(
      'href',
      expect.stringContaining('12.94567%2C77.6321')
    );
    vi.doUnmock('@/services/integrations/integrationsConfig');
  });

  it('LiveTrackingMap rejects null, empty, non-numeric, and out-of-range coordinates without inventing (0, 0)', () => {
    const invalidLocations = [
      { latitude: null, longitude: null },
      { latitude: '', longitude: '' },
      { latitude: '   ', longitude: '77.63' },
      { latitude: 'abc', longitude: 77.63 },
      { latitude: 91, longitude: 77.63 },
      { latitude: 12.97, longitude: -181 },
    ];

    for (const badLoc of invalidLocations) {
      const { unmount } = render(
        <LiveTrackingMap
          stops={[]}
          latestLocation={badLoc}
          isActiveTrip={true}
        />
      );
      expect(screen.queryByText(/Driver GPS:/i)).not.toBeInTheDocument();
      expect(screen.getByText(/Driver GPS location is not yet available/i)).toBeInTheDocument();
      unmount();
    }
  });

  it('LiveTrackingMap hides driver GPS when trip is inactive even if coordinates are provided', () => {
    render(
      <LiveTrackingMap
        stops={fullTrackingPayload.stops}
        latestLocation={fullTrackingPayload.latestLocation}
        isActiveTrip={false}
      />
    );

    expect(screen.queryByText(/Driver GPS:/i)).not.toBeInTheDocument();
    expect(
      screen.getByText(/Live driver GPS coordinates are only shared while a trip is actively assigned/i)
    ).toBeInTheDocument();
  });

  it('cleans up polling timers and visibilitychange listeners on unmount', async () => {
    vi.useFakeTimers();
    const removeSpy = vi.spyOn(document, 'removeEventListener');

    vi.spyOn(customerService, 'getBookings').mockResolvedValue({
      data: { items: [baseBookingListItem], totalElements: 1, totalPages: 1 },
    });
    const trackingSpy = vi
      .spyOn(customerService, 'getBookingTracking')
      .mockResolvedValue({ data: fullTrackingPayload, isDemo: false });

    const { unmount } = render(
      <AuthContext.Provider value={authContextValue()}>
        <MemoryRouter initialEntries={['/customer/tracking']}>
          <CustomerTrackingPage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
    });
    expect(trackingSpy).toHaveBeenCalledTimes(1);

    unmount();

    expect(removeSpy).toHaveBeenCalledWith('visibilitychange', expect.any(Function));
    await act(async () => {
      vi.advanceTimersByTime(24000);
    });
    expect(trackingSpy).toHaveBeenCalledTimes(1);
  });

  it('handles Google Maps script failure, retry, marker updates, and unmount marker cleanup', async () => {
    vi.resetModules();
    vi.doMock('@/services/integrations/integrationsConfig', () => ({
      integrationsConfig: {
        googleMapsApiKey: 'test-maps-key',
        isGoogleMapsConfigured: true,
      },
    }));
    const { LiveTrackingMap: ConfiguredLiveTrackingMap } = await import(
      '@/modules/customer/components/LiveTrackingMap'
    );

    const createdMarkers = [];
    const setCenter = vi.fn();
    const setZoom = vi.fn();
    const fitBounds = vi.fn();

    const { unmount: unmountFirst } = render(
      <ConfiguredLiveTrackingMap
        stops={fullTrackingPayload.stops}
        latestLocation={fullTrackingPayload.latestLocation}
        isActiveTrip={true}
      />
    );

    const firstScript = document.querySelector('script[data-parcel-mithra-gmaps="true"]');
    expect(firstScript).toBeTruthy();

    await act(async () => {
      firstScript.onerror(new Event('error'));
      await Promise.resolve();
    });

    expect(screen.getByText(/Unable to load Google Maps right now/i)).toBeInTheDocument();
    expect(document.querySelector('script[data-parcel-mithra-gmaps="true"]')).toBeNull();
    unmountFirst();

    // Retry with an existing script tag in DOM that resolves with window.google.maps
    const existingScript = document.createElement('script');
    existingScript.dataset.parcelMithraGmaps = 'true';
    document.head.appendChild(existingScript);

    const { rerender, unmount } = render(
      <ConfiguredLiveTrackingMap
        stops={fullTrackingPayload.stops}
        latestLocation={fullTrackingPayload.latestLocation}
        isActiveTrip={true}
      />
    );

    window.google = {
      maps: {
        Map: vi.fn(function Map() {
          return { setCenter, setZoom, fitBounds };
        }),
        Marker: vi.fn(function Marker(opts) {
          const instance = { opts, setMap: vi.fn() };
          createdMarkers.push(instance);
          return instance;
        }),
        LatLngBounds: vi.fn(function LatLngBounds() {
          return { extend: vi.fn() };
        }),
      },
    };

    await act(async () => {
      existingScript.dispatchEvent(new Event('load'));
      await Promise.resolve();
      await Promise.resolve();
    });

    expect(screen.getByTestId('live-tracking-google-map')).toBeInTheDocument();
    expect(createdMarkers).toHaveLength(4);

    // Update with null location -> previous 4 markers cleared, 3 stop markers created
    rerender(
      <ConfiguredLiveTrackingMap
        stops={fullTrackingPayload.stops}
        latestLocation={null}
        isActiveTrip={true}
      />
    );

    expect(createdMarkers.slice(0, 4).every((m) => m.setMap.mock.calls.some((c) => c[0] === null))).toBe(true);
    expect(createdMarkers).toHaveLength(7);

    // Unmount -> remaining 3 markers cleared
    unmount();
    expect(createdMarkers.slice(4, 7).every((m) => m.setMap.mock.calls.some((c) => c[0] === null))).toBe(true);
    vi.doUnmock('@/services/integrations/integrationsConfig');
  });

  it('recreates Google Maps instance when coordinates disappear and later return', async () => {
    vi.resetModules();
    vi.doMock('@/services/integrations/integrationsConfig', () => ({
      integrationsConfig: {
        googleMapsApiKey: 'test-maps-key',
        isGoogleMapsConfigured: true,
      },
    }));
    const { LiveTrackingMap: ConfiguredLiveTrackingMap } = await import(
      '@/modules/customer/components/LiveTrackingMap'
    );

    const mapConstructorCalls = [];
    const createdMarkers = [];
    window.google = {
      maps: {
        Map: vi.fn(function Map(container) {
          mapConstructorCalls.push(container);
          return { setCenter: vi.fn(), setZoom: vi.fn(), fitBounds: vi.fn() };
        }),
        Marker: vi.fn(function Marker(opts) {
          const instance = { opts, setMap: vi.fn() };
          createdMarkers.push(instance);
          return instance;
        }),
        LatLngBounds: vi.fn(function LatLngBounds() {
          return { extend: vi.fn() };
        }),
      },
    };

    const { rerender } = render(
      <ConfiguredLiveTrackingMap
        stops={[]}
        latestLocation={fullTrackingPayload.latestLocation}
        isActiveTrip={true}
      />
    );

    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
    });

    const firstContainer = screen.getByTestId('live-tracking-google-map');
    expect(mapConstructorCalls).toHaveLength(1);
    expect(mapConstructorCalls[0]).toBe(firstContainer);
    expect(createdMarkers).toHaveLength(1);

    // Coordinates disappear -> fallback renders and existing marker is cleared
    rerender(
      <ConfiguredLiveTrackingMap
        stops={[]}
        latestLocation={null}
        isActiveTrip={true}
      />
    );

    expect(screen.getByTestId('live-tracking-map-fallback')).toBeInTheDocument();
    expect(createdMarkers[0].setMap).toHaveBeenCalledWith(null);

    // Coordinates return -> new map container mounts and receives a new Map instance
    rerender(
      <ConfiguredLiveTrackingMap
        stops={[]}
        latestLocation={fullTrackingPayload.latestLocation}
        isActiveTrip={true}
      />
    );

    const secondContainer = screen.getByTestId('live-tracking-google-map');
    expect(secondContainer).not.toBe(firstContainer);
    expect(mapConstructorCalls).toHaveLength(2);
    expect(mapConstructorCalls[1]).toBe(secondContainer);
    vi.doUnmock('@/services/integrations/integrationsConfig');
  });
});
