package ebi.api_gateway.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI/Swagger configuration.
 * All protected endpoints require the BearerAuth JWT token.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "APIShield - API Gateway",
                version = "1.0.0",
                description = "Centralized API Gateway providing secure routing, JWT authentication, " +
                              "rate limiting, and observability for microservices.",
                contact = @Contact(name = "EBI Team")
        ),
        servers = {
                @Server(url = "http://localhost:8080", description = "Local Development"),
        },
        security = @SecurityRequirement(name = "BearerAuth")
)
@SecurityScheme(
        name = "BearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        in = SecuritySchemeIn.HEADER,
        description = "Provide the JWT access token obtained from /api/v1/auth/login"
)
public class OpenApiConfig {
}
