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
    public OpenAPI movoraOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("MOVORA Logistics API")
                        .version("v1")
                        .description("Smart Urban Logistics & Transportation Platform REST API (Bengaluru, Karnataka, India). Move Smarter. Deliver Better."))
                .components(new Components()
                        .addSecuritySchemes("bearer-jwt", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Supabase Auth issued JWT access token.")));
    }
}
