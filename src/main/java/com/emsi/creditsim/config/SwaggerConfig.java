package com.emsi.creditsim.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Documentation de l'API (Swagger UI : /swagger-ui.html) avec le bouton "Authorize" pour le jeton JWT. */
@Configuration
public class SwaggerConfig {

    @Bean
    public OpenAPI creditSimOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("CreditSim API")
                        .description("Simulateur de prêt et gestion des demandes de crédit")
                        .version("1.0"))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }
}
