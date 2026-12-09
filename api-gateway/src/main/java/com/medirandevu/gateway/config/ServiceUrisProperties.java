package com.medirandevu.gateway.config;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

/**
 * Base URLs of the downstream services, bound from {@code services.*}.
 *
 * @param auth   auth-service, e.g. http://localhost:8081
 * @param doctor doctor-service, e.g. http://localhost:8084
 * @param appointment appointment-service, e.g. http://localhost:8083
 * @param patient patient-service, e.g. http://localhost:8082
 */
@Validated
@ConfigurationProperties(prefix = "services")
public record ServiceUrisProperties(@NotNull URI auth, @NotNull URI doctor, @NotNull URI appointment,
                                   @NotNull URI patient) {
}
