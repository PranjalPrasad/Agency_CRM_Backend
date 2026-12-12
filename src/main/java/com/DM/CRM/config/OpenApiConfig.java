package com.DM.CRM.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger (OpenAPI) page of the API: /swagger-ui.html. It is ON in dev and OFF in prod
 * (springdoc.*.enabled=false in application-prod.properties), so the public server does not show its API map.
 * The "Authorize" button takes the access token from POST /api/auth/login (paste only the token, without the word Bearer).
 */
@Configuration
public class OpenApiConfig {

    private static final String SCHEME = "bearerAuth";

    @Bean
    public OpenAPI crmOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Kunash DM CRM API")
                        .version("1.0")
                        .description("Backend of the Kunash Media CRM. Every answer is { status, data, message } "
                                + "or { status: ERROR, message, code }. Login first, then press Authorize and paste the access token."))
                .addSecurityItem(new SecurityRequirement().addList(SCHEME))
                .components(new Components().addSecuritySchemes(SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")));
    }
}
