package com.logistics.platform.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI parcelMithraOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Parcel Mithra Logistics API")
                        .version("v1")
                        .description("Two-Wheeler Smart Logistics & Delivery Platform REST API (Motorcycles, Scooters & Electric Two-Wheelers — Bengaluru, Karnataka, India). Move Smarter. Deliver Better."))
                .components(new Components()
                        .addSecuritySchemes("bearer-jwt", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Supabase Auth issued JWT access token.")));
    }
}
