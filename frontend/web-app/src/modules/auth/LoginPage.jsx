import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ArrowLeft, ShieldCheck, Smartphone } from 'lucide-react';
import { BrandMark } from '@/components/common/BrandMark';
import { Button } from '@/components/common/Button';
import { useAuth } from '@/hooks/useAuth';
import { useRecaptcha } from '@/hooks/useRecaptcha';
import { useToast } from '@/components/feedback/ToastProvider';
import {
  extractApiError,
  fetchPublicAuthConfig,
  sendMobileOtp,
} from '@/services/auth/otpAuthService';
import { getPortalRouteForRole, ROUTES } from '@/constants/appConstants';

const PORTAL_GUIDANCE = [
  { id: 'CUSTOMER', label: 'Customer', desc: 'Book deliveries, pay & track live.' },
  { id: 'DRIVER', label: 'Agent / Partner', desc: 'Accept trips, share GPS & deliver.' },
  { id: 'SUPER_ADMIN', label: 'Admin', desc: 'Operations panel (server-verified only).' },
];
const PORTAL_SELECTION_KEY = 'parcelMithraOtpRequestedPortal';

function readRequestedPortal() {
  try {
    const saved = sessionStorage.getItem(PORTAL_SELECTION_KEY);
    return PORTAL_GUIDANCE.some((portal) => portal.id === saved) ? saved : 'CUSTOMER';
  } catch {
    return 'CUSTOMER';
  }
}

function storeRequestedPortal(portal) {
  try {
    sessionStorage.setItem(PORTAL_SELECTION_KEY, portal);
  } catch {
    // The in-memory selection still survives the OTP screen transition.
  }
}

function clearRequestedPortal() {
  try {
    sessionStorage.removeItem(PORTAL_SELECTION_KEY);
  } catch {
    // The authenticated role is also stored in the OTP session.
  }
}

function getRecaptchaApiError(err) {
  const code = err?.response?.data?.errors?.[0]?.code;
  switch (code) {
    case 'RECAPTCHA_HOSTNAME_NOT_ALLOWED':
      return `This website (${window.location.hostname}) is not authorized for the reCAPTCHA key. Add this hostname to the key’s allowed domains.`;
    case 'RECAPTCHA_ACTION_MISMATCH':
      return 'Google rejected the verification action. Refresh the page and try again.';
    case 'RECAPTCHA_SECRET_INVALID':
    case 'RECAPTCHA_NOT_CONFIGURED':
      return 'The server security verification is misconfigured. Please contact support.';
    case 'RECAPTCHA_TOKEN_INVALID':
      return 'Google rejected or expired the security token. Please request a fresh OTP and try again.';
    case 'RECAPTCHA_FAILED':
      return 'Google rejected the security check. Refresh the page and try again; if the problem continues, contact support.';
    case 'RECAPTCHA_LOW_SCORE':
      return 'Google could not verify this request. Please try again shortly.';
    case 'RECAPTCHA_SERVICE_ERROR':
    case 'RECAPTCHA_TIMEOUT':
      return 'Google security verification is temporarily unavailable. Please try again.';
    default:
      return null;
  }
}

