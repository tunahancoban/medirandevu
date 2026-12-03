package com.medirandevu.gateway.security;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param secret     Base64 HMAC key; must be the same value auth-service signs with (JWT_SECRET)
 * @param cookieName name of the cookie auth-service puts the token in
 */
@Validated
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(@NotBlank String secret, @NotBlank String cookieName) {
}
