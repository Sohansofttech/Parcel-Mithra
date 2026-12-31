import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ProtectedRoute } from '@/app/router/ProtectedRoute';
import { ROLES, ROUTES } from '@/constants/appConstants';
import { useAuth } from '@/hooks/useAuth';

vi.mock('@/hooks/useAuth', () => ({
  useAuth: vi.fn(),
}));

vi.mock('@/constants/appConstants', async (importOriginal) => {
  const actual = await importOriginal();
  return {
    ...actual,
    IS_DEV_DIRECT_PORTAL_MODE: false,
    LOCAL_ADMIN_DASHBOARD_PREVIEW: false,
    LOCAL_CUSTOMER_DEMO_MODE: false,
  };
});

function renderProtectedDriverRoute(authState) {
  useAuth.mockReturnValue(authState);

  return render(
    <MemoryRouter initialEntries={[ROUTES.DRIVER]}>
      <Routes>
        <Route path={ROUTES.LOGIN} element={<div>Login Page</div>} />
        <Route
          path={ROUTES.UNAUTHORIZED}
          element={<div>Unauthorized Page</div>}
        />
        <Route
          path={ROUTES.DRIVER}
          element={
            <ProtectedRoute allowedRoles={[ROLES.DRIVER, ROLES.SUPER_ADMIN]}>
              <div>Driver Portal Protected Content</div>
            </ProtectedRoute>
          }
        />
      </Routes>
    </MemoryRouter>
  );
}

describe('ProtectedRoute for Driver Portal', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('shows LoadingState while auth session is loading', () => {
    renderProtectedDriverRoute({
      loading: true,
      isAuthConfigured: true,
      isAuthenticated: false,
      role: null,
    });

    expect(screen.getByText(/Verifying session/i)).toBeInTheDocument();
  });

  it('redirects unauthenticated users to /auth/login when auth is configured', () => {
    renderProtectedDriverRoute({
      loading: false,
      isAuthConfigured: true,
      isAuthenticated: false,
      role: null,
    });

    expect(screen.getByText('Login Page')).toBeInTheDocument();
    expect(
      screen.queryByText('Driver Portal Protected Content')
    ).not.toBeInTheDocument();
  });

  it('redirects CUSTOMER users to /unauthorized when accessing /driver', () => {
    renderProtectedDriverRoute({
      loading: false,
      isAuthConfigured: true,
      isAuthenticated: true,
      role: ROLES.CUSTOMER,
    });

    expect(screen.getByText('Unauthorized Page')).toBeInTheDocument();
    expect(
      screen.queryByText('Driver Portal Protected Content')
    ).not.toBeInTheDocument();
  });

  it('renders driver portal children for DRIVER role', () => {
    renderProtectedDriverRoute({
      loading: false,
      isAuthConfigured: true,
      isAuthenticated: true,
      role: ROLES.DRIVER,
    });

    expect(
      screen.getByText('Driver Portal Protected Content')
    ).toBeInTheDocument();
  });

  it('renders driver portal children when multi-role user includes DRIVER', () => {
    renderProtectedDriverRoute({
      loading: false,
      isAuthConfigured: true,
      isAuthenticated: true,
      role: ROLES.CUSTOMER,
      user: { roles: [ROLES.CUSTOMER, ROLES.DRIVER] },
    });

    expect(
      screen.getByText('Driver Portal Protected Content')
    ).toBeInTheDocument();
  });

  it('renders driver portal children for SUPER_ADMIN role', () => {
    renderProtectedDriverRoute({
      loading: false,
      isAuthConfigured: true,
      isAuthenticated: true,
      role: ROLES.SUPER_ADMIN,
    });

    expect(
      screen.getByText('Driver Portal Protected Content')
    ).toBeInTheDocument();
  });
});
