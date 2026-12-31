import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { ProtectedRoute } from '@/app/router/ProtectedRoute';
import { CustomerLayout } from '@/layouts/CustomerLayout/CustomerLayout';
import { DriverLayout } from '@/layouts/DriverLayout/DriverLayout';
import { AdminLayout } from '@/layouts/AdminLayout/AdminLayout';
import { LandingPage } from '@/modules/landing/LandingPage';
import { UnauthorizedPage } from '@/modules/landing/UnauthorizedPage';
import { NotFoundPage } from '@/modules/landing/NotFoundPage';
import { LoginPage } from '@/modules/auth/LoginPage';
import { RegisterPage } from '@/modules/auth/RegisterPage';
import { AuthCallbackPage } from '@/modules/auth/AuthCallbackPage';
import { ProfileSettingsPage } from '@/modules/auth/ProfileSettingsPage';
import { CustomerHomePage } from '@/modules/customer/CustomerHomePage';
import { CustomerBookPage } from '@/modules/customer/CustomerBookPage';
import { CustomerBookingsPage } from '@/modules/customer/CustomerBookingsPage';
import { CustomerNotificationsPage } from '@/modules/customer/CustomerNotificationsPage';
import { CustomerPaymentsPage } from '@/modules/customer/CustomerPaymentsPage';
import { CustomerTrackingPage } from '@/modules/customer/CustomerTrackingPage';
import { CustomerSupportPage } from '@/modules/customer/CustomerSupportPage';
import { CustomerProfilePage } from '@/modules/customer/CustomerProfilePage';
import { SavedAddressesPage } from '@/modules/customer/SavedAddressesPage';
import { DriverHomePage } from '@/modules/driver/DriverHomePage';
import { DriverApplyPage } from '@/modules/driver/DriverApplyPage';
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
import { AdminUsersPage } from '@/modules/admin/AdminUsersPage';
import { AdminCustomersPage } from '@/modules/admin/AdminCustomersPage';
import { AdminDriversPage } from '@/modules/admin/AdminDriversPage';
import { AdminLiveTrackingPage } from '@/modules/admin/AdminLiveTrackingPage';
import { AdminVehiclesPage } from '@/modules/admin/AdminVehiclesPage';
import { AdminBookingsPage } from '@/modules/admin/AdminBookingsPage';
import { AdminPaymentsPage } from '@/modules/admin/AdminPaymentsPage';
import { AdminPricingPage } from '@/modules/admin/AdminPricingPage';
import { AdminPayoutsPage } from '@/modules/admin/AdminPayoutsPage';
import { AdminKycPage } from '@/modules/admin/AdminKycPage';
import { AdminServiceZonesPage } from '@/modules/admin/AdminServiceZonesPage';
import { AdminVehicleCategoriesPage } from '@/modules/admin/AdminVehicleCategoriesPage';
import { AdminSupportPage } from '@/modules/admin/AdminSupportPage';
import { AdminNotificationsPage } from '@/modules/admin/AdminNotificationsPage';
import { AdminReportsPage } from '@/modules/admin/AdminReportsPage';
import { AdminAuditLogsPage } from '@/modules/admin/AdminAuditLogsPage';
import { AdminSettingsPage } from '@/modules/admin/AdminSettingsPage';
import { AdminProfilePage } from '@/modules/admin/AdminProfilePage';
import { ModulePlaceholderPage } from '@/components/feedback/ModulePlaceholderPage';
import {
  IS_DEV_DIRECT_PORTAL_MODE,
  LOCAL_CUSTOMER_DEMO_MODE,
  ROLES,
  ROUTES,
} from '@/constants/appConstants';

export function AppRouter() {
  return (
    <BrowserRouter>
      <Routes>
        <Route
          path={ROUTES.HOME}
          element={
            LOCAL_CUSTOMER_DEMO_MODE ? (
              <Navigate to={ROUTES.CUSTOMER} replace />
            ) : (
              <LandingPage />
            )
          }
        />
        <Route
          path={ROUTES.LOGIN}
          element={
            LOCAL_CUSTOMER_DEMO_MODE ? (
              <Navigate to={ROUTES.CUSTOMER} replace />
            ) : (
              <LoginPage />
            )
          }
        />
        <Route
          path={ROUTES.REGISTER}
          element={
            LOCAL_CUSTOMER_DEMO_MODE ? (
              <Navigate to={ROUTES.CUSTOMER} replace />
            ) : (
              <RegisterPage />
            )
          }
        />
        <Route
          path={ROUTES.AUTH_CALLBACK}
          element={
            LOCAL_CUSTOMER_DEMO_MODE ? (
              <Navigate to={ROUTES.CUSTOMER} replace />
            ) : (
              <AuthCallbackPage />
            )
          }
        />
        {IS_DEV_DIRECT_PORTAL_MODE ? (
          <Route path={ROUTES.UNAUTHORIZED} element={<Navigate to={ROUTES.HOME} replace />} />
        ) : (
          <Route path={ROUTES.UNAUTHORIZED} element={<UnauthorizedPage />} />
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
          <Route path="book" element={<CustomerBookPage />} />
          <Route path="bookings" element={<CustomerBookingsPage />} />
          <Route path="tracking" element={<CustomerTrackingPage />} />
          <Route path="payments" element={<CustomerPaymentsPage />} />
          <Route path="notifications" element={<CustomerNotificationsPage />} />
          <Route path="addresses" element={<SavedAddressesPage />} />
          <Route path="profile" element={<CustomerProfilePage />} />
          <Route path="support" element={<CustomerSupportPage />} />
          <Route path="settings" element={<ProfileSettingsPage portalRole={ROLES.CUSTOMER} />} />
        </Route>

        {/* Driver Self-Onboarding Entry */}
        <Route path={ROUTES.DRIVER_APPLY} element={<DriverApplyPage />} />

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
          <Route path="users" element={<AdminUsersPage />} />
          <Route path="customers" element={<AdminCustomersPage />} />
          <Route path="drivers" element={<AdminDriversPage />} />
          <Route path="live-tracking" element={<AdminLiveTrackingPage />} />
          <Route path="vehicles" element={<AdminVehiclesPage />} />
          <Route path="bookings" element={<AdminBookingsPage />} />
          <Route path="payments" element={<AdminPaymentsPage />} />
          <Route path="pricing" element={<AdminPricingPage />} />
          <Route path="payouts" element={<AdminPayoutsPage />} />
          <Route path="kyc" element={<AdminKycPage />} />
          <Route path="service-zones" element={<AdminServiceZonesPage />} />
          <Route path="vehicle-categories" element={<AdminVehicleCategoriesPage />} />
          <Route path="support" element={<AdminSupportPage />} />
          <Route path="notifications" element={<AdminNotificationsPage />} />
          <Route path="reports" element={<AdminReportsPage />} />
          <Route path="audit-logs" element={<AdminAuditLogsPage />} />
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
