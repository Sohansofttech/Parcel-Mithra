package com.logistics.platform;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.driver.config.SupabaseStorageProperties;
import com.logistics.platform.driver.service.StorageSignedUrlService.SignedUploadUrl;
import com.logistics.platform.driver.service.SupabaseStorageSignedUrlService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SupabaseStorageSignedUrlServiceTest {

    private static final String PROJECT_URL = "https://example-project.supabase.co";
    private static final String BUCKET = "driver-documents";
    private static final String OBJECT_PATH = "11111111-1111-1111-1111-111111111111/identityProof-abc.pdf";
    private static final String SIGN_URL = PROJECT_URL + "/storage/v1/object/upload/sign/" + BUCKET + "/" + OBJECT_PATH;

    private static SupabaseStorageProperties configuredProps() {
        SupabaseStorageProperties props = new SupabaseStorageProperties();
        props.setProjectUrl(PROJECT_URL + "/");
        props.setServiceRoleKey("test-service-role-key");
        props.setSignedUrlTtlSeconds(300);
        props.setConnectTimeoutMs(1000);
        props.setReadTimeoutMs(2000);
        return props;
    }

    @Test
    void throwsStorageNotConfiguredWhenCredentialsAreBlank() {
        SupabaseStorageProperties props = new SupabaseStorageProperties();
        props.setProjectUrl("");
        props.setServiceRoleKey("   ");
        SupabaseStorageSignedUrlService service =
                new SupabaseStorageSignedUrlService(RestClient.builder().build(), props);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createSignedUploadUrl(BUCKET, OBJECT_PATH, "application/pdf")
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertEquals("STORAGE_NOT_CONFIGURED", ex.getErrorCode());
    }

    @Test
    void requestsSignedUploadUrlAndResolvesRelativeStoragePath() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SupabaseStorageSignedUrlService service =
                new SupabaseStorageSignedUrlService(builder.build(), configuredProps());

        server.expect(requestTo(SIGN_URL))
                .andExpect(req -> {
                    assertEquals(HttpMethod.POST, req.getMethod());
                    assertEquals("Bearer test-service-role-key", req.getHeaders().getFirst("Authorization"));
                    assertEquals("test-service-role-key", req.getHeaders().getFirst("apikey"));
                    assertEquals("true", req.getHeaders().getFirst("x-upsert"));
                    org.hamcrest.MatcherAssert.assertThat(req.getBody().toString(), containsString("\"expiresIn\":300"));
                })
                .andRespond(withSuccess(
                        "{\"url\":\"/object/upload/sign/driver-documents/" + OBJECT_PATH + "?token=signed-tok\",\"token\":\"signed-tok\"}",
                        MediaType.APPLICATION_JSON
                ));

        SignedUploadUrl result = service.createSignedUploadUrl(BUCKET, OBJECT_PATH, "application/pdf");

        server.verify();
        assertEquals(
                PROJECT_URL + "/storage/v1/object/upload/sign/driver-documents/" + OBJECT_PATH + "?token=signed-tok",
                result.uploadUrl()
        );
        assertEquals("signed-tok", result.token());
        assertEquals(BUCKET, result.bucket());
        assertEquals(OBJECT_PATH, result.path());
        assertEquals(300, result.expiresInSeconds());
    }

    @Test
    void throwsBadGatewayWhenStorageReturnsServerError() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SupabaseStorageSignedUrlService service =
                new SupabaseStorageSignedUrlService(builder.build(), configuredProps());

        server.expect(requestTo(SIGN_URL)).andRespond(withServerError());

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createSignedUploadUrl(BUCKET, OBJECT_PATH, "application/pdf")
        );

        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
        assertEquals("STORAGE_SERVICE_ERROR", ex.getErrorCode());
    }

    @Test
    void throwsGatewayTimeoutOnSocketTimeout() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SupabaseStorageSignedUrlService service =
                new SupabaseStorageSignedUrlService(builder.build(), configuredProps());

        server.expect(requestTo(SIGN_URL)).andRespond(req -> {
            throw new ResourceAccessException("Read timed out", new SocketTimeoutException("Read timed out"));
        });

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createSignedUploadUrl(BUCKET, OBJECT_PATH, "application/pdf")
        );

        assertEquals(HttpStatus.GATEWAY_TIMEOUT, ex.getStatus());
        assertEquals("STORAGE_SERVICE_TIMEOUT", ex.getErrorCode());
    }
}
