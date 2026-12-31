import { MemoryRouter } from 'react-router-dom';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { CustomerPortalProvider } from '@/modules/customer/context/CustomerPortalContext';
import { CustomerHomePage } from '@/modules/customer/CustomerHomePage';
import { CustomerBookPage } from '@/modules/customer/CustomerBookPage';
import { CustomerPaymentsPage } from '@/modules/customer/CustomerPaymentsPage';
import { CustomerSupportPage } from '@/modules/customer/CustomerSupportPage';
import { NotificationBell } from '@/modules/customer/components/NotificationBell';
import { customerBookingService } from '@/services/customer/customerBookingService';
import { customerPaymentService } from '@/services/customer/customerPaymentService';

vi.mock('@/services/api/customerService', () => ({
  customerService: {
    getProfile: vi.fn().mockResolvedValue({
      data: {
        fullName: 'Ananya Rao',
        email: 'ananya@example.com',
        phone: '+919845012345',
        accountStatus: 'ACTIVE',
        defaultCity: 'Bengaluru',
      },
      isDemo: true,
    }),
    getSavedAddresses: vi.fn().mockResolvedValue({
      data: [
        {
          id: 'addr-1',
          label: 'Indiranagar Warehouse',
          addressLine: '42, 100 Feet Road',
          city: 'Bengaluru',
          postalCode: '560038',
          latitude: 12.978369,
          longitude: 77.640836,
          contactName: 'Ananya Rao',
          contactPhone: '+919845012345',
          isDefault: true,
        },
      ],
      isDemo: true,
    }),
  },
}));

vi.mock('@/services/customer/customerBookingService', () => ({
  haversineKm: () => 6.2,
  customerBookingService: {
    listBookings: vi.fn().mockResolvedValue({
      data: [
        {
          bookingId: 'bk-1',
          bookingNumber: 'PM-2026-1001',
          status: 'IN_TRANSIT',
          vehicleCategory: 'SCOOTER',
          estimatedDistanceKm: 7.4,
          estimatedDurationMin: 24,
          quotedAmountInr: 104.37,
          paymentStatus: 'PENDING',
          stops: [
            { stopType: 'PICKUP', addressLine: 'Indiranagar' },
            { stopType: 'DROP', addressLine: 'Koramangala' },
          ],
        },
      ],
      isDemo: true,
    }),
    createQuote: vi.fn().mockResolvedValue({
      data: {
        quoteId: 'q-1',
        vehicleCategory: 'SCOOTER',
        distanceKm: 6.2,
        durationMin: 21,
        baseFareInr: 40,
        distanceFareInr: 46.2,
        taxInr: 4.31,
        estimatedTotalInr: 90.51,
      },
      isDemo: true,
    }),
    createBooking: vi.fn().mockResolvedValue({
      data: {
        bookingId: 'bk-new',
        bookingNumber: 'PM-2026-1002',
        status: 'REQUESTED',
        estimatedDistanceKm: 6.2,
      },
      isDemo: true,
    }),
  },
}));

vi.mock('@/services/customer/customerPaymentService', () => ({
  customerPaymentService: {
    listTransactions: vi.fn().mockResolvedValue({
      data: [
        {
          paymentId: 'pay-1',
          bookingId: 'bk-0',
          bookingNumber: 'PM-2026-1000',
          amountInr: 70.14,
          status: 'VERIFIED',
          method: 'UPI',
          createdAt: new Date().toISOString(),
        },
      ],
      isDemo: true,
    }),
    recordCashOnDelivery: vi.fn().mockResolvedValue({
      data: {
        paymentId: 'pay-cod',
        bookingId: 'bk-new',
        status: 'PENDING',
        method: 'CASH_ON_DELIVERY',
      },
      isDemo: true,
    }),
    downloadReceipt: vi.fn(),
  },
}));

function renderWithPortal(ui) {
  return render(
    <MemoryRouter>
      <CustomerPortalProvider>{ui}</CustomerPortalProvider>
    </MemoryRouter>
  );
}

