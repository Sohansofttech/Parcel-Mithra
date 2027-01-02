package com.logistics.platform.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import jakarta.annotation.PostConstruct;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@ConfigurationProperties(prefix = "app")
public class AppIntegrationProperties {

    private static final Logger log = LoggerFactory.getLogger(AppIntegrationProperties.class);

    private final Auth auth = new Auth();
    private final Supabase supabase = new Supabase();
    private final Integrations integrations = new Integrations();

    public Auth getAuth() {
        return auth;
    }

    public Supabase getSupabase() {
        return supabase;
    }

    public Integrations getIntegrations() {
        return integrations;
    }

    @PostConstruct
    void logSupabaseConfigurationPresence() {
        log.info("Supabase configuration presence: SUPABASE_URL={}, SUPABASE_SERVICE_ROLE_KEY={}",
                supabase.getUrl() != null && !supabase.getUrl().isBlank(),
                supabase.getServiceRoleKey() != null && !supabase.getServiceRoleKey().isBlank());
    }

    public static class Auth {
        private String jwtSecret = "";
        private String jwtIssuer = "parcel-mithra-api";
        private long accessTokenTtlSeconds = 900;
        private long refreshTokenTtlSeconds = 604800;
        private String otpHashPepper = "";
        private int otpLength = 6;
        private int otpExpiryMinutes = 10;
        private int otpResendCooldownSeconds = 60;
        private int otpMaxAttempts = 5;
        private int otpMaxPerPhonePerHour = 5;
        private int otpMaxPerIpPerHour = 20;
        private String adminAllowedPhoneNumbers = "";
        private boolean devTestSharedPortalsEnabled;
        private String devTestSharedPortalPhone = "";

        public String getJwtSecret() {
            return jwtSecret;
        }

        public void setJwtSecret(String jwtSecret) {
            this.jwtSecret = normalizeConfigValue(jwtSecret);
        }

        public String getJwtIssuer() {
            return jwtIssuer;
        }

        public void setJwtIssuer(String jwtIssuer) {
            String normalized = normalizeConfigValue(jwtIssuer);
            this.jwtIssuer = !normalized.isBlank() ? normalized : "parcel-mithra-api";
        }

        public long getAccessTokenTtlSeconds() {
            return accessTokenTtlSeconds;
        }

        public void setAccessTokenTtlSeconds(long accessTokenTtlSeconds) {
            this.accessTokenTtlSeconds = accessTokenTtlSeconds;
        }

        public long getRefreshTokenTtlSeconds() {
            return refreshTokenTtlSeconds;
        }

        public void setRefreshTokenTtlSeconds(long refreshTokenTtlSeconds) {
            this.refreshTokenTtlSeconds = refreshTokenTtlSeconds;
        }

        public String getOtpHashPepper() {
            return otpHashPepper;
        }

        public void setOtpHashPepper(String otpHashPepper) {
            this.otpHashPepper = otpHashPepper != null ? otpHashPepper : "";
        }

        public int getOtpLength() {
            return otpLength;
        }

        public void setOtpLength(int otpLength) {
            this.otpLength = Math.max(4, Math.min(10, otpLength));
        }

        public int getOtpExpiryMinutes() {
            return otpExpiryMinutes;
        }

        public void setOtpExpiryMinutes(int otpExpiryMinutes) {
            this.otpExpiryMinutes = Math.max(1, Math.min(10080, otpExpiryMinutes));
        }

        public int getOtpResendCooldownSeconds() {
            return otpResendCooldownSeconds;
        }

        public void setOtpResendCooldownSeconds(int otpResendCooldownSeconds) {
            this.otpResendCooldownSeconds = otpResendCooldownSeconds;
        }

        public int getOtpMaxAttempts() {
            return otpMaxAttempts;
        }

        public void setOtpMaxAttempts(int otpMaxAttempts) {
            this.otpMaxAttempts = otpMaxAttempts;
        }

        public int getOtpMaxPerPhonePerHour() {
            return otpMaxPerPhonePerHour;
        }

        public void setOtpMaxPerPhonePerHour(int otpMaxPerPhonePerHour) {
            this.otpMaxPerPhonePerHour = otpMaxPerPhonePerHour;
        }

        public int getOtpMaxPerIpPerHour() {
            return otpMaxPerIpPerHour;
        }

        public void setOtpMaxPerIpPerHour(int otpMaxPerIpPerHour) {
            this.otpMaxPerIpPerHour = otpMaxPerIpPerHour;
        }

        public String getAdminAllowedPhoneNumbers() {
            return adminAllowedPhoneNumbers;
        }

