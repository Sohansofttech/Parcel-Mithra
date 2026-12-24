package com.logistics.platform.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.supabase.jwt")
public class SupabaseJwtProperties {

    private String issuer = "";
    private String jwksUri = "";

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getJwksUri() {
        return jwksUri;
    }

    public void setJwksUri(String jwksUri) {
        this.jwksUri = jwksUri;
    }

    public boolean isConfigured() {
        return jwksUri != null && !jwksUri.isBlank();
    }
}