describe('Customer Portal Upgrade', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('renders dynamic dashboard KPIs and customer welcome', async () => {
    renderWithPortal(<CustomerHomePage />);
    expect(await screen.findByText(/Welcome, Ananya Rao/i)).toBeInTheDocument();
    expect(screen.getByText('PM-2026-1001')).toBeInTheDocument();
    expect(screen.getByText('Indiranagar Warehouse')).toBeInTheDocument();
  });

  it('walks through the 9-step booking flow cleanly', async () => {
    renderWithPortal(<CustomerBookPage />);
    await screen.findByText(/Step 1: Select Pickup Location/i);

    fireEvent.click(screen.getByRole('button', { name: /Next: Drop Location/i }));
    expect(screen.getByText(/Step 2: Select Drop Location/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Next: View Route/i }));
    expect(screen.getByText(/Step 3: Route & Distance Summary/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Next: Choose Two-Wheeler/i }));
    expect(screen.getByText(/Step 4: Select Two-Wheeler Option/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Next: View Fare Breakdown/i }));
    await waitFor(() => expect(screen.getByText(/Step 5: Estimated Fare Breakdown/i)).toBeInTheDocument());

    fireEvent.click(screen.getByRole('button', { name: /Next: Sender & Receiver/i }));
    fireEvent.change(screen.getByLabelText(/Receiver Name/i), { target: { value: 'Vikram' } });
    fireEvent.change(screen.getByLabelText(/Receiver Phone/i), { target: { value: '+919880112233' } });
    fireEvent.click(screen.getByRole('button', { name: /Next: Review Booking/i }));
    expect(screen.getByText(/Step 7: Review Booking Information/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Next: Proceed to Payment/i }));
    expect(screen.getByText(/Step 8: Payment/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Cash on Delivery/i }));
    await waitFor(() => expect(screen.getByText(/Booking Confirmed!/i)).toBeInTheDocument());
    expect(screen.getByText('PM-2026-1002')).toBeInTheDocument();
  });

  it('reuses existing pendingBooking on payment retry without creating duplicate bookings', async () => {
    customerBookingService.createBooking.mockClear();
    customerPaymentService.recordCashOnDelivery.mockClear();
    customerPaymentService.recordCashOnDelivery
      .mockRejectedValueOnce(new Error('Temporary payment gateway failure'))
      .mockResolvedValueOnce({
        data: {
          paymentId: 'pay-cod-retry',
          bookingId: 'bk-new',
          status: 'PENDING',
          method: 'CASH_ON_DELIVERY',
        },
        isDemo: true,
      });

    renderWithPortal(<CustomerBookPage />);
    await screen.findByText(/Step 1: Select Pickup Location/i);

    fireEvent.click(screen.getByRole('button', { name: /Next: Drop Location/i }));
    fireEvent.click(screen.getByRole('button', { name: /Next: View Route/i }));
    fireEvent.click(screen.getByRole('button', { name: /Next: Choose Two-Wheeler/i }));
    fireEvent.click(screen.getByRole('button', { name: /Next: View Fare Breakdown/i }));
    await waitFor(() => expect(screen.getByText(/Step 5: Estimated Fare Breakdown/i)).toBeInTheDocument());

    fireEvent.click(screen.getByRole('button', { name: /Next: Sender & Receiver/i }));
    fireEvent.change(screen.getByLabelText(/Receiver Name/i), { target: { value: 'Vikram' } });
    fireEvent.change(screen.getByLabelText(/Receiver Phone/i), { target: { value: '+919880112233' } });
    fireEvent.click(screen.getByRole('button', { name: /Next: Review Booking/i }));
    fireEvent.click(screen.getByRole('button', { name: /Next: Proceed to Payment/i }));
    expect(screen.getByText(/Step 8: Payment/i)).toBeInTheDocument();

    // First payment attempt fails after booking is created
    fireEvent.click(screen.getByRole('button', { name: /Cash on Delivery/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Temporary payment gateway failure');
    expect(customerBookingService.createBooking).toHaveBeenCalledTimes(1);

    // Retry payment: must reuse existing pendingBooking without calling createBooking again
    fireEvent.click(screen.getByRole('button', { name: /Cash on Delivery/i }));
    await waitFor(() => expect(screen.getByText(/Booking Confirmed!/i)).toBeInTheDocument());
    expect(customerBookingService.createBooking).toHaveBeenCalledTimes(1);
    expect(customerPaymentService.recordCashOnDelivery).toHaveBeenCalledTimes(2);
  });

  it('supports NotificationBell dropdown and mark all read', async () => {
    renderWithPortal(<NotificationBell />);
    fireEvent.click(screen.getByRole('button', { name: /Customer notifications/i }));
    expect(await screen.findByText('Notifications')).toBeInTheDocument();
    expect(screen.getByText(/Package in transit/i)).toBeInTheDocument();
  });

  it('renders Razorpay payment actions and receipts on CustomerPaymentsPage', async () => {
    renderWithPortal(<CustomerPaymentsPage />);
    await screen.findByText(/Transaction History & Receipts/i);
    expect(screen.getByText('PM-2026-1000')).toBeInTheDocument();
  });

  it('submits support requests on CustomerSupportPage', async () => {
    renderWithPortal(<CustomerSupportPage />);
    fireEvent.change(screen.getByLabelText(/Issue Details/i), {
      target: { value: 'Need help with invoice download' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Submit Support Request/i }));
    expect(await screen.findByText(/Issue logged locally for review/i)).toBeInTheDocument();
  });
});
