package com.logistics.platform.pricing.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.common.exception.ApiException;
import com.logistics.platform.pricing.config.GoogleMapsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.List;

/**
 * Google Maps Routes API v2 implementation of {@link RouteDistanceService}
 * configured for two-wheeler delivery routing.
 */
@Service
public class GoogleMapsRouteDistanceService implements RouteDistanceService {

    private static final Logger log = LoggerFactory.getLogger(GoogleMapsRouteDistanceService.class);
    private static final String FIELD_MASK = "routes.distanceMeters,routes.duration";
    private static final String TRAVEL_MODE_TWO_WHEELER = "TWO_WHEELER";
    private static final BigDecimal METERS_PER_KM = new BigDecimal("1000");

    private final RestClient restClient;
    private final GoogleMapsProperties properties;

    @org.springframework.beans.factory.annotation.Autowired
    public GoogleMapsRouteDistanceService(RestClient.Builder restClientBuilder, GoogleMapsProperties properties) {
        this(buildRestClient(restClientBuilder, properties), properties);
    }

    public GoogleMapsRouteDistanceService(RestClient restClient, GoogleMapsProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    private static RestClient buildRestClient(RestClient.Builder restClientBuilder, GoogleMapsProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Math.max(100, properties.getConnectTimeoutMs()));
        requestFactory.setReadTimeout(Math.max(100, properties.getReadTimeoutMs()));
        return restClientBuilder
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public RouteMetrics calculateRoute(
            double pickupLatitude,
            double pickupLongitude,
            double dropLatitude,
            double dropLongitude
    ) {
        if (!properties.isConfigured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "MAPS_NOT_CONFIGURED",
                    "Google Maps route service is not configured."
            );
        }

        RoutesRequest requestBody = new RoutesRequest(
                new Waypoint(new Location(new LatLng(pickupLatitude, pickupLongitude))),
                new Waypoint(new Location(new LatLng(dropLatitude, dropLongitude))),
                TRAVEL_MODE_TWO_WHEELER
        );

        RoutesResponse response;
        try {
            response = restClient.post()
                    .uri(properties.getRoutesApiUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Goog-Api-Key", properties.getServerApiKey())
                    .header("X-Goog-FieldMask", FIELD_MASK)
                    .body(requestBody)
                    .retrieve()
                    .body(RoutesResponse.class);
        } catch (RestClientResponseException ex) {
            logSanitizedRoutesFailure(ex);
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "ROUTE_SERVICE_ERROR",
                    "Unable to calculate route distance from Google Maps."
            );
        } catch (ResourceAccessException ex) {
            if (isTimeout(ex)) {
                log.warn("Google Maps Routes API request timed out");
                throw new ApiException(
                        HttpStatus.GATEWAY_TIMEOUT,
                        "ROUTE_SERVICE_TIMEOUT",
                        "Route calculation timed out."
                );
            }
            log.warn("Google Maps Routes API network failure: {}", ex.getClass().getSimpleName());
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "ROUTE_SERVICE_ERROR",
                    "Unable to reach Google Maps route service."
            );
        } catch (RestClientException ex) {
            log.warn("Google Maps Routes API client failure: {}", ex.getClass().getSimpleName());
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "ROUTE_SERVICE_ERROR",
                    "Unable to process Google Maps route response."
            );
        }

        return parseResponse(response);
    }

    private RouteMetrics parseResponse(RoutesResponse response) {
        if (response == null || response.routes() == null || response.routes().isEmpty()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "ROUTE_NOT_FOUND",
                    "No valid two-wheeler route found between the specified coordinates."
            );
        }

        RouteEntry route = response.routes().getFirst();
        if (route.distanceMeters() == null || route.distanceMeters() < 0
                || route.duration() == null || route.duration().isBlank()) {
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "ROUTE_SERVICE_ERROR",
                    "Google Maps returned an incomplete route response."
            );
        }

        BigDecimal distanceKm = BigDecimal.valueOf(route.distanceMeters())
                .divide(METERS_PER_KM, 2, RoundingMode.HALF_UP);
        int durationMin = parseDurationMinutes(route.duration());
        return new RouteMetrics(distanceKm, durationMin);
    }

    private static int parseDurationMinutes(String duration) {
        String trimmed = duration.trim();
        if (!trimmed.endsWith("s")) {
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "ROUTE_SERVICE_ERROR",
                    "Google Maps returned an invalid route duration format."
            );
        }
        try {
            double seconds = Double.parseDouble(trimmed.substring(0, trimmed.length() - 1));
            if (seconds < 0 || Double.isNaN(seconds) || Double.isInfinite(seconds)) {
                throw new IllegalArgumentException("Negative or non-finite duration");
            }
            if (seconds == 0.0) {
                return 0;
            }
            return Math.max(1, (int) Math.ceil(seconds / 60.0));
        } catch (NumberFormatException ex) {
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "ROUTE_SERVICE_ERROR",
                    "Google Maps returned an unparseable route duration."
            );
        }
    }

    private static void logSanitizedRoutesFailure(RestClientResponseException ex) {
        String status = "";
        String message = "";
        String body = ex.getResponseBodyAsString();
        if (body != null && !body.isBlank()) {
            try {
                JsonNode err = new ObjectMapper().readTree(body).path("error");
                status = err.path("status").asText("");
                message = err.path("message").asText("");
            } catch (Exception ignored) {
                // Non-JSON error body; keep sanitized fields empty.
            }
        }
        log.warn("Google Maps Routes API returned HTTP {} (status={}, message={})",
                ex.getStatusCode().value(),
                status.isBlank() ? "UNKNOWN" : status,
                message.isBlank() ? "none" : message);
    }

    private static boolean isTimeout(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof SocketTimeoutException || current instanceof HttpTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private record RoutesRequest(Waypoint origin, Waypoint destination, String travelMode) {
    }

    private record Waypoint(Location location) {
    }

    private record Location(LatLng latLng) {
    }

    private record LatLng(double latitude, double longitude) {
    }

    private record RoutesResponse(List<RouteEntry> routes) {
    }

    private record RouteEntry(Long distanceMeters, String duration) {
    }
}
