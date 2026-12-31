import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { LoginPage } from '@/modules/auth/LoginPage';
import { RegisterPage } from '@/modules/auth/RegisterPage';
import { CustomerPaymentsPage } from '@/modules/customer/CustomerPaymentsPage';
import { ToastProvider } from '@/components/feedback/ToastProvider';

const mockVerifyOtpAndSignIn = vi.fn();
const mockSendMobileOtp = vi.fn();
const mockFetchPublicAuthConfig = vi.fn();
const mockListMyPayments = vi.fn();
const mockExecuteRecaptcha = vi.fn();

vi.mock('@/hooks/useAuth', () => ({
  useAuth: () => ({
    verifyOtpAndSignIn: mockVerifyOtpAndSignIn,
    isAuthenticated: false,
    role: null,
  }),
}));

vi.mock('@/hooks/useRecaptcha', () => ({
  useRecaptcha: () => ({
    ready: true,
    execute: (...args) => mockExecuteRecaptcha(...args),
  }),
}));

vi.mock('@/services/auth/otpAuthService', () => ({
  fetchPublicAuthConfig: (...args) => mockFetchPublicAuthConfig(...args),
  sendMobileOtp: (...args) => mockSendMobileOtp(...args),
  extractApiError: (err, fallback) => err?.message || fallback,
}));

vi.mock('@/services/api/paymentApi', () => ({
  listMyPayments: (...args) => mockListMyPayments(...args),
  createPaymentOrder: vi.fn(),
  verifyPayment: vi.fn(),
}));

const mockGetBookings = vi.fn();

vi.mock('@/services/api/customerService', () => ({
  customerService: {
    getBookings: (...args) => mockGetBookings(...args),
  },
}));

