import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Bell, BellOff, CheckCircle2, KeyRound, LogOut, ShieldCheck, Smartphone, UserCog } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { useAuth } from '@/hooks/useAuth';
import { ROUTES } from '@/constants/appConstants';
import {
  getNotificationPermission,
  isWebPushSupported,
  webPushService,
} from '@/services/customer/webPushService';

export function ProfileSettingsPage({ portalRole = 'CUSTOMER' }) {
  const { session, user, role, isAuthenticated, isAuthConfigured, signOut } = useAuth();
  const navigate = useNavigate();

  const [emailAlerts, setEmailAlerts] = useState(true);
  const [smsAlerts, setSmsAlerts] = useState(true);
  const [dispatchAlerts, setDispatchAlerts] = useState(true);
  const [savedNotice, setSavedNotice] = useState('');
  const [signingOut, setSigningOut] = useState(false);
  const [pushSupported] = useState(() => isWebPushSupported());
  const [pushPermission, setPushPermission] = useState(() => getNotificationPermission());
  const [pushStatus, setPushStatus] = useState({ configured: false, subscribed: false, pushEnabled: true });
  const [pushBusy, setPushBusy] = useState(false);
  const [pushNotice, setPushNotice] = useState('');
  const [pushError, setPushError] = useState('');

  const activeRole = role || portalRole;

  useEffect(() => {
    if (!isAuthenticated) return;
    webPushService
      .getStatus()
      .then((res) => {
        if (res) setPushStatus(res);
      })
      .catch(() => {
        // Non-blocking status check
      });
  }, [isAuthenticated]);

  const handleEnablePush = async () => {
    setPushBusy(true);
    setPushError('');
    setPushNotice('');
    try {
      const res = await webPushService.enablePushNotifications();
      setPushPermission(res.permission || getNotificationPermission());
      if (res.subscribed) {
        setPushStatus(res.status || { configured: true, subscribed: true, pushEnabled: true });
        setPushNotice('Native push notifications enabled for this device.');
      } else {
        setPushError(res.reason || 'Unable to enable push notifications.');
      }
    } catch (err) {
      setPushError(err?.response?.data?.message || err.message || 'Failed to register push subscription.');
    } finally {
      setPushBusy(false);
    }
  };

  const handleDisablePush = async () => {
    setPushBusy(true);
    setPushError('');
    setPushNotice('');
    try {
      const next = await webPushService.disablePushNotifications();
      setPushStatus(next || { configured: pushStatus.configured, subscribed: false, pushEnabled: false });
      setPushNotice('Push notifications disabled on this device.');
    } catch (err) {
      setPushError(err?.response?.data?.message || err.message || 'Failed to unsubscribe from push notifications.');
    } finally {
      setPushBusy(false);
    }
  };

  const handleSavePreferences = (event) => {
    event.preventDefault();
    setSavedNotice('Notification preferences saved locally.');
    setTimeout(() => setSavedNotice(''), 3000);
  };

  const handleSignOut = async () => {
    setSigningOut(true);
    try {
      await signOut();
      navigate(ROUTES.LOGIN, { replace: true });
    } finally {
      setSigningOut(false);
    }
  };

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div>
        <h2 className="font-display text-xl font-bold text-slate-900">Profile &amp; Account Settings</h2>
        <p className="mt-1 text-sm text-slate-500">
          Manage your identity session, security readiness, and portal notification preferences.
        </p>
      </div>

      {/* Identity & Session Card */}
      <section className="rounded-xl border border-slate-200 bg-white p-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="flex items-center gap-3.5">
            <div className="inline-flex h-12 w-12 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
              <UserCog className="h-6 w-6" />
            </div>
            <div>
              <h3 className="font-display text-base font-bold text-slate-900">
                {user?.fullName || 'Foundation Preview Session'}
              </h3>
              <p className="text-sm text-slate-500">
                {user?.email || user?.phone || (isAuthenticated ? 'Active Mobile OTP Session' : 'Signed out')}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <StatusBadge tone="info">{activeRole}</StatusBadge>
            <StatusBadge tone={isAuthenticated ? 'success' : 'warning'}>
              {isAuthenticated ? 'Authenticated' : isAuthConfigured ? 'Signed Out' : 'Auth Not Configured'}
            </StatusBadge>
          </div>
        </div>

        <div className="mt-5 grid gap-4 border-t border-slate-100 pt-5 sm:grid-cols-2">
          <div className="rounded-lg bg-slate-50 p-3.5">
            <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
              <KeyRound className="h-3.5 w-3.5" />
              JWT / Auth Provider
            </div>
            <p className="mt-1 text-sm font-medium text-slate-800">
              {session?.provider === 'mobile_otp'
                ? 'Mobile OTP JWT (Spring Boot)'
                : isAuthConfigured
                  ? 'Supabase Auth (Configured)'
                  : 'Supabase Auth (Pending VITE_SUPABASE_*)'}
            </p>
          </div>

          <div className="rounded-lg bg-slate-50 p-3.5">
            <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
              <ShieldCheck className="h-3.5 w-3.5" />
              Backend Role Enforcement
            </div>
            <p className="mt-1 text-sm font-medium text-slate-800">
              Spring Security OAuth2 Resource Server ({activeRole})
            </p>
          </div>
        </div>
      </section>

      {/* Web Push & PWA Device Notifications */}
      <section className="rounded-xl border border-slate-200 bg-white p-6">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <Smartphone className="h-5 w-5 text-brand-600" />
            <div>
              <h3 className="font-display text-base font-bold text-slate-900">
                Mobile &amp; Browser Push Notifications
              </h3>
              <p className="text-xs text-slate-500">
                Receive instant Parcel Mithra delivery alerts on Android, iOS (installed PWA), and desktop.
              </p>
            </div>
          </div>
          <StatusBadge
            tone={
              pushStatus.subscribed && pushPermission === 'granted'
                ? 'success'
                : pushPermission === 'denied' || !pushSupported
                  ? 'warning'
                  : 'info'
            }
          >
            {!pushSupported
              ? 'Unsupported'
              : pushPermission === 'denied'
                ? 'Permission Denied'
                : pushStatus.subscribed
                  ? 'Subscribed'
                  : 'Not Enabled'}
          </StatusBadge>
        </div>

        <div className="mt-4 flex flex-wrap items-center gap-3">
          {!pushStatus.subscribed ? (
            <Button
              type="button"
              size="sm"
              onClick={handleEnablePush}
              disabled={pushBusy || !isAuthenticated}
            >
              <Bell className="h-4 w-4" />
              {pushBusy ? 'Enabling…' : 'Enable Notifications'}
            </Button>
          ) : (
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleDisablePush}
              disabled={pushBusy}
            >
              <BellOff className="h-4 w-4" />
              {pushBusy ? 'Updating…' : 'Disable Push Notifications'}
            </Button>
          )}
          <span className="text-xs text-slate-500">
            On iOS Safari 16.4+, tap Share → Add to Home Screen first to receive Web Push alerts.
          </span>
        </div>

        {pushNotice && (
          <div role="status" className="mt-3 flex items-center gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2 text-xs text-emerald-800">
            <CheckCircle2 className="h-4 w-4 text-emerald-600" />
            {pushNotice}
          </div>
        )}
        {pushError && (
          <div role="alert" className="mt-3 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2 text-xs text-rose-800">
            {pushError}
          </div>
        )}
      </section>

      {/* Notification Preferences */}
      <form onSubmit={handleSavePreferences} className="rounded-xl border border-slate-200 bg-white p-6">
        <div className="flex items-center gap-2.5">
          <Bell className="h-5 w-5 text-brand-600" />
          <h3 className="font-display text-base font-bold text-slate-900">Notification Preferences</h3>
        </div>
        <p className="mt-1 text-xs text-slate-500">
          Choose how Parcel Mithra sends trip, KYC, and compliance alerts.
        </p>

        <div className="mt-5 space-y-3">
          {[
            {
              id: 'pref-email',
              label: 'Email updates & invoices',
              desc: 'Receive booking receipts, KYC status emails, and compliance reminders.',
              checked: emailAlerts,
              onChange: setEmailAlerts,
            },
            {
              id: 'pref-sms',
              label: 'SMS / OTP alerts',
              desc: 'Critical pickup/drop OTPs and driver arrival alerts.',
              checked: smsAlerts,
              onChange: setSmsAlerts,
            },
            {
              id: 'pref-dispatch',
              label: 'In-app real-time alerts',
              desc: 'Live status notifications inside your portal.',
              checked: dispatchAlerts,
              onChange: setDispatchAlerts,
            },
          ].map((item) => (
            <label
              key={item.id}
              htmlFor={item.id}
              className="flex cursor-pointer items-start justify-between gap-4 rounded-lg border border-slate-200 p-3.5 hover:bg-slate-50"
            >
              <div>
                <p className="text-sm font-medium text-slate-900">{item.label}</p>
                <p className="text-xs text-slate-500">{item.desc}</p>
              </div>
              <input
                id={item.id}
                type="checkbox"
                checked={item.checked}
                onChange={(e) => item.onChange(e.target.checked)}
                className="mt-1 h-4 w-4 rounded border-slate-300 text-brand-600 focus:ring-brand-500"
              />
            </label>
          ))}
        </div>

        {savedNotice && (
          <div className="mt-4 flex items-center gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-xs text-emerald-800">
            <CheckCircle2 className="h-4 w-4 text-emerald-600" />
            {savedNotice}
          </div>
        )}

        <div className="mt-5 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-4">
          <Button type="submit" size="sm">
            Save Preferences
          </Button>

          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={handleSignOut}
            disabled={signingOut}
            className="border-rose-200 text-rose-700 hover:bg-rose-50"
          >
            <LogOut className="h-4 w-4" />
            {signingOut ? 'Signing out…' : 'Sign Out'}
          </Button>
        </div>
      </form>
    </div>
  );
}
