package io.github.thiagojosetj.gym.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI flowGymOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("FlowGym API")
                        .version("v1")
                        .description("REST API for FlowGym accounts, synchronization and workout sharing."))
                .servers(List.of(new Server().url("/").description("Default server")))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Short-lived JWT access token issued by /api/v1/auth endpoints.")));
    }
}
