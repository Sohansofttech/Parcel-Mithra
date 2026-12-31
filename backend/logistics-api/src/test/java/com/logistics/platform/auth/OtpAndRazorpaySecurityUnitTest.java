package com.logistics.platform.auth;

import com.logistics.platform.auth.util.CryptoUtils;
import com.logistics.platform.auth.util.PhoneNumberUtils;
import com.logistics.platform.common.constants.RoleName;
import com.logistics.platform.config.AppIntegrationProperties;
import com.logistics.platform.auth.service.OtpTokenService;
import com.logistics.platform.payment.service.RazorpayClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for OTP phone normalization, admin phone allowlist, HS256 JWT minting/verification,
 * Razorpay TEST-mode guardrails, HMAC payment signature verification, and webhook verification.
 */
class OtpAndRazorpaySecurityUnitTest {

    @Test
    void normalizesIndianMobileNumbersAndMasksInLogs() {
        assertThat(PhoneNumberUtils.normalizeToTenDigits("+91 98765-43210")).isEqualTo("9876543210");
        assertThat(PhoneNumberUtils.normalizeToTenDigits("+91 88841 76048")).isEqualTo("8884176048");
        assertThat(PhoneNumberUtils.normalizeToTenDigits("8884176048")).isEqualTo("8884176048");
        assertThat(PhoneNumberUtils.normalizeToTenDigits("09876543210")).isEqualTo("9876543210");
        assertThat(PhoneNumberUtils.toE164("9876543210")).isEqualTo("+919876543210");
        assertThat(PhoneNumberUtils.maskPhone("9876543210")).isEqualTo("******3210");
    }

    @Test
    void saltedOtpHashingAndAdminAllowlistWorkSafely() {
        String salt = CryptoUtils.generateSaltHex(16);
        String h1 = CryptoUtils.hashOtp("482913", salt, "server-pepper-value");
        String h2 = CryptoUtils.hashOtp("482913", salt, "server-pepper-value");
        String wrong = CryptoUtils.hashOtp("000000", salt, "server-pepper-value");
        assertThat(CryptoUtils.constantTimeEquals(h1, h2)).isTrue();
        assertThat(CryptoUtils.constantTimeEquals(h1, wrong)).isFalse();

        AppIntegrationProperties props = new AppIntegrationProperties();
        props.getAuth().setAdminAllowedPhoneNumbers("+91 9000000001, 9000000002, invalid");
        Set<String> allow = props.getAuth().getNormalizedAdminPhoneAllowlist();
        assertThat(allow).containsExactlyInAnyOrder("9000000001", "9000000002");

        props.getAuth().setAdminAllowedPhoneNumbers("+91 8884176048");
        assertThat(props.getAuth().getNormalizedAdminPhoneAllowlist()).containsExactly("8884176048");
    }

    @Test
    void otpTokenServiceSignsAndVerifiesShortLivedHs256Jwt() {
        AppIntegrationProperties props = new AppIntegrationProperties();
        props.getAuth().setJwtSecret("this-is-a-strong-unit-test-secret-at-least-32-bytes!");
        props.getAuth().setJwtIssuer("parcel-mithra-api");
        props.getAuth().setAccessTokenTtlSeconds(900);

        OtpTokenService service = new OtpTokenService(props);
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        OtpTokenService.IssuedToken issued = service.issueAccessToken(userId, "+919876543210", RoleName.CUSTOMER, sessionId);
        Jwt decoded = service.buildDecoder().decode(issued.accessToken());
        assertThat(decoded.getSubject()).isEqualTo(userId.toString());
        assertThat(decoded.getClaimAsString("iss")).isEqualTo("parcel-mithra-api");
        assertThat(decoded.getClaimAsString("sid")).isEqualTo(sessionId.toString());
        assertThat(decoded.getClaimAsString("user_role")).isEqualTo("CUSTOMER");
    }

    @Test
    void razorpayVerifiesHmacSignaturesAndBlocksLiveKeysInTestMode() {
        AppIntegrationProperties props = new AppIntegrationProperties();
        props.getIntegrations().getRazorpay().setKeyId("rzp_test_placeholder");
        props.getIntegrations().getRazorpay().setKeySecret("test_secret_123");
        props.getIntegrations().getRazorpay().setWebhookSecret("whsec_test_456");
        props.getIntegrations().getRazorpay().setMode("test");

        RazorpayClient client = new RazorpayClient(props, new ObjectMapper());
        String sig = CryptoUtils.hmacSha256Hex("order_1|pay_1", "test_secret_123");
        assertThat(client.verifyPaymentSignature("order_1", "pay_1", sig)).isTrue();
        assertThat(client.verifyPaymentSignature("order_1", "pay_1", "tampered")).isFalse();

        String body = "{\"event\":\"payment.captured\"}";
        String whSig = CryptoUtils.hmacSha256Hex(body, "whsec_test_456");
        assertThat(client.verifyWebhookSignature(body, whSig)).isTrue();
        assertThat(client.verifyWebhookSignature(body, "bad")).isFalse();

        props.getIntegrations().getRazorpay().setKeyId("rzp_live_forbidden");
        assertThatThrownBy(client::getPublicKeyId)
                .hasMessageContaining("Live Razorpay keys are blocked");
    }
}
