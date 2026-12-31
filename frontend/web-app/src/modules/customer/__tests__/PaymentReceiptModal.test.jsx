import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { PaymentReceiptModal } from '@/modules/customer/components/PaymentReceiptModal';
import { ROUTES } from '@/constants/appConstants';

const SAMPLE_BOOKING = {
  bookingId: 'bk-1',
  bookingNumber: 'PM-2026-1001',
  vehicleCategory: 'SCOOTER',
  createdAt: '2026-12-31T05:30:00Z',
  stops: [
    { stopType: 'PICKUP', addressLine: '42, 100 Feet Road, Indiranagar' },
    { stopType: 'DROP', addressLine: '80 Feet Road, Koramangala' },
  ],
  fareBreakdown: {
    baseFareInr: 40,
    distanceFareInr: 59.4,
    waitingChargeInr: 0,
    surgeChargeInr: 0,
    minimumFareAdjustmentInr: 0,
    discountInr: 5,
    taxInr: 4.97,
  },
};

describe('PaymentReceiptModal', () => {
  it('renders SUCCESSFUL receipt with branding, payment info, booking details, breakdown, and print/PDF actions', () => {
    const printSpy = vi.spyOn(window, 'print').mockImplementation(() => {});
    const onClose = vi.fn();

    render(
      <MemoryRouter initialEntries={['/customer/payments']}>
        <Routes>
          <Route
            path="/customer/payments"
            element={
              <PaymentReceiptModal
                transaction={{
                  paymentId: 'pay-1',
                  razorpayPaymentId: 'pay_test_12345',
                  bookingId: 'bk-1',
                  bookingNumber: 'PM-2026-1001',
                  amountInr: 99.37,
                  status: 'CAPTURED',
                  method: 'UPI',
                  paidAt: '2026-12-31T05:35:00Z',
                }}
                booking={SAMPLE_BOOKING}
                customer={{ fullName: 'Ananya Rao' }}
                onClose={onClose}
              />
            }
          />
          <Route path={ROUTES.CUSTOMER_BOOKINGS} element={<div>My Bookings Page</div>} />
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByText('PAYMENT RECEIPT')).toBeInTheDocument();
    expect(screen.getAllByText('RCPT-PM-2026-1001').length).toBeGreaterThan(0);
    expect(screen.getAllByText('SUCCESSFUL').length).toBeGreaterThan(0);
    expect(screen.getByText(/Thank you for choosing Parcel-Mithra/i)).toBeInTheDocument();
    expect(screen.getByText('pay_test_12345')).toBeInTheDocument();
    expect(screen.getByText('Ananya Rao')).toBeInTheDocument();
    expect(screen.getByText('42, 100 Feet Road, Indiranagar')).toBeInTheDocument();
    expect(screen.getByText('80 Feet Road, Koramangala')).toBeInTheDocument();
    expect(screen.getByText(/99\.37/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Download Receipt \(PDF\)/i }));
    fireEvent.click(screen.getByRole('button', { name: /Print Receipt/i }));
    expect(printSpy).toHaveBeenCalledTimes(2);

    fireEvent.click(screen.getByRole('button', { name: /Back to My Bookings/i }));
    expect(onClose).toHaveBeenCalledTimes(1);
    expect(screen.getByText('My Bookings Page')).toBeInTheDocument();

    printSpy.mockRestore();
  });

  it('renders PENDING and FAILED states accurately without faking success', () => {
    const { rerender } = render(
      <MemoryRouter>
        <PaymentReceiptModal
          transaction={{
            paymentId: 'pay-pend',
            bookingId: 'bk-2',
            bookingNumber: 'PM-2026-1002',
            amountInr: 85,
            status: 'PENDING',
            method: 'CASH_ON_DELIVERY',
            createdAt: '2026-12-31T06:00:00Z',
          }}
        />
      </MemoryRouter>
    );

    expect(screen.getAllByText('PENDING').length).toBeGreaterThan(0);
    expect(screen.getByText(/pending confirmation/i)).toBeInTheDocument();

    rerender(
      <MemoryRouter>
        <PaymentReceiptModal
          transaction={{
            paymentId: 'pay-fail',
            bookingId: 'bk-3',
            bookingNumber: 'PM-2026-1003',
            amountInr: 85,
            status: 'FAILED',
            method: 'RAZORPAY',
            createdAt: '2026-12-31T06:05:00Z',
          }}
        />
      </MemoryRouter>
    );

    expect(screen.getAllByText('FAILED').length).toBeGreaterThan(0);
    expect(screen.getByText(/could not be completed/i)).toBeInTheDocument();
  });
});