        public void setAdminAllowedPhoneNumbers(String adminAllowedPhoneNumbers) {
            this.adminAllowedPhoneNumbers = adminAllowedPhoneNumbers != null ? adminAllowedPhoneNumbers : "";
        }

        public boolean isDevTestSharedPortalsEnabled() {
            return devTestSharedPortalsEnabled;
        }

        public void setDevTestSharedPortalsEnabled(boolean devTestSharedPortalsEnabled) {
            this.devTestSharedPortalsEnabled = devTestSharedPortalsEnabled;
        }

        public String getDevTestSharedPortalPhone() {
            return devTestSharedPortalPhone;
        }

        public void setDevTestSharedPortalPhone(String devTestSharedPortalPhone) {
            this.devTestSharedPortalPhone = devTestSharedPortalPhone != null ? devTestSharedPortalPhone.trim() : "";
        }

        public Set<String> getNormalizedAdminPhoneAllowlist() {
            if (adminAllowedPhoneNumbers == null || adminAllowedPhoneNumbers.isBlank()) {
                return Set.of();
            }
            return Arrays.stream(adminAllowedPhoneNumbers.split(","))
                    .map(s -> s.replaceAll("\\D", ""))
                    .map(d -> d.length() == 12 && d.startsWith("91") ? d.substring(2) : d)
                    .filter(d -> d.matches("^[6-9][0-9]{9}$"))
                    .collect(Collectors.toUnmodifiableSet());
        }

        public boolean isJwtSecretConfigured() {
            return jwtSecret != null && jwtSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length >= 32;
        }
    }

    public static class Supabase {
        private String url = "";
        private String serviceRoleKey = "";

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url != null ? url.trim().replaceAll("/+$", "") : "";
        }

        public String getServiceRoleKey() {
            return serviceRoleKey;
        }

        public void setServiceRoleKey(String serviceRoleKey) {
            this.serviceRoleKey = serviceRoleKey != null ? serviceRoleKey.trim() : "";
        }

