package com.logistics.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.auth.dto.AuthDtos.SendOtpRequest;
import com.logistics.platform.auth.service.RecaptchaService;
import com.logistics.platform.config.AppIntegrationProperties;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RecaptchaServiceTest {

    private static final String SITE_VERIFY_OK = """
        {"success":true,"score":0.9,"action":"otp_send","hostname":"%s"}""";

    private RecaptchaService service(boolean isProd, String allowedHostnames, String responseHostname) throws Exception {
        return serviceWithResponse(
                isProd, allowedHostnames,
                String.format(SITE_VERIFY_OK, responseHostname), 200
        );
    }

    private RecaptchaService serviceWithResponse(
            boolean isProd, String allowedHostnames, String responseBody, int statusCode
    ) throws Exception {
        AppIntegrationProperties props = new AppIntegrationProperties();
        AppIntegrationProperties.Recaptcha cfg = props.getIntegrations().getRecaptcha();
        cfg.setSecretKey("test_secret");
        cfg.setAllowedHostnames(allowedHostnames);
        cfg.setMinScore(0.5);

        Environment env = mock(Environment.class);
        when(env.acceptsProfiles(Profiles.of("prod"))).thenReturn(isProd);

        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(statusCode);
        when(response.body()).thenReturn(responseBody);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        return new RecaptchaService(props, new ObjectMapper(), env, httpClient);
    }

    @Test
    void acceptsCorrectProductionHostname() throws Exception {
        RecaptchaService.RecaptchaResult result = service(
                true, "parcel-mithra.vercel.app,localhost", "parcel-mithra.vercel.app"
        ).verify("dummy_token", "otp_send", null);

        assertThat(result.verified()).isTrue();
        assertThat(result.action()).isEqualTo("otp_send");
        assertThat(result.score()).isEqualTo(0.9);
    }

    @Test
    void acceptsLocalhostHostnameInDevelopment() throws Exception {
        RecaptchaService.RecaptchaResult result = service(
                false, "parcel-mithra.vercel.app,localhost", "localhost"
        ).verify("dummy_token", "otp_send", null);

        assertThat(result.verified()).isTrue();
    }

    @Test
    void mapsFrontendRequestFieldsAndFormEncodesTheOpaqueResponseTokenExactly() throws Exception {
        SendOtpRequest dto = new ObjectMapper().readValue(
                "{\"phone\":\"9876543210\",\"recaptchaToken\":\"opaque+token/with=chars\",\"recaptchaAction\":\"otp_send\"}",
                SendOtpRequest.class
        );
        assertThat(dto.recaptchaToken()).isEqualTo("opaque+token/with=chars");
        assertThat(dto.recaptchaAction()).isEqualTo("otp_send");

        AppIntegrationProperties props = new AppIntegrationProperties();
        props.getIntegrations().getRecaptcha().setSecretKey("test_secret");
        props.getIntegrations().getRecaptcha().setAllowedHostnames("localhost");
        Environment env = mock(Environment.class);
        when(env.acceptsProfiles(Profiles.of("prod"))).thenReturn(false);
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(String.format(SITE_VERIFY_OK, "localhost"));
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        new RecaptchaService(props, new ObjectMapper(), env, httpClient)
                .verify(dto.recaptchaToken(), "otp_send", null);

        var requestCaptor = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        org.mockito.Mockito.verify(httpClient).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));
        HttpRequest request = requestCaptor.getValue();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.headers().firstValue("Content-Type")).contains("application/x-www-form-urlencoded");
        assertThat(readBody(request)).isEqualTo(
                "secret=test_secret&response=opaque%2Btoken%2Fwith%3Dchars"
        );
    }

    private static String readBody(HttpRequest request) {
        StringBuilder body = new StringBuilder();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<>() {
            @Override
            public void onSubscribe(Flow.Subscription subscription) {
                subscription.request(Long.MAX_VALUE);
            }

            @Override
            public void onNext(ByteBuffer buffer) {
                byte[] bytes = new byte[buffer.remaining()];
                buffer.get(bytes);
                body.append(new String(bytes, StandardCharsets.UTF_8));
            }

            @Override
            public void onError(Throwable throwable) {
                failure.set(throwable);
            }

            @Override
            public void onComplete() {
                // The test publisher emits synchronously.
            }
        });
        if (failure.get() != null) {
            throw new AssertionError("Unable to read test request body", failure.get());
        }
        return body.toString();
    }

    @Test
    void rejectsMissingTokenWhenServerVerificationIsConfigured() throws Exception {
        assertThatThrownBy(() -> service(false, "localhost", "localhost")
                .verify("  ", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_TOKEN_MISSING");
    }

    @Test
    void classifiesInvalidOrExpiredTokenFromGoogleResponse() throws Exception {
        assertThatThrownBy(() -> serviceWithResponse(
                false, "localhost", "{\"success\":false,\"error-codes\":[\"timeout-or-duplicate\"]}", 200
        ).verify("invalid_or_expired_token", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_TOKEN_INVALID");
    }

    @Test
    void classifiesInvalidSecretAsServerConfigurationFailure() throws Exception {
        assertThatThrownBy(() -> serviceWithResponse(
                false, "localhost", "{\"success\":false,\"error-codes\":[\"invalid-input-secret\"]}", 200
        ).verify("dummy_token", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_SECRET_INVALID");
    }

    @Test
    void doesNotLogOrExposeUnknownProviderErrorCodesInApiMapping() throws Exception {
        assertThatThrownBy(() -> serviceWithResponse(
                false, "localhost", "{\"success\":false,\"error-codes\":[\"unexpected-sensitive-value\"]}", 200
        ).verify("dummy_token", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_FAILED");
    }

    @Test
    void rejectsWrongAction() throws Exception {
        assertThatThrownBy(() -> serviceWithResponse(
                false, "localhost", "{\"success\":true,\"score\":0.9,\"action\":\"login\",\"hostname\":\"localhost\"}", 200
        ).verify("dummy_token", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_ACTION_MISMATCH");
    }

    @Test
    void rejectsScoreBelowConfiguredThreshold() throws Exception {
        assertThatThrownBy(() -> serviceWithResponse(
                false, "localhost", "{\"success\":true,\"score\":0.2,\"action\":\"otp_send\",\"hostname\":\"localhost\"}", 200
        ).verify("dummy_token", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_LOW_SCORE");
    }

    @Test
    void rejectsResponseWithoutScore() throws Exception {
        assertThatThrownBy(() -> serviceWithResponse(
                false, "localhost", "{\"success\":true,\"action\":\"otp_send\",\"hostname\":\"localhost\"}", 200
        ).verify("dummy_token", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_SCORE_MISSING");
    }

    @Test
    void reportsSiteVerifyServiceUnavailable() throws Exception {
        assertThatThrownBy(() -> serviceWithResponse(
                false, "localhost", "{}", 503
        ).verify("dummy_token", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_SERVICE_ERROR");
    }

    @Test
    void rejectsUnexpectedHostname() throws Exception {
        assertThatThrownBy(() -> service(
                false, "parcel-mithra.vercel.app,localhost", "evil.com"
        ).verify("dummy_token", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_HOSTNAME_NOT_ALLOWED");
    }

    @Test
    void rejectsMissingHostname() throws Exception {
        assertThatThrownBy(() -> service(
                false, "parcel-mithra.vercel.app,localhost", ""
        ).verify("dummy_token", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_HOSTNAME_MISSING");
    }

    @Test
    void rejectsBlankHostname() throws Exception {
        assertThatThrownBy(() -> service(
                false, "parcel-mithra.vercel.app,localhost", "   "
        ).verify("dummy_token", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_HOSTNAME_MISSING");
    }

    @Test
    void rejectsMissingProductionAllowlistFailsClosed() throws Exception {
        assertThatThrownBy(() -> service(
                true, "", "parcel-mithra.vercel.app"
        ).verify("dummy_token", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_HOSTNAME_ALLOWLIST_NOT_CONFIGURED");
    }

    @Test
    void rejectsLocalhostInProductionEvenIfListed() throws Exception {
        assertThatThrownBy(() -> service(
                true, "parcel-mithra.vercel.app,localhost", "localhost"
        ).verify("dummy_token", "otp_send", null))
                .isInstanceOf(com.logistics.platform.common.exception.ApiException.class)
                .extracting("errorCode")
                .isEqualTo("RECAPTCHA_HOSTNAME_NOT_ALLOWED");
    }

    @Test
    void normalizesHostnameCaseInsensitivelyAndStripsProtocolPort() throws Exception {
        RecaptchaService.RecaptchaResult result = service(
                false, "parcel-mithra.vercel.app", "HTTPS://Parcel-Mithra.Vercel.App:443/"
        ).verify("dummy_token", "otp_send", null);

        assertThat(result.verified()).isTrue();
    }
}
