/**
 * Public configuration checks for planned third-party integrations.
 * Actual payment verification and server-side distance validation MUST happen in Spring Boot.
 */
export const integrationsConfig = Object.freeze({
  googleMapsApiKey: import.meta.env.VITE_GOOGLE_MAPS_API_KEY || '',
  get isGoogleMapsConfigured() {
    return Boolean(this.googleMapsApiKey);
  },
});
