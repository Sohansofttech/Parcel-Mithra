import { describe, expect, it, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { AdminLayout } from '@/layouts/AdminLayout/AdminLayout';
import { AdminHomePage } from '@/modules/admin/AdminHomePage';
import { AdminUsersPage } from '@/modules/admin/AdminUsersPage';
import { AdminPaymentsPage } from '@/modules/admin/AdminPaymentsPage';
import { AdminPricingPage } from '@/modules/admin/AdminPricingPage';
import { AdminPayoutsPage } from '@/modules/admin/AdminPayoutsPage';
import { AdminAuditLogsPage } from '@/modules/admin/AdminAuditLogsPage';
import { AdminSettingsPage } from '@/modules/admin/AdminSettingsPage';
import { AdminLiveTrackingPage } from '@/modules/admin/AdminLiveTrackingPage';
import { ApiErrorBanner } from '@/modules/admin/components/AdminUi';
import { adminApi } from '@/services/api/adminService';

vi.mock('@/hooks/useAuth', () => ({
  useAuth: vi.fn(() => ({
    accessToken: 'mock-super-admin-token',
    role: 'SUPER_ADMIN',
    isAuthenticated: true,
    isAuthConfigured: true,
    loading: false,
    user: { email: 'admin@parcelmithra.in' },
    signOut: vi.fn(),
  })),
}));

vi.mock('@/services/api/adminService', () => ({
  adminApi: {
    getDashboardOverview: vi.fn(),
    getUsers: vi.fn(),
    getPayments: vi.fn(),
    getRefunds: vi.fn(),
    getPricingRules: vi.fn(),
    getPayoutSummary: vi.fn(),
    getAgentEarnings: vi.fn(),
    getPayouts: vi.fn(),
    searchAuditLogs: vi.fn(),
    getSettings: vi.fn(),
    getSystemHealth: vi.fn(),
    getLiveTracking: vi.fn(),
  },
}));

describe('Super Admin Control Centre Modules', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('renders grouped expandable sidebar navigation in AdminLayout', () => {
    render(
      <MemoryRouter initialEntries={['/super-admin/dashboard']}>
        <Routes>
          <Route path="/super-admin/*" element={<AdminLayout />}>
            <Route path="dashboard" element={<div>Overview Content</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByText('Command Centre')).toBeInTheDocument();
    expect(screen.getByText('People & Fleet')).toBeInTheDocument();
    expect(screen.getByText('Operations & Config')).toBeInTheDocument();
    expect(screen.getByText('Finance & Payouts')).toBeInTheDocument();
    expect(screen.getByText('Support & Governance')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Live Tracking/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Pricing & Fares/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Audit Logs/i })).toBeInTheDocument();

    // Collapse group and verify submenu hides
    fireEvent.click(screen.getByRole('button', { name: /Finance & Payouts/i }));
    expect(screen.queryByRole('link', { name: /Reports & Analytics/i })).not.toBeInTheDocument();
  });

  it('keeps an active Super Admin session message free of a misleading sign-in prompt', () => {
    render(
      <MemoryRouter>
        <ApiErrorBanner
          message="Authentication required. Please sign in with a valid account."
          onRetry={vi.fn()}
        />
      </MemoryRouter>
    );

    expect(screen.getByRole('alert')).toHaveTextContent('your Super Admin session remains active');
    expect(screen.queryByRole('link', { name: 'Sign in' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /retry/i })).toBeInTheDocument();
  });

  it('renders Dashboard Overview KPIs and charts from backend data', async () => {
    adminApi.getDashboardOverview.mockResolvedValue({
      success: true,
      data: {
        totalCustomers: 25,
        totalAgents: 15,
        totalVehicles: 13,
        activeAgents: 8,
        availableAgents: 6,
        verifiedAgents: 10,
        pendingAgentVerification: 5,
        totalBookings: 50,
        todaysBookings: 6,
        pendingBookings: 4,
        completedDeliveries: 35,
        cancelledBookings: 5,
        activeDeliveries: 6,
        totalRevenueInr: 12450,
        todaysRevenueInr: 1500,
        pendingPayments: 3,
        successfulPayments: 41,
        refundRequests: 1,
        openDisputes: 2,
        platformCommissionInr: 1867.5,
        agentPayoutsInr: 9500,
        trendSeries: [
          { label: '2026-12-28', bookings: 5, completed: 4, cancelled: 1, revenueInr: 1200, newCustomers: 2, activeAgents: 7 },
          { label: '2026-12-29', bookings: 6, completed: 5, cancelled: 0, revenueInr: 1500, newCustomers: 3, activeAgents: 8 },
        ],
        bookingStatusDistribution: [{ status: 'COMPLETED', count: 35 }],
        recentBookings: [],
        recentPayments: [],
        recentRegistrations: [],
        pendingApprovals: [],
        recentAdminActivity: [],
      },
    });

    render(
      <MemoryRouter>
        <AdminHomePage />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('Command Centre Overview')).toBeInTheDocument();
    });
    expect(screen.getByText('Total Customers')).toBeInTheDocument();
    expect(screen.getByText('Total Registered Agents')).toBeInTheDocument();
    expect(screen.getByText('Total Two-Wheelers')).toBeInTheDocument();
    expect(screen.getByText('Active Agents')).toBeInTheDocument();
    expect(screen.getByText('Available Agents')).toBeInTheDocument();
    expect(screen.getByText('Verified Agents')).toBeInTheDocument();
    expect(screen.getByText('Pending Verification')).toBeInTheDocument();
    expect(screen.getAllByText('Total Bookings').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText("Today's Bookings")).toBeInTheDocument();
    expect(screen.getByText('Pending Bookings')).toBeInTheDocument();
    expect(screen.getByText('Active Deliveries')).toBeInTheDocument();
    expect(screen.getByText('Completed Deliveries')).toBeInTheDocument();
    expect(screen.getByText('Cancelled Bookings')).toBeInTheDocument();
    expect(screen.getByText('Total Revenue')).toBeInTheDocument();
    expect(screen.getByText("Today's Revenue")).toBeInTheDocument();
    expect(screen.getByText('Pending Payments')).toBeInTheDocument();
    expect(screen.getByText('Successful Payments')).toBeInTheDocument();
    expect(screen.getByText('Refund Requests')).toBeInTheDocument();
    expect(screen.getByText('Open Disputes')).toBeInTheDocument();
    expect(screen.getByText('Platform Commission')).toBeInTheDocument();
    expect(screen.getByText('Agent Payouts')).toBeInTheDocument();
    expect(screen.getByText('Revenue Trend (INR)')).toBeInTheDocument();
    expect(screen.getByText('Booking Activity')).toBeInTheDocument();
    expect(screen.getByText('Booking Status Breakdown')).toBeInTheDocument();
    expect(screen.getByText('Agent Availability Summary')).toBeInTheDocument();
    expect(screen.getByText('Recent Operational Activity')).toBeInTheDocument();

    // Date-range selector and Refresh button still call backend API
    fireEvent.change(screen.getByLabelText('Trend window'), { target: { value: '30' } });
    await waitFor(() => {
      expect(adminApi.getDashboardOverview).toHaveBeenLastCalledWith({ days: 30 }, expect.anything());
    });
    fireEvent.click(screen.getByRole('button', { name: /Refresh/i }));
    await waitFor(() => {
      expect(adminApi.getDashboardOverview).toHaveBeenCalledTimes(3);
    });
  });

  it('shows a retryable message when a successful response has no dashboard payload', async () => {
    adminApi.getDashboardOverview.mockResolvedValue({ success: true, data: null });

    render(
      <MemoryRouter>
        <AdminHomePage />
      </MemoryRouter>
    );

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'The dashboard API returned no metrics. Check the Spring Boot response and try again.'
    );
    expect(screen.queryByText('Loading Command Centre metrics…')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Retry/i })).toBeInTheDocument();
  });

  it('does not re-fetch dashboard overview merely because accessToken rotated', async () => {
    const { useAuth } = await import('@/hooks/useAuth');
    const authState = (token) => ({
      accessToken: token,
      role: 'SUPER_ADMIN',
      isAuthenticated: true,
      isAuthConfigured: true,
      loading: false,
      user: { email: 'admin@parcelmithra.in' },
      signOut: vi.fn(),
    });
    useAuth.mockReturnValue(authState('token-v1'));
    adminApi.getDashboardOverview.mockRejectedValue({ response: { status: 401 } });

    const { rerender } = render(
      <MemoryRouter>
        <AdminHomePage />
      </MemoryRouter>
    );

    await waitFor(() => expect(adminApi.getDashboardOverview).toHaveBeenCalledTimes(1));

    useAuth.mockReturnValue(authState('token-v2'));
    rerender(
      <MemoryRouter>
        <AdminHomePage />
      </MemoryRouter>
    );

    await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument());
    expect(adminApi.getDashboardOverview).toHaveBeenCalledTimes(1);
  });

  it('renders User Management table with role/status badges', async () => {
    adminApi.getUsers.mockResolvedValue({
      success: true,
      data: {
        items: [{
          userId: 'u-1',
          fullName: 'Aarav Sharma',
          email: 'aarav@example.com',
          phone: '+919876543210',
          role: 'CUSTOMER',
          accountStatus: 'ACTIVE',
          phoneVerified: true,
          bookingsCount: 4,
          createdAt: '2026-12-20T10:00:00Z',
        }],
        totalPages: 1,
        totalElements: 1,
      },
    });

    render(<MemoryRouter><AdminUsersPage /></MemoryRouter>);
    await waitFor(() => expect(screen.getByText('Aarav Sharma')).toBeInTheDocument());
    expect(screen.getByText('Verified')).toBeInTheDocument();
  });

  it('renders Payments page using canonical payment method enum options', async () => {
    adminApi.getPayments.mockResolvedValue({
      success: true,
      data: { items: [], totalPages: 0, totalElements: 0 },
    });

    render(<MemoryRouter><AdminPaymentsPage /></MemoryRouter>);
    await waitFor(() => expect(screen.getByText('Payments & Transactions')).toBeInTheDocument());
    expect(screen.getByRole('option', { name: 'RAZORPAY_UPI' })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'PARTIALLY_REFUNDED' })).toBeInTheDocument();
  });

  it('renders Pricing, Payouts, Audit Logs, Settings, and Live Tracking safely', async () => {
    adminApi.getPricingRules.mockResolvedValue({ success: true, data: [] });
    adminApi.getPayoutSummary.mockResolvedValue({
      success: true,
      data: {
        totalAgentEarningsInr: 0,
        pendingEarningsInr: 0,
        eligiblePayoutsInr: 0,
        completedPayoutsInr: 0,
        platformCommissionInr: 0,
        realPayoutProviderConfigured: false,
      },
    });
    adminApi.getAgentEarnings.mockResolvedValue({ success: true, data: { items: [], totalPages: 0, totalElements: 0 } });
    adminApi.searchAuditLogs.mockResolvedValue({ success: true, data: { items: [], totalPages: 0, totalElements: 0 } });
    adminApi.getSettings.mockResolvedValue({ success: true, data: [] });
    adminApi.getSystemHealth.mockResolvedValue({
      success: true,
      data: {
        environment: 'dev',
        databaseConnected: false,
        integrations: [{ key: 'razorpay', name: 'Razorpay Payments', configured: false, status: 'NOT_CONFIGURED', note: 'Set keys.' }],
      },
    });
    adminApi.getLiveTracking.mockResolvedValue({ success: true, data: [] });

    const { unmount: u1 } = render(<MemoryRouter><AdminPricingPage /></MemoryRouter>);
    await waitFor(() => expect(screen.getByText('Pricing & Fare Management')).toBeInTheDocument());
    u1();

    const { unmount: u2 } = render(<MemoryRouter><AdminPayoutsPage /></MemoryRouter>);
    await waitFor(() => expect(screen.getByText(/Automated bank transfers are not enabled/i)).toBeInTheDocument());
    u2();

    const { unmount: u3 } = render(<MemoryRouter><AdminAuditLogsPage /></MemoryRouter>);
    await waitFor(() => expect(screen.getByText('Immutable Admin Audit Logs')).toBeInTheDocument());
    u3();

    const { unmount: u4 } = render(<MemoryRouter><AdminSettingsPage /></MemoryRouter>);
    await waitFor(() => expect(screen.getByText('Razorpay Payments')).toBeInTheDocument());
    u4();

    render(<MemoryRouter><AdminLiveTrackingPage /></MemoryRouter>);
    await waitFor(() => expect(screen.getByText('Live Tracking Operations')).toBeInTheDocument());
  });
});
