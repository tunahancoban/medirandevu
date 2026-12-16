package com.medirandevu.common.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import java.util.Arrays;

/**
 * The logged-in user's auth-service id. The principal name holds it in every service:
 * auth-service puts the JWT "sub" claim there, the other services the X-User-Id header
 * (see GatewayHeaderAuthFilter).
 */
public final class CurrentUser {

    private CurrentUser() {}   // only static methods, no instances

    public static Long id(Authentication authentication) {
        return Long.valueOf(authentication.getName());
    }

    /**
     * The caller's role, read from its ROLE_* authority. AccessDeniedException (403) if there is
     * none we know: endpoints using this are behind @PreAuthorize, so it signals a bug, not a user error.
     */
    public static Role role(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .flatMap(authority -> Arrays.stream(Role.values()).filter(r -> r.authority().equals(authority)))
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException("Rol bulunamadı"));
    }
}
