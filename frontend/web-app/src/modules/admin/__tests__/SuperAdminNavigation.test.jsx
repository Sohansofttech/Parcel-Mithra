import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AppProviders } from '@/app/providers/AppProviders';
import { ProtectedRoute } from '@/app/router/ProtectedRoute';
import { AdminLayout } from '@/layouts/AdminLayout/AdminLayout';
import { useAuth } from '@/hooks/useAuth';
import { ROUTES } from '@/constants/appConstants';

vi.mock('@/constants/appConstants', async (importOriginal) => {
  const actual = await importOriginal();
  return {
    ...actual,
    IS_DEV_DIRECT_PORTAL_MODE: false,
    LOCAL_ADMIN_DASHBOARD_PREVIEW: false,
  };
});

vi.mock('@/services/api/adminService', () => ({
  adminApi: {
    getUnreadNotificationCount: vi.fn().mockResolvedValue({ success: true, data: { unreadCount: 0 } }),
    getNotificationsStreamUrl: vi.fn().mockReturnValue(''),
  },
}));

const modules = [
  ['dashboard', 'Dashboard Overview'],
  ['live-tracking', 'Live Tracking'],
  ['users', 'User Management'],
  ['customers', 'Customers'],
  ['drivers', 'Agent Management'],
  ['kyc', 'KYC Verification'],
  ['vehicles', 'Two-Wheelers'],
  ['bookings', 'Bookings'],
  ['pricing', 'Pricing & Fares'],
  ['service-zones', 'Service Zones'],
  ['vehicle-categories', 'Vehicle Categories'],
  ['payments', 'Payments & Refunds'],
  ['payouts', 'Agent Earnings'],
  ['reports', 'Reports & Analytics'],
  ['support', 'Support & Disputes'],
  ['notifications', 'Notifications'],
  ['audit-logs', 'Audit Logs'],
  ['settings', 'System Settings'],
  ['profile', 'Profile & Security'],
];

function CurrentModule({ title }) {
  const { isAuthenticated, role } = useAuth();
  return (
    <div>
      <h1>{title}</h1>
      <p>auth={String(isAuthenticated)} role={role}</p>
    </div>
  );
}

function renderAdminApp(initialPath = '/super-admin/dashboard') {
  return render(
    <AppProviders>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route
            path="/super-admin"
            element={
              <ProtectedRoute allowedRoles={['SUPER_ADMIN']}>
                <AdminLayout />
              </ProtectedRoute>
            }
          >
            {modules.map(([path, title]) => (
              <Route key={path} path={path} element={<CurrentModule title={title} />} />
            ))}
          </Route>
          <Route path="/auth/login" element={<p>Login Page</p>} />
        </Routes>
      </MemoryRouter>
    </AppProviders>
  );
}

function storeAdminSession() {
  localStorage.setItem('parcelMithraOtpSession', JSON.stringify({
    provider: 'mobile_otp',
    access_token: 'navigation-test-access-token',
    refresh_token: 'navigation-test-refresh-token',
    user: { id: 'admin-user', fullName: 'Test Admin', role: 'SUPER_ADMIN', accountStatus: 'ACTIVE' },
  }));
}

describe('Super Admin navigation session persistence', () => {
  afterEach(() => {
    cleanup();
    localStorage.removeItem('parcelMithraOtpSession');
  });

  it('keeps the authenticated role while visiting all 19 sidebar modules', async () => {
    storeAdminSession();
    renderAdminApp();

    await waitFor(() => expect(screen.getByText('auth=true role=SUPER_ADMIN')).toBeInTheDocument());
    for (const [path, title] of modules) {
      const link = screen.getByRole('link', { name: title });
      fireEvent.click(link);
      await waitFor(() => expect(screen.getByRole('heading', { name: title })).toBeInTheDocument());
      expect(screen.getByText('auth=true role=SUPER_ADMIN')).toBeInTheDocument();
      expect(screen.queryByText('Login Page')).not.toBeInTheDocument();
      expect(JSON.parse(localStorage.getItem('parcelMithraOtpSession')).user.role).toBe('SUPER_ADMIN');
    }
  }, 30000);

  it('restores a valid Super Admin session on a direct dashboard reload', async () => {
    storeAdminSession();
    const firstRender = renderAdminApp();
    await waitFor(() => expect(screen.getByText('auth=true role=SUPER_ADMIN')).toBeInTheDocument());
    firstRender.unmount();

    renderAdminApp('/super-admin/settings');
    await waitFor(() => expect(screen.getByRole('heading', { name: 'System Settings' })).toBeInTheDocument());
    expect(screen.getByText('auth=true role=SUPER_ADMIN')).toBeInTheDocument();
    expect(screen.queryByText('Login Page')).not.toBeInTheDocument();
  });
});
