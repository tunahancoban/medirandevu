package com.medirandevu.gateway.config;

import com.medirandevu.gateway.security.UserHeaders;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import java.net.URI;

import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.setPath;
import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;
import static org.springframework.web.servlet.function.RequestPredicates.path;

/**
 * Maps public URL prefixes to downstream services. Paths are forwarded unchanged,
 * so {@code /api/doctors/1} on the gateway becomes {@code /api/doctors/1} on doctor-service.
 */
@Configuration
public class RouteConfig {

    @Bean
    public RouterFunction<ServerResponse> authServiceRoute(ServiceUrisProperties services) {
        return route("auth-service")
                .route(path("/api/auth/**"), http())
                .before(uri(services.auth()))
                .before(UserHeaders.relay())
                .onError(ResourceAccessException.class, (e, req) -> serviceUnavailable("auth-service"))
                .build();
    }

    @Bean
    public RouterFunction<ServerResponse> doctorServiceRoute(ServiceUrisProperties services) {
        return route("doctor-service")
                .route(path("/api/doctors/**").or(path("/api/departments/**")), http())
                .before(uri(services.doctor()))
                .before(UserHeaders.relay())
                .onError(ResourceAccessException.class, (e, req) -> serviceUnavailable("doctor-service"))
                .build();
    }

    @Bean
    public RouterFunction<ServerResponse> appointmentServiceRoute(ServiceUrisProperties services) {
        return route("appointment-service")
                .route(path("/api/appointments/**"), http())
                .before(uri(services.appointment()))
                .before(UserHeaders.relay())
                .onError(ResourceAccessException.class, (e, req) -> serviceUnavailable("appointment-service"))
                .build();
    }

    @Bean
    public RouterFunction<ServerResponse> patientServiceRoute(ServiceUrisProperties services) {
        return route("patient-service")
                .route(path("/api/patients/**"), http())
                .before(uri(services.patient()))
                .before(UserHeaders.relay())
                .onError(ResourceAccessException.class, (e, req) -> serviceUnavailable("patient-service"))
                .build();
    }

    /**
     * OpenAPI documents of the services, for the gateway's Swagger UI:
     * /api-docs/auth -> auth-service /v3/api-docs, /api-docs/doctor -> doctor-service /v3/api-docs,
     * /api-docs/appointment -> appointment-service /v3/api-docs,
     * /api-docs/patient -> patient-service /v3/api-docs.
     */
    @Bean
    public RouterFunction<ServerResponse> apiDocsRoutes(ServiceUrisProperties services) {
        return route("auth-service-api-docs")
                .route(path("/api-docs/auth"), http())
                .before(uri(services.auth()))
                .before(setPath("/v3/api-docs"))
                .onError(ResourceAccessException.class, (e, req) -> serviceUnavailable("auth-service"))
                .build()
                .and(route("doctor-service-api-docs")
                        .route(path("/api-docs/doctor"), http())
                        .before(uri(services.doctor()))
                        .before(setPath("/v3/api-docs"))
                        .onError(ResourceAccessException.class, (e, req) -> serviceUnavailable("doctor-service"))
                        .build())
                .and(route("appointment-service-api-docs")
                        .route(path("/api-docs/appointment"), http())
                        .before(uri(services.appointment()))
                        .before(setPath("/v3/api-docs"))
                        .onError(ResourceAccessException.class, (e, req) -> serviceUnavailable("appointment-service"))
                        .build())
                .and(route("patient-service-api-docs")
                        .route(path("/api-docs/patient"), http())
                        .before(uri(services.patient()))
                        .before(setPath("/v3/api-docs"))
                        .onError(ResourceAccessException.class, (e, req) -> serviceUnavailable("patient-service"))
                        .build());
    }

    // Downstream is down or unreachable: answer 503 instead of a generic 500.
    private static ServerResponse serviceUnavailable(String service) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, service + " is not reachable");
        problem.setType(URI.create("about:blank"));
        return ServerResponse.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem);
    }
}
