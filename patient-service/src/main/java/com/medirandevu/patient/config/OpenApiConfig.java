package com.medirandevu.patient.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

/**
 * Relative server URL: Swagger UI sends requests to whichever host served the docs.
 * Opened through api-gateway (localhost:8080/swagger-ui.html) requests go through the gateway,
 * which checks the JWT cookie and adds the X-User-* headers; with the default
 * "http://localhost:8082" they went straight to this service (blocked by CORS, and unauthenticated).
 */
@Configuration
@OpenAPIDefinition(servers = @Server(url = "/"))
public class OpenApiConfig {
}
