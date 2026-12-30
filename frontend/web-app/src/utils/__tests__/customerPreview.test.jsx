import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { AuthContext, AuthProvider } from '@/context/AuthContext';
import { ProtectedRoute } from '@/app/router/ProtectedRoute';
import { CustomerLayout } from '@/layouts/CustomerLayout/CustomerLayout';
import { CustomerHomePage } from '@/modules/customer/CustomerHomePage';
import { CustomerBookingPage } from '@/modules/customer/CustomerBookingPage';
import { CustomerBookingsPage } from '@/modules/customer/CustomerBookingsPage';
import { CustomerTrackingPage } from '@/modules/customer/CustomerTrackingPage';
import { customerService } from '@/services/api/customerService';
import { BOOKING_STATUS, ROLES, ROUTES } from '@/constants/appConstants';
import {
  assertWritableInPreview,
  DEMO_CUSTOMER_ADDRESSES,
  DEMO_CUSTOMER_PROFILE,
  DEMO_CUSTOMER_USER,
  isCustomerPreviewDismissed,
  isCustomerPreviewEnabled,
  setCustomerPreviewDismissed,
} from '@/utils/customerPreview';

vi.mock('@/constants/appConstants', async (importOriginal) => {
  const actual = await importOriginal();
  return {
    ...actual,
    IS_DEV_DIRECT_PORTAL_MODE: false,
    LOCAL_ADMIN_DASHBOARD_PREVIEW: false,
  };
});

describe('customerPreview development-only guardrails', () => {
  it('denies preview mode when DEV is false even if VITE_CUSTOMER_PREVIEW is true', () => {
    expect(
      isCustomerPreviewEnabled({
        DEV: false,
        VITE_CUSTOMER_PREVIEW: 'true',
      })
    ).toBe(false);

    expect(
      isCustomerPreviewEnabled({
        DEV: undefined,
        VITE_CUSTOMER_PREVIEW: 'true',
      })
    ).toBe(false);
  });

  it('enables preview mode only when DEV is true and VITE_CUSTOMER_PREVIEW is true', () => {
    expect(
      isCustomerPreviewEnabled({
        DEV: true,
        VITE_CUSTOMER_PREVIEW: 'true',
      })
    ).toBe(true);

    expect(
      isCustomerPreviewEnabled({
        DEV: true,
        VITE_CUSTOMER_PREVIEW: 'false',
      })
    ).toBe(false);
  });

  it('blocks write operations when preview mode is enabled', () => {
    expect(() =>
      assertWritableInPreview({
        DEV: true,
        VITE_CUSTOMER_PREVIEW: 'true',
      })
    ).toThrow(/Write operations are disabled in Development Preview Mode/i);

    expect(() =>
      assertWritableInPreview({
        DEV: false,
        VITE_CUSTOMER_PREVIEW: 'true',
      })
    ).not.toThrow();
  });

  it('ProtectedRoute denies unauthenticated /customer access when preview is disabled and blocks /super-admin even in preview', () => {
    render(
      <AuthContext.Provider
        value={{
          isAuthenticated: false,
          isAuthConfigured: true,
          isCustomerPreview: false,
          role: null,
          loading: false,
        }}
      >
        <MemoryRouter initialEntries={[ROUTES.CUSTOMER]}>
          <Routes>
            <Route
              path={ROUTES.CUSTOMER}
              element={
                <ProtectedRoute allowedRoles={[ROLES.CUSTOMER]}>
                  <div>Customer Dashboard</div>
                </ProtectedRoute>
              }
            />
            <Route path={ROUTES.LOGIN} element={<div>Login Screen</div>} />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    );

    expect(screen.getByText('Login Screen')).toBeTruthy();

    render(
      <AuthContext.Provider
        value={{
          isAuthenticated: true,
          isAuthConfigured: true,
          isCustomerPreview: true,
          user: DEMO_CUSTOMER_USER,
          role: ROLES.CUSTOMER,
          loading: false,
        }}
      >
        <MemoryRouter initialEntries={[ROUTES.SUPER_ADMIN_DASHBOARD]}>
          <Routes>
            <Route
              path={ROUTES.SUPER_ADMIN_DASHBOARD}
              element={
                <ProtectedRoute allowedRoles={[ROLES.SUPER_ADMIN]}>
                  <div>Admin Dashboard</div>
                </ProtectedRoute>
              }
            />
            <Route path={ROUTES.UNAUTHORIZED} element={<div>Unauthorized</div>} />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    );

    expect(screen.getByText('Unauthorized')).toBeTruthy();
  });
});

