import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import {
  Bell,
  Bike,
  CreditCard,
  MapPin,
  PackagePlus,
} from 'lucide-react';
import { ProtectedRoute } from '@/app/router/ProtectedRoute';
import { CustomerLayout } from '@/layouts/CustomerLayout/CustomerLayout';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { AdminLayout } from '@/layouts/AdminLayout/AdminLayout';
import { LandingPage } from '@/modules/landing/LandingPage';
import { UnauthorizedPage } from '@/modules/landing/UnauthorizedPage';
import { NotFoundPage } from '@/modules/landing/NotFoundPage';
import { LoginPage } from '@/modules/auth/LoginPage';
import { RegisterPage } from '@/modules/auth/RegisterPage';
import { ProfileSettingsPage } from '@/modules/auth/ProfileSettingsPage';
import { CustomerHomePage } from '@/modules/customer/CustomerHomePage';
import { CustomerProfilePage } from '@/modules/customer/CustomerProfilePage';
import { SavedAddressesPage } from '@/modules/customer/SavedAddressesPage';
import { DriverHomePage } from '@/modules/driver/DriverHomePage';
import { DriverProfilePage } from '@/modules/driver/DriverProfilePage';
import { DriverOnboardingPage } from '@/modules/driver/DriverOnboardingPage';
import { DriverVehiclePage } from '@/modules/driver/DriverVehiclePage';
import { DriverRequestsPage } from '@/modules/driver/DriverRequestsPage';
import { DriverJobDetailPage } from '@/modules/driver/DriverJobDetailPage';
import { DriverActiveTripPage } from '@/modules/driver/DriverActiveTripPage';
import { DriverEarningsPage } from '@/modules/driver/DriverEarningsPage';
import { DriverNotificationsPage } from '@/modules/driver/DriverNotificationsPage';
import { DriverSupportPage } from '@/modules/driver/DriverSupportPage';
import { AdminHomePage } from '@/modules/admin/AdminHomePage';
import { AdminCustomersPage } from '@/modules/admin/AdminCustomersPage';
import { AdminDriversPage } from '@/modules/admin/AdminDriversPage';
import { AdminVehiclesPage } from '@/modules/admin/AdminVehiclesPage';
import { AdminBookingsPage } from '@/modules/admin/AdminBookingsPage';
import { AdminKycPage } from '@/modules/admin/AdminKycPage';
import { AdminServiceZonesPage } from '@/modules/admin/AdminServiceZonesPage';
import { AdminVehicleCategoriesPage } from '@/modules/admin/AdminVehicleCategoriesPage';
import { AdminSupportPage } from '@/modules/admin/AdminSupportPage';
import { AdminNotificationsPage } from '@/modules/admin/AdminNotificationsPage';
import { AdminSettingsPage } from '@/modules/admin/AdminSettingsPage';
import { AdminProfilePage } from '@/modules/admin/AdminProfilePage';
import { ModulePlaceholderPage } from '@/components/feedback/ModulePlaceholderPage';
import { IS_DEV_DIRECT_PORTAL_MODE, ROLES, ROUTES } from '@/constants/appConstants';

