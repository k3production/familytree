package com.id.k3.familytree.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI / Swagger configuration defining API metadata and JWT Bearer authentication.
 */
@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI familyTreeOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Family Tree API")
                        .version("v1")
                        .description("Multi-family REST API for managing isolated family trees, persons, "
                                + "global and family-scoped additional fields, photos, familial relationships, "
                                + "multi-generation trees, legacy FamTree imports, and role/module-based access control. "
                                + "Global ADMIN users switch active families via POST /auth/switch-family."))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(
                                BEARER_AUTH_SCHEME,
                                new SecurityScheme()
                                        .name(BEARER_AUTH_SCHEME)
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("Paste the JWT access token obtained from POST /auth/login or POST /auth/switch-family")));
    }
}