describe('CustomerHomePage overview', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('renders empty state "No bookings yet" and read-only preview controls when no bookings exist', async () => {
    vi.spyOn(customerService, 'getProfile').mockResolvedValueOnce({
      data: DEMO_CUSTOMER_PROFILE,
      isDemo: true,
      isPreview: true,
    });
    vi.spyOn(customerService, 'getSavedAddresses').mockResolvedValueOnce({
      data: DEMO_CUSTOMER_ADDRESSES,
      isDemo: true,
      isPreview: true,
    });
    vi.spyOn(customerService, 'getBookings').mockResolvedValueOnce({
      data: { items: [], totalElements: 0 },
      isDemo: true,
      isPreview: true,
    });

    render(
      <AuthContext.Provider
        value={{
          isAuthenticated: true,
          isAuthConfigured: true,
          isCustomerPreview: true,
          user: DEMO_CUSTOMER_USER,
          role: ROLES.CUSTOMER,
          loading: false,
        }}
      >
        <MemoryRouter>
          <CustomerHomePage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    await waitFor(() => {
      expect(screen.getByText(/Welcome back, Demo Customer/i)).toBeTruthy();
    });

    expect(screen.getAllByText('No bookings yet').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Book a Two-Wheeler').length).toBeGreaterThan(0);
    expect(screen.getByText('demo.customer@parcelmithra.local')).toBeTruthy();
    expect(screen.getByText('29DEMO00000A1Z5')).toBeTruthy();
  });

  it('renders real booking counts, recent bookings, and shipment progress stages', async () => {
    vi.spyOn(customerService, 'getProfile').mockResolvedValueOnce({
      data: {
        fullName: 'Kiran Kumar',
        companyName: 'Kiran Logistics',
        phone: '+919876543210',
        email: 'kiran@example.com',
        defaultCity: 'Bengaluru',
        gstNumber: '29AABCK1234F1Z5',
        accountStatus: 'ACTIVE',
      },
      isDemo: false,
    });
    vi.spyOn(customerService, 'getSavedAddresses').mockResolvedValueOnce({
      data: [
        {
          id: 'a1',
          label: 'Warehouse',
          addressLine: '100 Feet Road',
          city: 'Bengaluru',
          postalCode: '560038',
          isDefault: true,
        },
      ],
      isDemo: false,
    });
    vi.spyOn(customerService, 'getBookings').mockResolvedValueOnce({
      data: {
        totalElements: 2,
        items: [
          {
            bookingId: 'b1',
            bookingNumber: 'PM-2026-001',
            status: BOOKING_STATUS.IN_TRANSIT,
            createdAt: '2026-12-28T09:00:00Z',
            stops: [
              { stopType: 'PICKUP', addressLine: 'Indiranagar' },
              { stopType: 'DROP', addressLine: 'Koramangala' },
            ],
          },
          {
            bookingId: 'b2',
            bookingNumber: 'PM-2026-000',
            status: BOOKING_STATUS.COMPLETED,
            createdAt: '2026-12-27T09:00:00Z',
            stops: [
              { stopType: 'PICKUP', addressLine: 'MG Road' },
              { stopType: 'DROP', addressLine: 'HSR Layout' },
            ],
          },
        ],
      },
      isDemo: false,
    });

    render(
      <AuthContext.Provider
        value={{
          isAuthenticated: true,
          isAuthConfigured: true,
          isCustomerPreview: false,
          role: ROLES.CUSTOMER,
          loading: false,
        }}
      >
        <MemoryRouter>
          <CustomerHomePage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    await waitFor(() => {
      expect(screen.getByText('PM-2026-001')).toBeTruthy();
    });

    expect(screen.getByText(/Active Shipment Progress — PM-2026-001/)).toBeTruthy();
    expect(screen.getByText('Booking Received')).toBeTruthy();
    expect(screen.getByText('Agent Assigned')).toBeTruthy();
    expect(screen.getByText('Pickup Completed')).toBeTruthy();
    expect(screen.getByText('Delivered')).toBeTruthy();
    expect(screen.getByText('View All Bookings')).toBeTruthy();
    expect(screen.getAllByText('View Details').length).toBe(2);
    expect(screen.getAllByText(/Track Shipment/).length).toBe(3);

    const links = screen.getAllByRole('link');
    const hrefs = links.map((l) => l.getAttribute('href'));
    expect(hrefs).toContain('/customer/bookings');
    expect(hrefs).toContain('/customer/bookings?status=ACTIVE');
    expect(hrefs).toContain('/customer/bookings?status=COMPLETED');
    expect(hrefs).toContain('/customer/addresses');
  });

  it('CustomerLayout hides Switch Portal, applies sticky sidebar, and signs out to /auth/login', async () => {
    const signOutMock = vi.fn().mockResolvedValue(undefined);

    const { container } = render(
      <AuthContext.Provider
        value={{
          isAuthenticated: true,
          isAuthConfigured: true,
          isCustomerPreview: true,
          user: DEMO_CUSTOMER_USER,
          role: ROLES.CUSTOMER,
          loading: false,
          signOut: signOutMock,
        }}
      >
        <MemoryRouter initialEntries={[ROUTES.CUSTOMER]}>
          <Routes>
            <Route path={ROUTES.CUSTOMER} element={<CustomerLayout />}>
              <Route index element={<div>Customer Overview Child</div>} />
            </Route>
            <Route path={ROUTES.LOGIN} element={<div>Customer Login Page</div>} />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    );

    expect(screen.getByText('DEVELOPMENT PREVIEW — Demo data only')).toBeTruthy();
    expect(screen.queryByText(/Switch portal/i)).toBeNull();
    expect(screen.queryByText('Driver')).toBeNull();
    expect(screen.queryByText('Super Admin')).toBeNull();

    const aside = container.querySelector('aside');
    expect(aside?.className).toContain('lg:sticky');
    expect(aside?.className).toContain('lg:top-0');
    expect(aside?.className).toContain('lg:h-screen');

    fireEvent.click(screen.getByRole('button', { name: /Sign out/i }));
    await waitFor(() => {
      expect(signOutMock).toHaveBeenCalledTimes(1);
      expect(screen.getByText('Customer Login Page')).toBeTruthy();
    });
  });

  it('persists preview sign-out dismissal in sessionStorage across remount/refresh', async () => {
    setCustomerPreviewDismissed(true);
    expect(isCustomerPreviewDismissed()).toBe(true);

    const { unmount } = render(
      <AuthProvider>
        <MemoryRouter initialEntries={[ROUTES.CUSTOMER]}>
          <Routes>
            <Route
              path={ROUTES.CUSTOMER}
              element={
                <ProtectedRoute allowedRoles={[ROLES.CUSTOMER]}>
                  <div>Protected Customer Content</div>
                </ProtectedRoute>
              }
            />
            <Route path={ROUTES.LOGIN} element={<div>Login After Refresh</div>} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>
    );

    await waitFor(() => {
      expect(screen.queryByText('Protected Customer Content')).toBeNull();
      expect(
        screen.queryByText('Login After Refresh') ||
          screen.queryByText('Authentication configuration required')
      ).toBeTruthy();
    });

    unmount();
    setCustomerPreviewDismissed(false);
    expect(isCustomerPreviewDismissed()).toBe(false);
  });
});

describe('Customer Portal Integrated Pages', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('CustomerBookingPage quotes and creates a booking through backend service', async () => {
    vi.spyOn(customerService, 'getSavedAddresses').mockResolvedValueOnce({ data: [] });
    vi.spyOn(customerService, 'getVehicleCategories').mockResolvedValueOnce({
      data: [{ code: 'SCOOTER', label: 'Scooter', maxPayloadKg: 30 }],
    });
    const quoteSpy = vi.spyOn(customerService, 'createQuote').mockResolvedValueOnce({
      data: {
        quoteId: 'q-1',
        serviceZoneCode: 'BLR-CORE',
        distanceKm: 5.2,
        durationMin: 18,
        baseFareInr: 40,
        distanceFareInr: 52,
        taxInr: 16.56,
        estimatedTotalInr: 108.56,
        expiresAt: '2026-12-28T17:00:00Z',
      },
    });
    const bookSpy = vi.spyOn(customerService, 'createBooking').mockResolvedValueOnce({
      data: {
        bookingId: 'bk-1',
        bookingNumber: 'PM-2026-901',
        status: BOOKING_STATUS.REQUESTED,
        quotedAmountInr: 108.56,
        estimatedDistanceKm: 5.2,
        estimatedDurationMin: 18,
        vehicleCategory: 'SCOOTER',
      },
    });

    render(
      <AuthContext.Provider
        value={{
          isAuthenticated: true,
          isAuthConfigured: true,
          isCustomerPreview: false,
          role: ROLES.CUSTOMER,
          loading: false,
        }}
      >
        <MemoryRouter>
          <CustomerBookingPage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    await waitFor(() => {
      expect(screen.getByLabelText('Address', { selector: '#pickup-address' })).toBeTruthy();
    });

    fireEvent.change(screen.getByLabelText('Address', { selector: '#pickup-address' }), {
      target: { value: '100 Feet Road, Indiranagar' },
    });
    fireEvent.change(screen.getByLabelText('Latitude', { selector: '#pickup-lat' }), {
      target: { value: '12.978369' },
    });
    fireEvent.change(screen.getByLabelText('Longitude', { selector: '#pickup-lng' }), {
      target: { value: '77.640836' },
    });
    fireEvent.change(screen.getByLabelText('Address', { selector: '#drop-address' }), {
      target: { value: '80 Feet Road, Koramangala' },
    });
    fireEvent.change(screen.getByLabelText('Latitude', { selector: '#drop-lat' }), {
      target: { value: '12.935193' },
    });
    fireEvent.change(screen.getByLabelText('Longitude', { selector: '#drop-lng' }), {
      target: { value: '77.624481' },
    });

    fireEvent.click(screen.getByRole('button', { name: /Get Fare Quote/i }));
    await waitFor(() => {
      expect(quoteSpy).toHaveBeenCalledTimes(1);
      expect(screen.getByText('Server-Verified Fare Quote')).toBeTruthy();
    });

    fireEvent.click(screen.getByRole('button', { name: /Confirm & Create Booking/i }));
    await waitFor(() => {
      expect(bookSpy).toHaveBeenCalledTimes(1);
      expect(screen.getByText('PM-2026-901')).toBeTruthy();
    });
  });

  it('CustomerBookingsPage respects ?status=ACTIVE filter and CustomerTrackingPage renders ShipmentProgress', async () => {
    const sampleItems = [
      {
        bookingId: 'bk-active',
        bookingNumber: 'PM-ACT-1',
        status: BOOKING_STATUS.IN_TRANSIT,
        quotedAmountInr: 120,
        vehicleCategory: 'SCOOTER',
        createdAt: '2026-12-28T10:00:00Z',
        stops: [
          { stopType: 'PICKUP', addressLine: 'Indiranagar' },
          { stopType: 'DROP', addressLine: 'HSR Layout' },
        ],
      },
      {
        bookingId: 'bk-done',
        bookingNumber: 'PM-DONE-2',
        status: BOOKING_STATUS.COMPLETED,
        quotedAmountInr: 90,
        vehicleCategory: 'MOTORCYCLE',
        createdAt: '2026-12-27T10:00:00Z',
        stops: [
          { stopType: 'PICKUP', addressLine: 'MG Road' },
          { stopType: 'DROP', addressLine: 'BTM Layout' },
        ],
      },
    ];
    vi.spyOn(customerService, 'getBookings').mockResolvedValue({
      data: { items: sampleItems, totalElements: 2, totalPages: 1, hasNext: false, hasPrevious: false },
    });
    vi.spyOn(customerService, 'getBookingTracking').mockResolvedValue({
      data: { ...sampleItems[0], events: [], latestLocation: null },
      isDemo: false,
    });

    render(
      <AuthContext.Provider
        value={{
          isAuthenticated: true,
          isAuthConfigured: true,
          isCustomerPreview: false,
          role: ROLES.CUSTOMER,
          loading: false,
        }}
      >
        <MemoryRouter initialEntries={['/customer/bookings?status=ACTIVE']}>
          <CustomerBookingsPage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    await waitFor(() => {
      expect(screen.getByText('PM-ACT-1')).toBeTruthy();
    });
    expect(screen.queryByText('PM-DONE-2')).toBeNull();

    render(
      <AuthContext.Provider
        value={{
          isAuthenticated: true,
          isAuthConfigured: true,
          isCustomerPreview: false,
          role: ROLES.CUSTOMER,
          loading: false,
        }}
      >
        <MemoryRouter initialEntries={['/customer/tracking?bookingId=bk-active']}>
          <CustomerTrackingPage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    await waitFor(() => {
      expect(screen.getByText('In Transit')).toBeTruthy();
      expect(screen.getByText(/Driver GPS location is not yet available/i)).toBeTruthy();
    });
  });

  it('CustomerHomePage formats 403 error and retries cleanly', async () => {
    const profileSpy = vi
      .spyOn(customerService, 'getProfile')
      .mockRejectedValueOnce({ response: { status: 403 } })
      .mockResolvedValueOnce({ data: DEMO_CUSTOMER_PROFILE, isDemo: false });
    vi.spyOn(customerService, 'getSavedAddresses').mockResolvedValue({ data: [] });
    vi.spyOn(customerService, 'getBookings').mockResolvedValue({
      data: { items: [], totalElements: 0 },
    });

    render(
      <AuthContext.Provider
        value={{
          isAuthenticated: true,
          isAuthConfigured: true,
          isCustomerPreview: false,
          role: ROLES.CUSTOMER,
          loading: false,
        }}
      >
        <MemoryRouter>
          <CustomerHomePage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    await waitFor(() => {
      expect(screen.getByText(/Access denied/i)).toBeTruthy();
    });

    fireEvent.click(screen.getByRole('button', { name: /Retry/i }));
    await waitFor(() => {
      expect(profileSpy).toHaveBeenCalledTimes(2);
      expect(screen.getByText(/Welcome back, Demo Customer/i)).toBeTruthy();
    });
  });

  it('CustomerBookingsPage and CustomerTrackingPage show Retry on failure and recover without duplicate calls', async () => {
    const bookingsSpy = vi
      .spyOn(customerService, 'getBookings')
      .mockRejectedValueOnce({ response: { status: 500, data: { message: 'Server error' } } })
      .mockResolvedValueOnce({
        data: { items: [], totalElements: 0, totalPages: 0, hasNext: false, hasPrevious: false },
      });

    render(
      <AuthContext.Provider
        value={{
          isAuthenticated: true,
          isAuthConfigured: true,
          isCustomerPreview: false,
          role: ROLES.CUSTOMER,
          loading: false,
        }}
      >
        <MemoryRouter initialEntries={['/customer/bookings']}>
          <CustomerBookingsPage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    await waitFor(() => {
      expect(screen.getByText('Server error')).toBeTruthy();
    });
    fireEvent.click(screen.getByRole('button', { name: /Retry/i }));
    await waitFor(() => {
      expect(bookingsSpy).toHaveBeenCalledTimes(2);
      expect(screen.getByText('No bookings yet')).toBeTruthy();
    });

    bookingsSpy.mockClear();
    bookingsSpy
      .mockRejectedValueOnce({ message: 'Network Error' })
      .mockResolvedValueOnce({
        data: { items: [], totalElements: 0, totalPages: 0, hasNext: false, hasPrevious: false },
      });

    render(
      <AuthContext.Provider
        value={{
          isAuthenticated: true,
          isAuthConfigured: true,
          isCustomerPreview: false,
          role: ROLES.CUSTOMER,
          loading: false,
        }}
      >
        <MemoryRouter initialEntries={['/customer/tracking']}>
          <CustomerTrackingPage />
        </MemoryRouter>
      </AuthContext.Provider>
    );

    await waitFor(() => {
      expect(screen.getByText(/Unable to reach the PARCEL MITHRA API server/i)).toBeTruthy();
    });
    fireEvent.click(screen.getByRole('button', { name: /Retry/i }));
    await waitFor(() => {
      expect(bookingsSpy).toHaveBeenCalledTimes(2);
      expect(screen.getByText('No shipments to track yet')).toBeTruthy();
    });
  });
});