describe('OTP-Only Login & Razorpay Customer Payments', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    sessionStorage.clear();
    localStorage.clear();
    mockExecuteRecaptcha.mockResolvedValue('mock-recaptcha-token');
    mockGetBookings.mockResolvedValue({ data: { items: [] } });
    mockFetchPublicAuthConfig.mockResolvedValue({
      otpProviderConfigured: true,
      recaptchaEnabled: true,
      recaptchaSiteKey: 'public-test-site-key',
      otpResendCooldownSeconds: 60,
    });
  });

  it('renders mobile OTP login without email/password fields and completes send + verify flow', async () => {
    mockSendMobileOtp.mockResolvedValue({
      challengeId: 'ch-123',
      maskedPhone: '******3210',
      resendAfterSeconds: 60,
    });
    mockVerifyOtpAndSignIn.mockResolvedValue({
      id: 'u-1',
      role: 'SUPER_ADMIN',
      fullName: 'Parcel Mithra Admin',
    });

    render(
      <ToastProvider>
        <MemoryRouter initialEntries={['/auth/login']}>
          <Routes>
            <Route path="/auth/login" element={<LoginPage />} />
            <Route path="/super-admin/dashboard" element={<div>Super Admin Portal</div>} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    );

    expect(screen.getByText('Sign in with Mobile OTP')).toBeInTheDocument();
    expect(screen.queryByLabelText(/email/i)).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/password/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/forgot password/i)).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Admin' }));
    fireEvent.change(screen.getByLabelText(/Mobile Number/i), { target: { value: '8884176048' } });
    await waitFor(() => expect(screen.getByRole('button', { name: /Send 6-Digit OTP/i })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: /Send 6-Digit OTP/i }));

    await waitFor(() => expect(mockSendMobileOtp).toHaveBeenCalledTimes(1));
    expect(mockExecuteRecaptcha).toHaveBeenCalledWith('otp_send');
    expect(mockSendMobileOtp).toHaveBeenCalledWith({
      phone: '8884176048',
      recaptchaToken: 'mock-recaptcha-token',
      recaptchaAction: 'otp_send',
    });
    await waitFor(() => expect(screen.getByText('Enter Verification Code')).toBeInTheDocument());

    fireEvent.change(screen.getByLabelText('OTP digit 1'), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: /Verify & Continue/i }));

    await waitFor(() => {
      expect(mockVerifyOtpAndSignIn).toHaveBeenCalledWith(expect.objectContaining({
        phone: '8884176048',
        otp: '123456',
        challengeId: 'ch-123',
        requestedPortal: 'SUPER_ADMIN',
      }));
    });
    await waitFor(() => expect(screen.getByText('Super Admin Portal')).toBeInTheDocument());
  });

  it.each([
    ['Customer', 'CUSTOMER', 'Customer Portal'],
    ['Agent / Partner', 'DRIVER', 'Agent Portal'],
  ])('retains %s selection through OTP verification and redirects to its portal', async (label, role, destination) => {
    mockSendMobileOtp.mockResolvedValue({
      challengeId: 'ch-portal',
      maskedPhone: '******6048',
      resendAfterSeconds: 60,
    });
    mockVerifyOtpAndSignIn.mockResolvedValue({ id: 'u-portal', role, fullName: 'Test User' });

    render(
      <ToastProvider>
        <MemoryRouter initialEntries={['/auth/login']}>
          <Routes>
            <Route path="/auth/login" element={<LoginPage />} />
            <Route path="/customer" element={<div>Customer Portal</div>} />
            <Route path="/driver" element={<div>Agent Portal</div>} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: label }));
    fireEvent.change(screen.getByLabelText(/Mobile Number/i), { target: { value: '8884176048' } });
    await waitFor(() => expect(screen.getByRole('button', { name: /Send 6-Digit OTP/i })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: /Send 6-Digit OTP/i }));
    await waitFor(() => expect(screen.getByText('Enter Verification Code')).toBeInTheDocument());

    fireEvent.change(screen.getByLabelText('OTP digit 1'), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: /Verify & Continue/i }));

    await waitFor(() => expect(mockVerifyOtpAndSignIn).toHaveBeenCalledWith(expect.objectContaining({
      phone: '8884176048',
      requestedPortal: role,
    })));
    await waitFor(() => expect(screen.getByText(destination)).toBeInTheDocument());
  });

  it('offers driver registration when a new Agent selection is verified as a customer', async () => {
    mockSendMobileOtp.mockResolvedValue({ challengeId: 'ch-new-driver', maskedPhone: '******6048' });
    mockVerifyOtpAndSignIn.mockResolvedValue({ id: 'u-new-driver', role: 'CUSTOMER' });

    render(
      <ToastProvider>
        <MemoryRouter initialEntries={['/auth/login']}>
          <Routes>
            <Route path="/auth/login" element={<LoginPage />} />
            <Route path="/driver/register" element={<div>Driver application form</div>} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: 'Agent / Partner' }));
    fireEvent.change(screen.getByLabelText(/Mobile Number/i), { target: { value: '9000012345' } });
    await waitFor(() => expect(screen.getByRole('button', { name: /Send 6-Digit OTP/i })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: /Send 6-Digit OTP/i }));
    await waitFor(() => expect(screen.getByText('Enter Verification Code')).toBeInTheDocument());
    fireEvent.change(screen.getByLabelText('OTP digit 1'), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: /Verify & Continue/i }));

    await waitFor(() => expect(mockVerifyOtpAndSignIn).toHaveBeenCalledWith(expect.objectContaining({
      requestedPortal: 'DRIVER',
    })));
    await waitFor(() => expect(screen.getByText('Driver application form')).toBeInTheDocument());
  });

  it('does not send an OTP when reCAPTCHA token generation fails', async () => {
    mockExecuteRecaptcha.mockRejectedValue(new Error('Google security verification could not load.'));

    render(
      <ToastProvider>
        <MemoryRouter initialEntries={['/auth/login']}>
          <Routes><Route path="/auth/login" element={<LoginPage />} /></Routes>
        </MemoryRouter>
      </ToastProvider>
    );

    fireEvent.change(screen.getByLabelText(/Mobile Number/i), { target: { value: '9876543210' } });
    await waitFor(() => expect(screen.getByRole('button', { name: /Send 6-Digit OTP/i })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: /Send 6-Digit OTP/i }));

    await waitFor(() => expect(screen.getByText('Google security verification could not load.')).toBeInTheDocument());
    expect(mockSendMobileOtp).not.toHaveBeenCalled();
  });

  it('explains backend hostname rejection without exposing a token', async () => {
    mockSendMobileOtp.mockRejectedValue({
      response: { data: { errors: [{ code: 'RECAPTCHA_HOSTNAME_NOT_ALLOWED', message: 'Security verification host mismatch.' }] } },
    });

    render(
      <ToastProvider>
        <MemoryRouter initialEntries={['/auth/login']}>
          <Routes><Route path="/auth/login" element={<LoginPage />} /></Routes>
        </MemoryRouter>
      </ToastProvider>
    );

    fireEvent.change(screen.getByLabelText(/Mobile Number/i), { target: { value: '9876543210' } });
    await waitFor(() => expect(screen.getByRole('button', { name: /Send 6-Digit OTP/i })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: /Send 6-Digit OTP/i }));

    await waitFor(() => expect(screen.getByText(/Add this hostname to the key’s allowed domains/i)).toBeInTheDocument());
    expect(mockSendMobileOtp).toHaveBeenCalledTimes(1);
  });

  it('explains an expired or reused Google token and asks for a fresh OTP request', async () => {
    mockSendMobileOtp.mockRejectedValue({
      response: { data: { errors: [{ code: 'RECAPTCHA_TOKEN_INVALID', message: 'Rejected token.' }] } },
    });

    render(
      <ToastProvider>
        <MemoryRouter initialEntries={['/auth/login']}>
          <Routes><Route path="/auth/login" element={<LoginPage />} /></Routes>
        </MemoryRouter>
      </ToastProvider>
    );

    fireEvent.change(screen.getByLabelText(/Mobile Number/i), { target: { value: '9876543210' } });
    await waitFor(() => expect(screen.getByRole('button', { name: /Send 6-Digit OTP/i })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: /Send 6-Digit OTP/i }));

    await waitFor(() => expect(screen.getByText(/request a fresh OTP and try again/i)).toBeInTheDocument());
    expect(mockExecuteRecaptcha).toHaveBeenCalledWith('otp_send');
    expect(mockSendMobileOtp).toHaveBeenCalledTimes(1);
  });

  it('reports an invalid server reCAPTCHA secret as a server configuration issue', async () => {
    mockSendMobileOtp.mockRejectedValue({
      response: { data: { errors: [{ code: 'RECAPTCHA_SECRET_INVALID', message: 'Provider rejected secret.' }] } },
    });

    render(
      <ToastProvider>
        <MemoryRouter initialEntries={['/auth/login']}>
          <Routes><Route path="/auth/login" element={<LoginPage />} /></Routes>
        </MemoryRouter>
      </ToastProvider>
    );

    fireEvent.change(screen.getByLabelText(/Mobile Number/i), { target: { value: '9876543210' } });
    await waitFor(() => expect(screen.getByRole('button', { name: /Send 6-Digit OTP/i })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: /Send 6-Digit OTP/i }));

    await waitFor(() => expect(screen.getByText(/server security verification is misconfigured/i)).toBeInTheDocument());
    expect(mockSendMobileOtp).toHaveBeenCalledTimes(1);
  });

  it('redirects RegisterPage users to OTP sign-in with no password form', () => {
    render(
      <MemoryRouter>
        <RegisterPage />
      </MemoryRouter>
    );
    expect(screen.getByText('No passwords needed')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Continue with Mobile OTP/i })).toHaveAttribute('href', '/auth/login');
  });

  it('renders CustomerPaymentsPage in Razorpay TEST mode with verified payment history', async () => {
    mockListMyPayments.mockResolvedValue([
      {
        id: 'pay-1',
        bookingId: 'bk-1',
        bookingNumber: 'PM-10001',
        amountInr: 149.5,
        status: 'CAPTURED',
        razorpayOrderId: 'order_test_001',
        signatureVerified: true,
        paidAt: '2026-12-29T10:00:00Z',
      },
    ]);

    render(
      <ToastProvider>
        <MemoryRouter>
          <CustomerPaymentsPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => expect(screen.getByText('PM-10001')).toBeInTheDocument());
    expect(screen.getByText(/TEST MODE ONLY/i)).toBeInTheDocument();
    expect(screen.getByText('order_test_001')).toBeInTheDocument();
    expect(screen.getByText('Verified')).toBeInTheDocument();
  });

  it('lists pending unpaid bookings using bookingId and quotedAmountInr for Razorpay checkout', async () => {
    mockListMyPayments.mockResolvedValue([]);
    mockGetBookings.mockResolvedValue({
      data: {
        items: [
          {
            bookingId: 'bk-unpaid-1',
            bookingNumber: 'PM-20261230-UNPAID1',
            status: 'REQUESTED',
            quotedAmountInr: 185,
          },
        ],
      },
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <CustomerPaymentsPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => expect(screen.getByText('PM-20261230-UNPAID1')).toBeInTheDocument());
    expect(screen.getByRole('button', { name: /Pay ₹185 \(Test\)/i })).toBeInTheDocument();
  });

  it('excludes CASH_ON_DELIVERY bookings from Razorpay pending payments and renders Cash on Delivery status', async () => {
    mockListMyPayments.mockResolvedValue([
      {
        id: 'pay-cod-1',
        bookingId: 'bk-cod-1',
        bookingNumber: 'PM-COD-001',
        amountInr: 120,
        paymentMethod: 'CASH_ON_DELIVERY',
        status: 'PENDING',
        razorpayOrderId: null,
        signatureVerified: false,
        createdAt: '2026-12-30T10:00:00Z',
      },
    ]);
    mockGetBookings.mockResolvedValue({
      data: {
        items: [
          {
            bookingId: 'bk-cod-1',
            bookingNumber: 'PM-COD-001',
            status: 'SEARCHING_DRIVER',
            quotedAmountInr: 120,
          },
        ],
      },
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <CustomerPaymentsPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => expect(screen.getByText('PM-COD-001')).toBeInTheDocument());
    expect(screen.queryByRole('button', { name: /Pay ₹120 \(Test\)/i })).not.toBeInTheDocument();
    expect(screen.getAllByText(/Cash on Delivery/i).length).toBeGreaterThanOrEqual(1);
  });

  it('supports driver-apply redirect flow on LoginPage and routes back to /driver/apply', async () => {
    mockSendMobileOtp.mockResolvedValue({
      challengeId: 'ch-drv-1',
      maskedPhone: '******1111',
      resendAfterSeconds: 60,
    });
    mockVerifyOtpAndSignIn.mockResolvedValue({
      id: 'u-cust-drv',
      role: 'CUSTOMER',
      fullName: 'New Rider',
    });

    render(
      <ToastProvider>
        <MemoryRouter
          initialEntries={[
            {
              pathname: '/auth/login',
              state: { from: { pathname: '/driver/apply' }, intent: 'driver' },
            },
          ]}
        >
          <Routes>
            <Route path="/auth/login" element={<LoginPage />} />
            <Route path="/driver/apply" element={<div>Driver Application Screen</div>} />
          </Routes>
        </MemoryRouter>
      </ToastProvider>
    );

    fireEvent.change(screen.getByLabelText(/Mobile Number/i), { target: { value: '9876541111' } });
    await waitFor(() => expect(screen.getByRole('button', { name: /Send 6-Digit OTP/i })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: /Send 6-Digit OTP/i }));

    await waitFor(() => expect(screen.getByText('Enter Verification Code')).toBeInTheDocument());
    fireEvent.change(screen.getByLabelText('OTP digit 1'), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: /Verify & Continue/i }));

    expect(await screen.findByText('Driver Application Screen')).toBeInTheDocument();
  });
});
