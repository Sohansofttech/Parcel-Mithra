package com.logistics.platform.auth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistics.platform.config.AppIntegrationProperties;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SupabaseAuthAdminClientTest {

    private static final UUID USER_ID = UUID.fromString("7a6bb5e1-e8e0-4ad4-9c2d-98161ce0a702");

    @Test
    void sendsNewSupabaseSecretApiKeyOnlyInApikeyHeader() throws Exception {
        AppIntegrationProperties properties = configured("https://project.supabase.co", "sb_secret_test-key");
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(201);
        when(response.body()).thenReturn("{\"id\":\"" + USER_ID + "\"}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        UUID created = new SupabaseAuthAdminClient(properties, new ObjectMapper(), httpClient)
                .createConfirmedPhoneUser("+919876543210", "Demo User");

        assertThat(created).isEqualTo(USER_ID);
        var requestCaptor = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));
        HttpRequest request = requestCaptor.getValue();
        assertThat(request.headers().firstValue("apikey")).contains("sb_secret_test-key");
        assertThat(request.headers().firstValue("Authorization")).isEmpty();
    }

    @Test
    void preservesLegacyServiceRoleBearerCompatibility() throws Exception {
        AppIntegrationProperties properties = configured("https://project.supabase.co", "legacy-test-service-role-jwt");
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(201);
        when(response.body()).thenReturn("{\"id\":\"" + USER_ID + "\"}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        new SupabaseAuthAdminClient(properties, new ObjectMapper(), httpClient)
                .createConfirmedPhoneUser("+919876543210", "Demo User");

        var requestCaptor = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));
        HttpRequest request = requestCaptor.getValue();
        assertThat(request.headers().firstValue("apikey")).contains("legacy-test-service-role-jwt");
        assertThat(request.headers().firstValue("Authorization"))
                .contains("Bearer legacy-test-service-role-jwt");
    }

    private static AppIntegrationProperties configured(String url, String key) {
        AppIntegrationProperties properties = new AppIntegrationProperties();
        properties.getSupabase().setUrl(url);
        properties.getSupabase().setServiceRoleKey(key);
        return properties;
    }
}
