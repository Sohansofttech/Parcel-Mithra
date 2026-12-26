import { BrowserRouter, Route, Routes } from 'react-router-dom';
import {
  Bell,
  ClipboardList,
  CreditCard,
  DollarSign,
  MapPin,
  PackagePlus,
  ShieldCheck,
  Truck,
  Users,
  Wallet,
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
import { CustomerHomePage } from '@/modules/customer/CustomerHomePage';
import { DriverHomePage } from '@/modules/driver/DriverHomePage';
import { DriverProfilePage } from '@/modules/driver/DriverProfilePage';
import { DriverOnboardingPage } from '@/modules/driver/DriverOnboardingPage';
import { DriverVehiclePage } from '@/modules/driver/DriverVehiclePage';
import { DriverRequestsPage } from '@/modules/driver/DriverRequestsPage';
import { DriverJobDetailPage } from '@/modules/driver/DriverJobDetailPage';
import { DriverActiveTripPage } from '@/modules/driver/DriverActiveTripPage';
import { DriverEarningsPage } from '@/modules/driver/DriverEarningsPage';
import { DriverNotificationsPage } from '@/modules/driver/DriverNotificationsPage';
import { AdminHomePage } from '@/modules/admin/AdminHomePage';
import { ModulePlaceholderPage } from '@/components/feedback/ModulePlaceholderPage';
import { ROLES, ROUTES } from '@/constants/appConstants';

export function AppRouter() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path={ROUTES.HOME} element={<LandingPage />} />
        <Route path={ROUTES.LOGIN} element={<LoginPage />} />
        <Route path={ROUTES.REGISTER} element={<RegisterPage />} />
        <Route path={ROUTES.UNAUTHORIZED} element={<UnauthorizedPage />} />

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
          <Route
            path="book"
            element={
              <ModulePlaceholderPage
                icon={PackagePlus}
                title="Book a Vehicle"
                description="Pickup/drop location selection, vehicle tier choice, and fare estimation."
                plannedEndpoint="POST /api/v1/bookings/estimate"
              />
            }
          />
          <Route
            path="bookings"
            element={
              <ModulePlaceholderPage
                icon={Truck}
                title="My Bookings"
                description="View active, scheduled, and completed freight trips."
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
        </Route>

        {/* Super Admin Portal */}
        <Route
          path={ROUTES.ADMIN}
          element={
            <ProtectedRoute allowedRoles={[ROLES.SUPER_ADMIN]}>
              <AdminLayout />
            </ProtectedRoute>
          }
        >
          <Route index element={<AdminHomePage />} />
          <Route
            path="bookings"
            element={
              <ModulePlaceholderPage
                icon={ClipboardList}
                title="Bookings Oversight"
                description="Monitor active dispatch queues, exceptions, and trip lifecycle events."
                plannedEndpoint="GET /api/v1/admin/bookings"
              />
            }
          />
          <Route
            path="drivers"
            element={
              <ModulePlaceholderPage
                icon={Users}
                title="Drivers & KYC Verification"
                description="Approve driver partner applications and review uploaded compliance files."
                plannedEndpoint="GET /api/v1/admin/drivers"
              />
            }
          />
          <Route
            path="vehicles"
            element={
              <ModulePlaceholderPage
                icon={Truck}
                title="Fleet & Vehicles"
                description="Manage active vehicle classes, tonnage limits, and city eligibility."
                plannedEndpoint="POST /api/v1/vehicles"
              />
            }
          />
          <Route
            path="pricing"
            element={
              <ModulePlaceholderPage
                icon={DollarSign}
                title="Fare Rules"
                description="Configure base fare, per-km slabs, waiting charges, and surge caps."
              />
            }
          />
          <Route
            path="audit"
            element={
              <ModulePlaceholderPage
                icon={ShieldCheck}
                title="Security & Audit"
                description="Inspect role changes, webhook verification logs, and administrative actions."
              />
            }
          />
        </Route>

        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </BrowserRouter>
  );
}
