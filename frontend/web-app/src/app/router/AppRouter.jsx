import { BrowserRouter, Route, Routes } from 'react-router-dom';
import {
  Bell,
  ClipboardList,
  CreditCard,
  DollarSign,
  MapPin,
  Navigation,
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
import { ProfileSettingsPage } from '@/modules/auth/ProfileSettingsPage';
import { CustomerHomePage } from '@/modules/customer/CustomerHomePage';
import { CustomerProfilePage } from '@/modules/customer/CustomerProfilePage';
import { SavedAddressesPage } from '@/modules/customer/SavedAddressesPage';
import { DriverHomePage } from '@/modules/driver/DriverHomePage';
import { DriverProfilePage } from '@/modules/driver/DriverProfilePage';
import { DriverOnboardingPage } from '@/modules/driver/DriverOnboardingPage';
import { VehicleManagementPage } from '@/modules/vehicles/VehicleManagementPage';
import { VehicleDetailsPage } from '@/modules/vehicles/VehicleDetailsPage';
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
          <Route path="profile" element={<CustomerProfilePage />} />
          <Route path="addresses" element={<SavedAddressesPage />} />
          <Route path="settings" element={<ProfileSettingsPage portalRole={ROLES.CUSTOMER} />} />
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
          <Route
            path="vehicle"
            element={
              <VehicleManagementPage
                basePath="/driver/vehicle"
                title="My Vehicle & Compliance"
                subtitle="Manage your registered commercial vehicle, RC, insurance, and compliance status."
              />
            }
          />
          <Route path="vehicle/:id" element={<VehicleDetailsPage backPath="/driver/vehicle" />} />
          <Route path="settings" element={<ProfileSettingsPage portalRole={ROLES.DRIVER} />} />
          <Route
            path="requests"
            element={
              <ModulePlaceholderPage
                icon={ClipboardList}
                title="Trip Requests"
                description="Review and accept nearby Bengaluru goods delivery requests."
              />
            }
          />
          <Route
            path="active"
            element={
              <ModulePlaceholderPage
                icon={Navigation}
                title="Active Trip"
                description="Step-by-step pickup, loading, transit, and drop-off confirmation."
              />
            }
          />
          <Route
            path="earnings"
            element={
              <ModulePlaceholderPage
                icon={Wallet}
                title="Earnings & Payouts"
                description="Immutable trip payout ledger synchronized with driver_earnings."
              />
            }
          />
          <Route
            path="notifications"
            element={
              <ModulePlaceholderPage
                icon={Bell}
                title="Driver Alerts"
                description="Dispatch offers, document verification updates, and payout alerts."
              />
            }
          />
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
            path="vehicles"
            element={
              <VehicleManagementPage
                basePath="/admin/vehicles"
                title="Fleet & Vehicles Management"
                subtitle="Oversee registered fleet vehicles, tonnage tiers, and compliance documents."
              />
            }
          />
          <Route path="vehicles/:id" element={<VehicleDetailsPage backPath="/admin/vehicles" />} />
          <Route path="settings" element={<ProfileSettingsPage portalRole={ROLES.SUPER_ADMIN} />} />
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
