package com.sevennstack.autostay.shared.infrastructure.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("local")
public class OpenApiConfiguration {
    @Bean
    public OpenAPI autoStayOpenApi() {
        return new OpenAPI()
                .info(new Info().title("AutoStay API").version("v1")
                        .description("REST API for the AutoStay hotel management system."))
                .components(new Components().addSecuritySchemes("bearerAuth", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .description("Paste the opaque token returned by login, without the Bearer prefix.")));
    }
}
