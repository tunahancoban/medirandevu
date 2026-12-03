package com.medirandevu.doctor_service.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

/**
 * Relative server URL: Swagger UI sends requests to whichever host served the docs.
 * Opened through api-gateway (localhost:8080/swagger-ui.html) requests go through the gateway;
 * opened directly on this service they go to this service.
 */
@Configuration
@OpenAPIDefinition(servers = @Server(url = "/"))
public class OpenApiConfig {
}
