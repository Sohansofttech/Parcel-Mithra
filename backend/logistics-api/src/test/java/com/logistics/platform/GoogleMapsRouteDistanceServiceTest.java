package com.logistics.platform;

import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.pricing.config.GoogleMapsProperties;
import com.logistics.platform.pricing.service.GoogleMapsRouteDistanceService;
import com.logistics.platform.pricing.service.RouteDistanceService.RouteMetrics;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GoogleMapsRouteDistanceServiceTest {

    private static final String ROUTES_URL = "https://routes.googleapis.com/directions/v2:computeRoutes";

    private static GoogleMapsProperties configuredProps() {
        GoogleMapsProperties props = new GoogleMapsProperties();
        props.setServerApiKey("test-maps-key");
        props.setRoutesApiUrl(ROUTES_URL);
        props.setConnectTimeoutMs(1000);
        props.setReadTimeoutMs(2000);
        return props;
    }

    @Test
    void parsesRoutesApiV2DistanceAndDuration() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GoogleMapsRouteDistanceService service = new GoogleMapsRouteDistanceService(builder.build(), configuredProps());

        server.expect(requestTo(ROUTES_URL))
                .andExpect(req -> {
                    assertEquals(HttpMethod.POST, req.getMethod());
                    assertEquals("test-maps-key", req.getHeaders().getFirst("X-Goog-Api-Key"));
                    assertEquals("routes.distanceMeters,routes.duration", req.getHeaders().getFirst("X-Goog-FieldMask"));
                })
                .andExpect(req -> {
                    String body = req.getBody().toString();
                    org.hamcrest.MatcherAssert.assertThat(body, containsString("\"travelMode\":\"TWO_WHEELER\""));
                })
                .andRespond(withSuccess(
                        "{\"routes\":[{\"distanceMeters\":5425,\"duration\":\"901s\"}]}",
                        MediaType.APPLICATION_JSON
                ));

        RouteMetrics metrics = service.calculateRoute(12.9716, 77.5946, 12.9352, 77.6245);

        server.verify();
        assertEquals(new BigDecimal("5.43"), metrics.distanceKm());
        assertEquals(16, metrics.durationMin());
    }

    @Test
    void throwsServiceUnavailableWhenApiKeyMissing() {
        GoogleMapsProperties props = new GoogleMapsProperties();
        props.setServerApiKey("   ");
        GoogleMapsRouteDistanceService service = new GoogleMapsRouteDistanceService(RestClient.builder().build(), props);

        ApiException ex = assertThrows(ApiException.class, () ->
                service.calculateRoute(12.9716, 77.5946, 12.9352, 77.6245));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertEquals("MAPS_NOT_CONFIGURED", ex.getErrorCode());
    }

    @Test
    void throwsBadRequestWhenNoRoutesReturned() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GoogleMapsRouteDistanceService service = new GoogleMapsRouteDistanceService(builder.build(), configuredProps());

        server.expect(requestTo(ROUTES_URL))
                .andRespond(withSuccess("{\"routes\":[]}", MediaType.APPLICATION_JSON));

        ApiException ex = assertThrows(ApiException.class, () ->
                service.calculateRoute(12.9716, 77.5946, 12.9352, 77.6245));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("ROUTE_NOT_FOUND", ex.getErrorCode());
    }

    @Test
    void throwsBadGatewayOnGoogleMapsHttpError() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GoogleMapsRouteDistanceService service = new GoogleMapsRouteDistanceService(builder.build(), configuredProps());

        server.expect(requestTo(ROUTES_URL))
                .andRespond(withServerError());

        ApiException ex = assertThrows(ApiException.class, () ->
                service.calculateRoute(12.9716, 77.5946, 12.9352, 77.6245));

        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
        assertEquals("ROUTE_SERVICE_ERROR", ex.getErrorCode());
    }

    @Test
    void throwsGatewayTimeoutOnSocketTimeout() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GoogleMapsRouteDistanceService service = new GoogleMapsRouteDistanceService(builder.build(), configuredProps());

        server.expect(requestTo(ROUTES_URL))
                .andRespond(req -> {
                    throw new ResourceAccessException("Read timed out", new SocketTimeoutException("Read timed out"));
                });

        ApiException ex = assertThrows(ApiException.class, () ->
                service.calculateRoute(12.9716, 77.5946, 12.9352, 77.6245));

        assertEquals(HttpStatus.GATEWAY_TIMEOUT, ex.getStatus());
        assertEquals("ROUTE_SERVICE_TIMEOUT", ex.getErrorCode());
    }
}