export function LoginPage() {
  const { verifyOtpAndSignIn, isAuthenticated, role } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();

  const [portalHint, setPortalHint] = useState(readRequestedPortal);
  const [phone, setPhone] = useState('');
  const [fullName, setFullName] = useState('');
  const [otpDigits, setOtpDigits] = useState(['', '', '', '', '', '']);
  const [step, setStep] = useState('PHONE'); // PHONE | OTP
  const [challengeId, setChallengeId] = useState(null);
  const [maskedPhone, setMaskedPhone] = useState('');
  const [cooldown, setCooldown] = useState(0);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [authConfigLoaded, setAuthConfigLoaded] = useState(false);
  const [authConfigFailed, setAuthConfigFailed] = useState(false);
  const [needsDriverApplyLink, setNeedsDriverApplyLink] = useState(false);
  const [config, setConfig] = useState({
    otpProviderConfigured: true,
    recaptchaEnabled: false,
    recaptchaSiteKey: import.meta.env.VITE_GOOGLE_RECAPTCHA_SITE_KEY || '',
    otpResendCooldownSeconds: 60,
  });

  const redirectFrom = location.state?.from?.pathname;
  const isDriverApplyFlow =
    redirectFrom === ROUTES.DRIVER_APPLY || location.state?.intent === 'driver';

  const otpRefs = useRef([]);
  const recaptcha = useRecaptcha(config.recaptchaSiteKey || import.meta.env.VITE_GOOGLE_RECAPTCHA_SITE_KEY || '');

  useEffect(() => {
    if (isAuthenticated && role) {
      if (redirectFrom === ROUTES.DRIVER_APPLY) {
        navigate(ROUTES.DRIVER_APPLY, { replace: true });
        return;
      }
      if (portalHint === 'DRIVER' && role === 'CUSTOMER') {
        navigate(ROUTES.DRIVER_REGISTER, { replace: true });
        return;
      }
      navigate(getPortalRouteForRole(role), { replace: true });
    }
  }, [isAuthenticated, role, portalHint, navigate, redirectFrom]);

  useEffect(() => {
    fetchPublicAuthConfig()
      .then((cfg) => {
        if (!cfg) {
          throw new Error('Public authentication settings were not returned.');
        }
        const frontendSiteKey = import.meta.env.VITE_GOOGLE_RECAPTCHA_SITE_KEY || '';
        if (cfg.recaptchaSiteKey && frontendSiteKey && cfg.recaptchaSiteKey !== frontendSiteKey) {
          console.warn('[reCAPTCHA] backend-frontend-site-key-mismatch; backend-provided public key selected');
        }
        setConfig((prev) => ({
          ...prev,
          ...cfg,
          recaptchaSiteKey: cfg.recaptchaSiteKey || prev.recaptchaSiteKey,
        }));
      })
      .catch(() => {
        // Without the public config, do not assume the backend accepts unverified OTP requests.
        setAuthConfigFailed(true);
      })
      .finally(() => setAuthConfigLoaded(true));
  }, []);

  useEffect(() => {
    if (cooldown <= 0) return undefined;
    const timer = setInterval(() => setCooldown((c) => Math.max(0, c - 1)), 1000);
    return () => clearInterval(timer);
  }, [cooldown]);

  const cleanPhone = phone.replace(/\D/g, '').slice(0, 10);
  const isValidPhone = /^[6-9][0-9]{9}$/.test(cleanPhone);

  async function handleSendOtp(event) {
    event?.preventDefault?.();
    setError('');
    if (!isValidPhone) {
      setError('Enter a valid 10-digit Indian mobile number starting with 6–9.');
      return;
    }
    if (!authConfigLoaded) {
      setError('Security settings are still loading. Please try again in a moment.');
      return;
    }

    setSubmitting(true);
    let otpRequestStartedAt = null;
    try {
      const recaptchaSiteKey = config.recaptchaSiteKey || import.meta.env.VITE_GOOGLE_RECAPTCHA_SITE_KEY || '';
      if (authConfigFailed && !recaptchaSiteKey) {
        throw new Error('Security settings could not be loaded. Refresh the page and try again.');
      }
      let recaptchaToken = null;
      let tokenGeneratedAt = null;
      if (config.recaptchaEnabled || recaptchaSiteKey) {
        recaptchaToken = await recaptcha.execute('otp_send');
        if (!recaptchaToken) {
          throw new Error('Security verification did not return a token. Refresh and try again.');
        }
        tokenGeneratedAt = performance.now();
      }

      otpRequestStartedAt = performance.now();
      console.info('[reCAPTCHA] otp-request-dispatch', {
        action: 'otp_send',
        tokenPresent: Boolean(recaptchaToken),
        tokenLength: typeof recaptchaToken === 'string' ? recaptchaToken.length : 0,
        tokenToRequestDelayMs: tokenGeneratedAt === null
          ? null
          : Math.round(otpRequestStartedAt - tokenGeneratedAt),
      });
      const data = await sendMobileOtp({
        phone: cleanPhone,
        recaptchaToken,
        recaptchaAction: 'otp_send',
      });
      console.info('[reCAPTCHA] otp-request-completed', {
        durationMs: Math.round(performance.now() - otpRequestStartedAt),
        outcome: 'success',
      });
      setChallengeId(data?.challengeId || null);
      setMaskedPhone(data?.maskedPhone || `******${cleanPhone.slice(-4)}`);
      setCooldown(data?.resendAfterSeconds || config.otpResendCooldownSeconds || 60);
      setOtpDigits(['', '', '', '', '', '']);
      setStep('OTP');
      toast.push('OTP sent to your mobile number.', 'success');
      setTimeout(() => otpRefs.current[0]?.focus(), 100);
    } catch (err) {
      if (otpRequestStartedAt !== null) {
        console.info('[reCAPTCHA] otp-request-completed', {
          durationMs: Math.round(performance.now() - otpRequestStartedAt),
          outcome: 'error',
          httpStatus: Number.isInteger(err?.response?.status) ? err.response.status : null,
          errorCode: typeof err?.response?.data?.errors?.[0]?.code === 'string'
            && /^[A-Z0-9_]{1,64}$/.test(err.response.data.errors[0].code)
            ? err.response.data.errors[0].code
            : 'unavailable',
        });
      }
      setError(
        getRecaptchaApiError(err) ||
        extractApiError(err, 'Unable to send OTP right now.')
      );
    } finally {
      setSubmitting(false);
    }
  }

  function handleOtpChange(index, value) {
    const digits = value.replace(/\D/g, '');
    if (digits.length > 1) {
      const next = [...otpDigits];
      for (let i = 0; i < 6; i += 1) {
        next[i] = digits[i] || '';
      }
      setOtpDigits(next);
      otpRefs.current[Math.min(5, digits.length - 1)]?.focus();
      return;
    }
    const next = [...otpDigits];
    next[index] = digits.slice(-1);
    setOtpDigits(next);
    if (digits && index < 5) {
      otpRefs.current[index + 1]?.focus();
    }
  }

  function handleOtpKeyDown(index, event) {
    if (event.key === 'Backspace' && !otpDigits[index] && index > 0) {
      otpRefs.current[index - 1]?.focus();
    }
  }

  async function handleVerifyOtp(event) {
    event.preventDefault();
    setError('');
    setNeedsDriverApplyLink(false);
    const otp = otpDigits.join('');
    if (!/^[0-9]{6}$/.test(otp)) {
      setError('Enter the complete 6-digit OTP.');
      return;
    }

    setSubmitting(true);
    try {
      const requestedPortal = isDriverApplyFlow && portalHint !== 'SUPER_ADMIN'
        ? 'CUSTOMER'
        : portalHint;

      let signedInUser;
      try {
        signedInUser = await verifyOtpAndSignIn({
          phone: cleanPhone,
          otp,
          challengeId,
          requestedPortal,
          fullName: fullName.trim() || undefined,
        });
      } catch (firstErr) {
        const firstCode = firstErr?.response?.data?.errors?.[0]?.code;
        if (isDriverApplyFlow && requestedPortal === 'CUSTOMER' && firstCode === 'PORTAL_ACCESS_DENIED') {
          signedInUser = await verifyOtpAndSignIn({
            phone: cleanPhone,
            otp,
            challengeId,
            requestedPortal: 'DRIVER',
            fullName: fullName.trim() || undefined,
          });
        } else {
          throw firstErr;
        }
      }

      clearRequestedPortal();
      toast.push(`Signed in as ${signedInUser?.role?.replace('_', ' ')}.`, 'success');
      if (redirectFrom === ROUTES.DRIVER_APPLY) {
        navigate(ROUTES.DRIVER_APPLY, { replace: true });
        return;
      }
      // Always redirect using the server-verified authoritative role — never the portalHint tab!
      if (portalHint === 'DRIVER' && signedInUser?.role === 'CUSTOMER') {
        navigate(ROUTES.DRIVER_REGISTER, { replace: true });
        return;
      }
      const target = getPortalRouteForRole(signedInUser?.role);
      if (redirectFrom && target === ROUTES.SUPER_ADMIN_DASHBOARD && redirectFrom.startsWith('/super-admin')) {
        navigate(redirectFrom, { replace: true });
      } else {
        navigate(target, { replace: true });
      }
    } catch (err) {
      const errCode = err?.response?.data?.errors?.[0]?.code;
      if (portalHint === 'DRIVER' && errCode === 'PORTAL_ACCESS_DENIED') {
        setNeedsDriverApplyLink(true);
      }
      setError(extractApiError(err, 'OTP verification failed. Please check and try again.'));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-gradient-to-br from-slate-50 via-blue-50/40 to-slate-100 p-4 sm:p-6">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-xl sm:p-8">
        <div className="flex items-center justify-between gap-2">
          <Link to={ROUTES.HOME} aria-label="Parcel Mithra home">
            <BrandMark size="md" subtitle="MOBILE OTP SIGN IN" />
          </Link>
          <span className="inline-flex items-center gap-1 rounded-full bg-blue-50 px-2.5 py-1 text-[11px] font-semibold text-blue-700">
            <ShieldCheck className="h-3.5 w-3.5" />
            Protected
          </span>
        </div>

        <h1 className="mt-6 font-display text-2xl font-bold text-[#0B1F4B]">
          {step === 'PHONE' ? 'Sign in with Mobile OTP' : 'Enter Verification Code'}
        </h1>
        <p className="mt-1.5 text-sm text-slate-600">
          {step === 'PHONE'
            ? 'One secure OTP sign-in for Customers, Delivery Agents, and Authorized Admins.'
            : `We sent a 6-digit OTP to +91 ${maskedPhone}.`}
        </p>

        {/* Informational portal tabs — NEVER used for role escalation */}
        {step === 'PHONE' && (
          <div className="mt-5 grid grid-cols-3 gap-1.5 rounded-xl bg-slate-100 p-1">
            {PORTAL_GUIDANCE.map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => {
                  setPortalHint(tab.id);
                  storeRequestedPortal(tab.id);
                }}
                className={`rounded-lg px-2 py-2 text-xs font-semibold transition ${
                  portalHint === tab.id
                    ? 'bg-white text-[#0B1F4B] shadow-sm'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>
        )}

        {step === 'PHONE' && (
          <p className="mt-2 text-xs text-slate-500">
            {PORTAL_GUIDANCE.find((p) => p.id === portalHint)?.desc}{' '}
            Your actual portal access is assigned securely by the server after OTP verification.
          </p>
        )}

        {isDriverApplyFlow && (
          <div className="mt-4 rounded-xl border border-blue-200 bg-blue-50 px-3.5 py-2.5 text-xs text-[#0B1F4B]">
            <strong>Driver Application Sign-In:</strong> Verify your mobile number to continue directly to your Two-Wheeler Driver Application.
          </div>
        )}

        {!config.otpProviderConfigured && (
          <div className="mt-4 rounded-xl border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900">
            <strong>SMS Provider Pending:</strong> Fast2SMS Smart OTP credentials (
            <code className="font-mono">FAST2SMS_API_KEY</code> and{' '}
            <code className="font-mono">FAST2SMS_OTP_TEMPLATE_ID</code>) are not yet configured on the
            server.
          </div>
        )}

        {step === 'PHONE' ? (
          <form onSubmit={handleSendOtp} className="mt-5 space-y-4">
            <div>
              <label htmlFor="otp-phone" className="block text-xs font-semibold text-slate-700">
                Mobile Number
              </label>
              <div className="mt-1.5 flex items-center rounded-xl border border-slate-300 bg-white px-3 py-2.5 focus-within:border-blue-600 focus-within:ring-2 focus-within:ring-blue-600/15">
                <Smartphone className="mr-2 h-4 w-4 text-slate-400" />
                <span className="mr-2 border-r border-slate-200 pr-2 text-sm font-semibold text-slate-700">
                  +91
                </span>
                <input
                  id="otp-phone"
                  type="tel"
                  inputMode="numeric"
                  maxLength={10}
                  autoComplete="tel-national"
                  placeholder="98765 43210"
                  value={cleanPhone}
                  onChange={(e) => setPhone(e.target.value)}
                  className="w-full bg-transparent text-sm font-medium text-slate-900 outline-none placeholder:text-slate-400"
                  required
                />
              </div>
            </div>

            {portalHint === 'CUSTOMER' && (
              <div>
                <label htmlFor="otp-name" className="block text-xs font-semibold text-slate-700">
                  Full Name <span className="font-normal text-slate-400">(optional, for new accounts)</span>
                </label>
                <input
                  id="otp-name"
                  type="text"
                  maxLength={150}
                  placeholder="Your name"
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  className="mt-1.5 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 outline-none focus:border-blue-600 focus:ring-2 focus:ring-blue-600/15"
                />
              </div>
            )}

            {error && (
              <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
                <p>{error}</p>
                {needsDriverApplyLink && (
                  <Link
                    to={`${ROUTES.REGISTER}?intent=driver`}
                    className="mt-1.5 inline-block font-semibold text-blue-700 hover:underline"
                  >
                    New delivery partner? Apply as a Two-Wheeler Driver →
                  </Link>
                )}
              </div>
            )}

            <Button type="submit" className="w-full" disabled={submitting || !isValidPhone || !authConfigLoaded}>
              {submitting ? 'Sending OTP…' : 'Send 6-Digit OTP'}
            </Button>

            {config.recaptchaEnabled && (
              <p className="text-center text-[11px] text-slate-400">
                Protected by Google reCAPTCHA v3.
              </p>
            )}
          </form>
        ) : (
          <form onSubmit={handleVerifyOtp} className="mt-5 space-y-5">
            <div className="flex justify-between gap-2" aria-label="6-digit OTP">
              {otpDigits.map((digit, index) => (
                <input
                  key={index}
                  ref={(el) => {
                    otpRefs.current[index] = el;
                  }}
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  value={digit}
                  onChange={(e) => handleOtpChange(index, e.target.value)}
                  onKeyDown={(e) => handleOtpKeyDown(index, e)}
                  className="h-12 w-11 rounded-xl border border-slate-300 text-center font-display text-lg font-bold text-[#0B1F4B] outline-none focus:border-blue-600 focus:ring-2 focus:ring-blue-600/20 sm:h-14 sm:w-12"
                  aria-label={`OTP digit ${index + 1}`}
                />
              ))}
            </div>

            {error && (
              <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
                <p>{error}</p>
                {needsDriverApplyLink && (
                  <Link
                    to={`${ROUTES.REGISTER}?intent=driver`}
                    className="mt-1.5 inline-block font-semibold text-blue-700 hover:underline"
                  >
                    New delivery partner? Apply as a Two-Wheeler Driver →
                  </Link>
                )}
              </div>
            )}

            <Button type="submit" className="w-full" disabled={submitting}>
              {submitting ? 'Verifying…' : 'Verify & Continue'}
            </Button>

            <div className="flex items-center justify-between text-xs">
              <button
                type="button"
                onClick={() => {
                  setStep('PHONE');
                  setError('');
                }}
                className="inline-flex items-center gap-1 font-medium text-slate-600 hover:text-slate-900"
              >
                <ArrowLeft className="h-3.5 w-3.5" />
                Change number
              </button>
              <button
                type="button"
                disabled={cooldown > 0 || submitting}
                onClick={handleSendOtp}
                className="font-semibold text-blue-700 disabled:text-slate-400"
              >
                {cooldown > 0 ? `Resend OTP in ${cooldown}s` : 'Resend OTP'}
              </button>
            </div>
          </form>
        )}

        <div className="mt-6 border-t border-slate-100 pt-4 text-center text-xs text-slate-500">
          Back to{' '}
          <Link to={ROUTES.HOME} className="font-semibold text-blue-700 hover:underline">
            Parcel Mithra homepage
          </Link>
        </div>
      </div>
    </div>
  );
}
