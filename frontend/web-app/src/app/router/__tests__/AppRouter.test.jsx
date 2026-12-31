import { render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRouter } from '@/app/router/AppRouter';
import { ROLES, ROUTES } from '@/constants/appConstants';
import { useAuth } from '@/hooks/useAuth';
import { setCustomerPreviewDismissed } from '@/utils/customerPreview';

vi.mock('@/hooks/useAuth', () => ({
  useAuth: vi.fn(),
}));

vi.mock('@/constants/appConstants', async (importOriginal) => {
  const actual = await importOriginal();
  return {
    ...actual,
    IS_DEV_DIRECT_PORTAL_MODE: false,
    LOCAL_ADMIN_DASHBOARD_PREVIEW: false,
    LOCAL_CUSTOMER_DEMO_MODE: true,
  };
});

vi.mock('@/modules/landing/LandingPage', () => ({
  LandingPage: () => <div>Landing Page Mock</div>,
}));

vi.mock('@/modules/auth/LoginPage', () => ({
  LoginPage: () => <div>Mobile OTP Login Page Mock</div>,
}));

vi.mock('@/layouts/CustomerLayout/CustomerLayout', () => ({
  CustomerLayout: () => <div>Customer Layout Mock</div>,
}));

describe('AppRouter LOCAL_CUSTOMER_DEMO_MODE redirect-loop regression', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    setCustomerPreviewDismissed(false);
    useAuth.mockReturnValue({
      loading: false,
      isAuthConfigured: true,
      isAuthenticated: false,
      isCustomerPreview: false,
      role: null,
      user: null,
    });
  });

  afterEach(() => {
    setCustomerPreviewDismissed(false);
    window.history.pushState({}, '', '/');
  });

  it('renders LandingPage at / and allows local preview at /customer without hijacking /auth/login', () => {
    window.history.pushState({}, '', ROUTES.HOME);
    const { unmount } = render(<AppRouter />);
    expect(screen.getByText('Landing Page Mock')).toBeInTheDocument();
    unmount();

    window.history.pushState({}, '', ROUTES.CUSTOMER);
    render(<AppRouter />);
    expect(screen.getByText('Customer Layout Mock')).toBeInTheDocument();
  });

  it('renders LoginPage cleanly instead of looping when customer preview is dismissed', () => {
    setCustomerPreviewDismissed(true);
    window.history.pushState({}, '', ROUTES.CUSTOMER);

    render(<AppRouter />);

    expect(screen.getByText('Mobile OTP Login Page Mock')).toBeInTheDocument();
  });

  it('redirects authenticated DRIVER away from /customer instead of showing local preview', () => {
    useAuth.mockReturnValue({
      loading: false,
      isAuthConfigured: true,
      isAuthenticated: true,
      isCustomerPreview: false,
      role: ROLES.DRIVER,
      user: { roles: [ROLES.DRIVER] },
    });
    window.history.pushState({}, '', ROUTES.CUSTOMER);

    render(<AppRouter />);

    expect(screen.queryByText('Customer Layout Mock')).not.toBeInTheDocument();
  });
});