export function AppRouter() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path={ROUTES.HOME} element={<LandingPage />} />
        {IS_DEV_DIRECT_PORTAL_MODE ? (
          <>
            <Route path="/auth/*" element={<Navigate to={ROUTES.HOME} replace />} />
            <Route path={ROUTES.UNAUTHORIZED} element={<Navigate to={ROUTES.HOME} replace />} />
          </>
        ) : (
          <>
            <Route path={ROUTES.LOGIN} element={<LoginPage />} />
            <Route path={ROUTES.REGISTER} element={<RegisterPage />} />
            <Route path={ROUTES.UNAUTHORIZED} element={<UnauthorizedPage />} />
          </>
        )}

        {/* Customer Portal */}
        <Route
          path={ROUTES.CUSTOMER}
          element={
            <ProtectedRoute allowedRoles={[ROLES.CUSTOMER, ROLES.SUPER_ADMIN]}>
              <CustomerLayout />
            </ProtectedRoute>
          }
        >
          <Route index element={<CustomerHomePage />} />
          <Route path="profile" element={<CustomerProfilePage />} />
          <Route path="addresses" element={<SavedAddressesPage />} />
          <Route path="settings" element={<ProfileSettingsPage portalRole={ROLES.CUSTOMER} />} />
          <Route
            path="book"
            element={
              <ModulePlaceholderPage
                icon={PackagePlus}
                title="Book a Two-Wheeler"
                description="Pickup/drop location selection, motorcycle/scooter/electric bike choice (up to 50 kg), and fare estimation."
                plannedEndpoint="POST /api/v1/bookings/estimate"
              />
            }
          />
          <Route
            path="bookings"
            element={
              <ModulePlaceholderPage
                icon={Bike}
                title="My Bookings"
                description="View active, scheduled, and completed two-wheeler parcel deliveries."
                plannedEndpoint="GET /api/v1/bookings"
              />
            }
          />
          <Route
            path="tracking"
            element={
              <ModulePlaceholderPage
                icon={MapPin}
                title="Live Tracking"
                description="Real-time driver telemetry powered by Supabase Realtime and Google Maps."
                plannedEndpoint="GET /api/v1/bookings/{id}"
              />
            }
          />
          <Route
            path="payments"
            element={
              <ModulePlaceholderPage
                icon={CreditCard}
                title="Payments & Invoices"
                description="Razorpay checkout and server-verified payment receipts."
                plannedEndpoint="POST /api/v1/payments/orders"
              />
            }
          />
          <Route
            path="notifications"
            element={
              <ModulePlaceholderPage
                icon={Bell}
                title="Notifications"
                description="Trip status updates, driver arrival alerts, and billing messages."
              />
            }
          />
        </Route>

        {/* Driver Portal */}
        <Route
          path={ROUTES.DRIVER}
          element={
            <ProtectedRoute allowedRoles={[ROLES.DRIVER, ROLES.SUPER_ADMIN]}>
              <DriverLayout />
            </ProtectedRoute>
          }
        >
          <Route index element={<DriverHomePage />} />
          <Route path="profile" element={<DriverProfilePage />} />
          <Route path="onboarding" element={<DriverOnboardingPage />} />
          <Route path="requests" element={<DriverRequestsPage />} />
          <Route path="requests/:jobId" element={<DriverJobDetailPage />} />
          <Route path="active" element={<DriverActiveTripPage />} />
          <Route path="vehicle" element={<DriverVehiclePage />} />
          <Route path="earnings" element={<DriverEarningsPage />} />
          <Route path="notifications" element={<DriverNotificationsPage />} />
          <Route path="support" element={<DriverSupportPage />} />
        </Route>

        {/* Super Admin Portal (canonical /super-admin/* routes) */}
        <Route
          path={ROUTES.ADMIN}
          element={
            <ProtectedRoute allowedRoles={[ROLES.SUPER_ADMIN]}>
              <AdminLayout />
            </ProtectedRoute>
          }
        >
          <Route index element={<Navigate to="dashboard" replace />} />
          <Route path="dashboard" element={<AdminHomePage />} />
          <Route path="customers" element={<AdminCustomersPage />} />
          <Route path="drivers" element={<AdminDriversPage />} />
          <Route path="vehicles" element={<AdminVehiclesPage />} />
          <Route path="bookings" element={<AdminBookingsPage />} />
          <Route path="kyc" element={<AdminKycPage />} />
          <Route path="service-zones" element={<AdminServiceZonesPage />} />
          <Route path="vehicle-categories" element={<AdminVehicleCategoriesPage />} />
          <Route path="support" element={<AdminSupportPage />} />
          <Route path="notifications" element={<AdminNotificationsPage />} />
          <Route path="settings" element={<AdminSettingsPage />} />
          <Route path="profile" element={<AdminProfilePage />} />
        </Route>

        {/* Legacy /admin redirect preserved for backward compatibility */}
        <Route path="/admin/*" element={<Navigate to={ROUTES.SUPER_ADMIN_DASHBOARD} replace />} />

        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </BrowserRouter>
  );
}