        public boolean isAdminApiConfigured() {
            return !url.isBlank() && !serviceRoleKey.isBlank();
        }
    }

    public static class Integrations {
        private final Fast2Sms fast2sms = new Fast2Sms();
        private final Recaptcha recaptcha = new Recaptcha();
        private final GoogleMaps googleMaps = new GoogleMaps();
        private final Razorpay razorpay = new Razorpay();
        private final WebPush webPush = new WebPush();

        public Fast2Sms getFast2sms() {
            return fast2sms;
        }

        public Recaptcha getRecaptcha() {
            return recaptcha;
        }

        public GoogleMaps getGoogleMaps() {
            return googleMaps;
        }

        public Razorpay getRazorpay() {
            return razorpay;
        }

        public WebPush getWebPush() {
            return webPush;
        }
    }

    /**
     * Trims whitespace and strips matching surrounding quotes because Spring Boot's
     * {@code .properties} loader for {@code .env} files keeps literal quotes.
     */
    private static String normalizeConfigValue(String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() >= 2) {
            char first = trimmed.charAt(0);
            char last = trimmed.charAt(trimmed.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return trimmed.substring(1, trimmed.length() - 1).trim();
            }
        }
        return trimmed;
    }

    private static boolean looksLikePlaceholder(String value) {
        if (value == null || value.isBlank()) {
            return true;
        }
        String lower = value.toLowerCase();
        return lower.startsWith("your_")
                || lower.startsWith("replace_")
                || lower.contains("changeme")
                || lower.equals("placeholder")
                || lower.startsWith("<");
    }

    public static class Fast2Sms {
        private String apiKey = "";
        private String otpTemplateId = "";
        private String baseUrl = "https://www.fast2sms.com";
        private String senderId = "";
        private int otpLength = 6;
        private int otpExpiryMinutes = 10;
        private int timeoutSeconds = 10;

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = normalizeConfigValue(apiKey);
        }

        public String getOtpTemplateId() {
            return otpTemplateId;
        }

        public void setOtpTemplateId(String otpTemplateId) {
            this.otpTemplateId = normalizeConfigValue(otpTemplateId);
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            String normalized = normalizeConfigValue(baseUrl);
            this.baseUrl = !normalized.isBlank()
                    ? normalized.replaceAll("/+$", "")
                    : "https://www.fast2sms.com";
        }

        public String getSenderId() {
            return senderId;
        }

        public void setSenderId(String senderId) {
            this.senderId = normalizeConfigValue(senderId);
        }

        public int getOtpLength() {
            return otpLength;
        }

        public void setOtpLength(int otpLength) {
            this.otpLength = Math.max(4, Math.min(10, otpLength));
        }

        public int getOtpExpiryMinutes() {
            return otpExpiryMinutes;
        }

        public void setOtpExpiryMinutes(int otpExpiryMinutes) {
            this.otpExpiryMinutes = Math.max(1, Math.min(10080, otpExpiryMinutes));
        }

        public int getTimeoutSeconds() {
            return timeoutSeconds;
        }

        public void setTimeoutSeconds(int timeoutSeconds) {
            this.timeoutSeconds = Math.max(3, Math.min(30, timeoutSeconds));
        }

        public boolean isApiKeyConfigured() {
            return !apiKey.isBlank() && !looksLikePlaceholder(apiKey);
        }

        public boolean hasOtpTemplateId() {
            return !otpTemplateId.isBlank() && !looksLikePlaceholder(otpTemplateId);
        }

        /**
         * Official Fast2SMS Smart OTP {@code otp_id} values are single unique ID tokens
         * without whitespace (e.g. a 10-character alphanumeric template ID).
         */
        public boolean hasValidOtpTemplateId() {
            return hasOtpTemplateId() && otpTemplateId.matches("^[A-Za-z0-9_-]{4,64}$");
        }

        public boolean isConfigured() {
            return isApiKeyConfigured() && hasValidOtpTemplateId();
        }
    }

    public static class Recaptcha {
        private String siteKey = "";
        private String secretKey = "";
        private double minScore = 0.5;
        private String verifyUrl = "https://www.google.com/recaptcha/api/siteverify";
        private Set<String> allowedHostnames = Set.of();

        public String getSiteKey() {
            return siteKey;
        }

        public void setSiteKey(String siteKey) {
            this.siteKey = normalizeConfigValue(siteKey);
        }

        public String getSecretKey() {
            return secretKey;
        }

        public void setSecretKey(String secretKey) {
            this.secretKey = normalizeConfigValue(secretKey);
        }

        public double getMinScore() {
            return minScore;
        }

        public void setMinScore(double minScore) {
            this.minScore = Math.max(0.0, Math.min(1.0, minScore));
        }

        public String getVerifyUrl() {
            return verifyUrl;
        }

        public void setVerifyUrl(String verifyUrl) {
            this.verifyUrl = verifyUrl != null && !verifyUrl.isBlank()
                    ? verifyUrl.trim()
                    : "https://www.google.com/recaptcha/api/siteverify";
        }

        public boolean isServerConfigured() {
            return !secretKey.isBlank();
        }

        public Set<String> getAllowedHostnames() {
            return allowedHostnames;
        }

        public void setAllowedHostnames(String allowedHostnames) {
            this.allowedHostnames = normalizeHostnames(allowedHostnames);
        }

        public boolean isAllowedHostnamesConfigured() {
            return !allowedHostnames.isEmpty();
        }

        public boolean isAllowedHostname(String hostname) {
            String normalized = normalizeHostname(hostname);
            return !normalized.isBlank() && allowedHostnames.contains(normalized);
        }

        /**
         * Normalizes a hostname for safe comparison: case-insensitive, no protocol,
         * path, query, fragment, or port. Frontend-supplied hostnames are never trusted
         * raw; they are normalized before being compared against the server allowlist.
         */
        public static String normalizeHostname(String value) {
            if (value == null) {
                return "";
            }
            String v = value.trim().toLowerCase(Locale.ROOT);
            if (v.startsWith("http://")) {
                v = v.substring(7);
            } else if (v.startsWith("https://")) {
                v = v.substring(8);
            }
            int pathIdx = v.indexOf('/');
            if (pathIdx >= 0) {
                v = v.substring(0, pathIdx);
            }
            int queryIdx = v.indexOf('?');
            if (queryIdx >= 0) {
                v = v.substring(0, queryIdx);
            }
            int fragmentIdx = v.indexOf('#');
            if (fragmentIdx >= 0) {
                v = v.substring(0, fragmentIdx);
            }
            int portIdx = v.lastIndexOf(':');
            if (portIdx >= 0) {
                String afterPort = v.substring(portIdx + 1);
                if (afterPort.chars().allMatch(Character::isDigit)) {
                    v = v.substring(0, portIdx);
                }
            }
            return v.trim();
        }

        private static Set<String> normalizeHostnames(String value) {
            if (value == null || value.isBlank()) {
                return Set.of();
            }
            return Arrays.stream(value.split(","))
                    .map(String::trim)
                    .map(s -> normalizeHostname(s))
                    .filter(s -> !s.isBlank())
                    .collect(Collectors.toUnmodifiableSet());
        }
    }

    public static class GoogleMaps {
        private String serverApiKey = "";
        private String routesApiUrl = "https://routes.googleapis.com/directions/v2:computeRoutes";
        private String geocodeApiUrl = "https://maps.googleapis.com/maps/api/geocode/json";
        private double etaMinDistanceDeltaMeters = 50.0;
        private long etaMinRefreshSeconds = 30;

        public String getServerApiKey() {
            return serverApiKey;
        }

        public void setServerApiKey(String serverApiKey) {
            this.serverApiKey = normalizeConfigValue(serverApiKey);
        }

        public String getRoutesApiUrl() {
            return routesApiUrl;
        }

        public void setRoutesApiUrl(String routesApiUrl) {
            this.routesApiUrl = routesApiUrl;
        }

        public String getGeocodeApiUrl() {
            return geocodeApiUrl;
        }

        public void setGeocodeApiUrl(String geocodeApiUrl) {
            this.geocodeApiUrl = geocodeApiUrl;
        }

        public double getEtaMinDistanceDeltaMeters() {
            return etaMinDistanceDeltaMeters;
        }

        public void setEtaMinDistanceDeltaMeters(double etaMinDistanceDeltaMeters) {
            this.etaMinDistanceDeltaMeters = etaMinDistanceDeltaMeters;
        }

        public long getEtaMinRefreshSeconds() {
            return etaMinRefreshSeconds;
        }

        public void setEtaMinRefreshSeconds(long etaMinRefreshSeconds) {
            this.etaMinRefreshSeconds = etaMinRefreshSeconds;
        }

        public boolean isConfigured() {
            return !serverApiKey.isBlank();
        }
    }

    public static class Razorpay {
        private String keyId = "";
        private String keySecret = "";
        private String webhookSecret = "";
        private String mode = "test";
        private boolean liveApproved = false;
        private String apiBaseUrl = "https://api.razorpay.com";

        public String getKeyId() {
            return keyId;
        }

        public void setKeyId(String keyId) {
            this.keyId = normalizeConfigValue(keyId);
        }

        public String getKeySecret() {
            return keySecret;
        }

        public void setKeySecret(String keySecret) {
            this.keySecret = normalizeConfigValue(keySecret);
        }

        public String getWebhookSecret() {
            return webhookSecret;
        }

        public void setWebhookSecret(String webhookSecret) {
            this.webhookSecret = normalizeConfigValue(webhookSecret);
        }

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode != null && !mode.isBlank() ? mode.trim().toLowerCase() : "test";
        }

        public boolean isLiveApproved() {
            return liveApproved;
        }

        public void setLiveApproved(boolean liveApproved) {
            this.liveApproved = liveApproved;
        }

        public String getApiBaseUrl() {
            return apiBaseUrl;
        }

        public void setApiBaseUrl(String apiBaseUrl) {
            this.apiBaseUrl = apiBaseUrl != null && !apiBaseUrl.isBlank()
                    ? apiBaseUrl.trim().replaceAll("/+$", "")
                    : "https://api.razorpay.com";
        }

        public boolean isConfigured() {
            return !keyId.isBlank() && !keySecret.isBlank();
        }

        public boolean isTestKeyAllowed() {
            if ("test".equalsIgnoreCase(mode)) {
                return !keyId.startsWith("rzp_live_");
            }
            return liveApproved;
        }
    }

    public static class WebPush {
        private String vapidPublicKey = "";
        private String vapidPrivateKey = "";
        private String vapidSubject = "mailto:support@parcelmithra.in";

        public String getVapidPublicKey() {
            return vapidPublicKey;
        }

        public void setVapidPublicKey(String vapidPublicKey) {
            this.vapidPublicKey = normalizeConfigValue(vapidPublicKey);
        }

        public String getVapidPrivateKey() {
            return vapidPrivateKey;
        }

        public void setVapidPrivateKey(String vapidPrivateKey) {
            this.vapidPrivateKey = normalizeConfigValue(vapidPrivateKey);
        }

        public String getVapidSubject() {
            return vapidSubject;
        }

        public void setVapidSubject(String vapidSubject) {
            String normalized = normalizeConfigValue(vapidSubject);
            this.vapidSubject = normalized.isBlank() ? "mailto:support@parcelmithra.in" : normalized;
        }

        public boolean isConfigured() {
            return !vapidPublicKey.isBlank() && !vapidPrivateKey.isBlank();
        }
    }
}
