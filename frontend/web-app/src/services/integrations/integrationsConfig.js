/**
 * Public configuration checks for third-party integrations.
 * Secret keys (Razorpay secret, Google Maps server key) MUST remain backend-only.
 */
const runtimeIntegrations = {
  razorpayKeyId: '',
  razorpayConfigured: null,
};

export function hydrateIntegrationsConfig({ razorpayKeyId, razorpayConfigured } = {}) {
  if (typeof razorpayKeyId === 'string' && razorpayKeyId.trim()) {
    runtimeIntegrations.razorpayKeyId = razorpayKeyId.trim();
  }
  if (typeof razorpayConfigured === 'boolean') {
    runtimeIntegrations.razorpayConfigured = razorpayConfigured;
  }
}

export const integrationsConfig = Object.freeze({
  get googleMapsApiKey() {
    return import.meta.env.VITE_GOOGLE_MAPS_API_KEY || '';
  },
  get razorpayKeyId() {
    return runtimeIntegrations.razorpayKeyId || import.meta.env.VITE_RAZORPAY_KEY_ID || '';
  },
  get isGoogleMapsConfigured() {
    return Boolean(this.googleMapsApiKey);
  },
  get isRazorpayConfigured() {
    if (runtimeIntegrations.razorpayConfigured === false && !import.meta.env.VITE_RAZORPAY_KEY_ID) {
      return false;
    }
    return Boolean(this.razorpayKeyId);
  },
});
