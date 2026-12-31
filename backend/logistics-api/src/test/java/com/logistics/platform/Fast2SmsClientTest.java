package com.logistics.platform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.auth.service.Fast2SmsClient;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.config.AppIntegrationProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class Fast2SmsClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void stripsSurroundingQuotesAndRejectsInvalidOtpTemplateId() {
        AppIntegrationProperties props = new AppIntegrationProperties();
        AppIntegrationProperties.Fast2Sms cfg = props.getIntegrations().getFast2sms();
        cfg.setApiKey("\"test_api_key_123\"");
        cfg.setOtpTemplateId("\"Two Words Label\"");
        cfg.setBaseUrl("'https://www.fast2sms.com/'");
        cfg.setOtpLength(12);
        cfg.setOtpExpiryMinutes(0);

        assertThat(cfg.getApiKey()).isEqualTo("test_api_key_123");
        assertThat(cfg.getOtpTemplateId()).isEqualTo("Two Words Label");
        assertThat(cfg.getBaseUrl()).isEqualTo("https://www.fast2sms.com");
        assertThat(cfg.getOtpLength()).isEqualTo(10);
        assertThat(cfg.getOtpExpiryMinutes()).isEqualTo(1);
        assertThat(cfg.isApiKeyConfigured()).isTrue();
        assertThat(cfg.hasOtpTemplateId()).isTrue();
        assertThat(cfg.hasValidOtpTemplateId()).isFalse();
        assertThat(cfg.isConfigured()).isFalse();

        cfg.setOtpTemplateId("'AbCd123456'");
        assertThat(cfg.getOtpTemplateId()).isEqualTo("AbCd123456");
        assertThat(cfg.hasValidOtpTemplateId()).isTrue();
        assertThat(cfg.isConfigured()).isTrue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendSmartOtpUsesOfficialPayloadAndRawAuthorizationHeader() throws Exception {
        AppIntegrationProperties props = new AppIntegrationProperties();
        AppIntegrationProperties.Fast2Sms cfg = props.getIntegrations().getFast2sms();
        cfg.setApiKey("\"unit_test_key\"");
        cfg.setOtpTemplateId("\"OTPID12345\"");

        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("{\"return\":true,\"status_code\":200,\"request_id\":\"req_abc123\",\"message\":\"OTP sent successfully\"}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        Fast2SmsClient client = new Fast2SmsClient(props, objectMapper, httpClient);
        Fast2SmsClient.SendResult result = client.sendSmartOtp("9876543210", 6, 10);

        assertThat(result.providerRef()).isEqualTo("req_abc123");

        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(captor.capture(), any(HttpResponse.BodyHandler.class));
        HttpRequest req = captor.getValue();

        assertThat(req.uri().toString()).isEqualTo("https://www.fast2sms.com/dev/otp/send");
        assertThat(req.method()).isEqualTo("POST");
        assertThat(req.headers().firstValue("authorization")).contains("unit_test_key");

        JsonNode body = objectMapper.readTree(readBody(req));
        assertThat(body.get("mobile").asText()).isEqualTo("9876543210");
        assertThat(body.get("otp_id").asText()).isEqualTo("OTPID12345");
        assertThat(body.get("otp_length").asInt()).isEqualTo(6);
        assertThat(body.get("otp_expiry").asInt()).isEqualTo(10);
        assertThat(body.has("numbers")).isFalse();
        assertThat(body.has("otp_template_id")).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void verifySmartOtpUsesMobileAndStringOtpWithoutOtpId() throws Exception {
        AppIntegrationProperties props = new AppIntegrationProperties();
        AppIntegrationProperties.Fast2Sms cfg = props.getIntegrations().getFast2sms();
        cfg.setApiKey("unit_test_key");

        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("{\"return\":true,\"status_code\":200,\"message\":\"OTP verified successfully\"}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        Fast2SmsClient client = new Fast2SmsClient(props, objectMapper, httpClient);
        boolean verified = client.verifySmartOtp("9876543210", "042913");

        assertThat(verified).isTrue();

        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(captor.capture(), any(HttpResponse.BodyHandler.class));
        HttpRequest req = captor.getValue();

        assertThat(req.uri().toString()).isEqualTo("https://www.fast2sms.com/dev/otp/verify");
        assertThat(req.headers().firstValue("authorization")).contains("unit_test_key");

        JsonNode body = objectMapper.readTree(readBody(req));
        assertThat(body.get("mobile").asText()).isEqualTo("9876543210");
        assertThat(body.get("otp").isTextual()).isTrue();
        assertThat(body.get("otp").asText()).isEqualTo("042913");
        assertThat(body.has("numbers")).isFalse();
        assertThat(body.has("otp_id")).isFalse();
        assertThat(body.has("otp_template_id")).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void failsClosedWhenApiKeyOrOtpIdMissingOrInvalidWithoutCallingProvider() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        AppIntegrationProperties props = new AppIntegrationProperties();
        Fast2SmsClient client = new Fast2SmsClient(props, objectMapper, httpClient);

        assertThatThrownBy(() -> client.sendSmartOtp("9876543210", 6, 10))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo("OTP_PROVIDER_NOT_CONFIGURED");

        props.getIntegrations().getFast2sms().setApiKey("unit_test_key");
        assertThatThrownBy(() -> client.sendSmartOtp("9876543210", 6, 10))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo("OTP_TEMPLATE_ID_MISSING");

        props.getIntegrations().getFast2sms().setOtpTemplateId("\"Invalid Label\"");
        assertThatThrownBy(() -> client.sendSmartOtp("9876543210", 6, 10))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo("OTP_TEMPLATE_ID_INVALID");

        verify(httpClient, never()).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void handlesProviderAuthAndFailureResponsesSafely() throws Exception {
        AppIntegrationProperties props = new AppIntegrationProperties();
        AppIntegrationProperties.Fast2Sms cfg = props.getIntegrations().getFast2sms();
        cfg.setApiKey("secret_should_not_leak");
        cfg.setOtpTemplateId("OTPID12345");

        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(401);
        when(response.body()).thenReturn("{\"return\":false,\"message\":\"Invalid authentication secret_should_not_leak\"}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        Fast2SmsClient client = new Fast2SmsClient(props, objectMapper, httpClient);

        assertThatThrownBy(() -> client.sendSmartOtp("9876543210", 6, 10))
                .isInstanceOf(ApiException.class)
                .hasMessageNotContaining("secret_should_not_leak")
                .extracting("errorCode")
                .isEqualTo("OTP_PROVIDER_AUTH_ERROR");

        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("{\"return\":false,\"message\":\"OTP expired\"}");
        assertThat(client.verifySmartOtp("9876543210", "123456")).isFalse();

        assertThatThrownBy(() -> client.sendSmartOtp("9876543210", 6, 10))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo("OTP_SEND_FAILED");
    }

    private static String readBody(HttpRequest request) {
        StringBuilder sb = new StringBuilder();
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<>() {
            @Override
            public void onSubscribe(Flow.Subscription subscription) {
                subscription.request(Long.MAX_VALUE);
            }

            @Override
            public void onNext(ByteBuffer item) {
                byte[] bytes = new byte[item.remaining()];
                item.get(bytes);
                sb.append(new String(bytes, StandardCharsets.UTF_8));
            }

            @Override
            public void onError(Throwable throwable) {
                throw new RuntimeException(throwable);
            }

            @Override
            public void onComplete() {
            }
        });
        return sb.toString();
    }
}
