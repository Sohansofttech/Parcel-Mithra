package com.logistics.platform;

import com.logistics.platform.common.constants.ApiConstants;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Spring Security tests for OTP auth endpoints and Razorpay payment/webhook/refund endpoints.
 */
@SpringBootTest(properties = {
        "app.integrations.recaptcha.secret-key=test-server-secret",
        "app.integrations.recaptcha.site-key=test-public-site-key"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class OtpAndPaymentsSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void publicAuthConfigIsAccessibleWithoutSecrets() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/auth/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.otpLength").value(6))
                .andExpect(jsonPath("$.data.recaptchaEnabled").value(true))
                .andExpect(jsonPath("$.data.recaptchaSiteKey").value("test-public-site-key"))
                .andExpect(jsonPath("$.data.recaptchaSecretKey").doesNotExist());
    }

    @Test
    void paymentEndpointsRequireAuthenticationAndWebhookRejectsBadSignature() throws Exception {
        mockMvc.perform(get(ApiConstants.API_V1_PREFIX + "/payments/my"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/payments/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/payments/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", "invalid_hmac")
                        .content("{\"event\":\"payment.captured\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors[0].code").value("INVALID_WEBHOOK_SIGNATURE"));
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotTriggerRazorpayRefund() throws Exception {
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/payments/admin/" + UUID.randomUUID() + "/razorpay-refund")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amountInr\":50,\"reason\":\"unauthorized test\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "DRIVER")
    void driverCannotCreateCustomerPaymentOrder() throws Exception {
        mockMvc.perform(post(ApiConstants.API_V1_PREFIX + "/payments/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isForbidden());
    }
}
