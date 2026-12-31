/**
 * Public configuration checks for third-party integrations.
 * Secret keys (Razorpay secret, Google Maps server key) MUST remain backend-only.
 */
export const integrationsConfig = Object.freeze({
  googleMapsApiKey: import.meta.env.VITE_GOOGLE_MAPS_API_KEY || '',
  razorpayKeyId: import.meta.env.VITE_RAZORPAY_KEY_ID || '',
  get isGoogleMapsConfigured() {
    return Boolean(this.googleMapsApiKey);
  },
  get isRazorpayConfigured() {
    return Boolean(this.razorpayKeyId);
  },
});
