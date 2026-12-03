package com.medirandevu.gateway.security;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.function.ServerRequest;

import java.util.function.Function;

/**
 * Tells downstream services who the verified caller is.
 *
 * <p>Any X-User-* header sent by the client is removed first, so a caller cannot
 * impersonate another user by setting these headers by hand. Services should only
 * trust them on requests that came through the gateway.
 */
public final class UserHeaders {

    public static final String USER_ID = "X-User-Id";
    public static final String USER_ROLE = "X-User-Role";

    private UserHeaders() {
    }

    public static Function<ServerRequest, ServerRequest> relay() {
        return request -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            return ServerRequest.from(request)
                    .headers(headers -> {
                        headers.remove(USER_ID);
                        headers.remove(USER_ROLE);
                        if (auth != null && auth.isAuthenticated()
                                && !(auth instanceof AnonymousAuthenticationToken)) {
                            headers.set(USER_ID, auth.getName());
                            auth.getAuthorities().stream()
                                    .map(GrantedAuthority::getAuthority)
                                    .filter(a -> a.startsWith("ROLE_"))
                                    .findFirst()
                                    .ifPresent(a -> headers.set(USER_ROLE, a.substring("ROLE_".length())));
                        }
                    })
                    .build();
        };
    }
}
