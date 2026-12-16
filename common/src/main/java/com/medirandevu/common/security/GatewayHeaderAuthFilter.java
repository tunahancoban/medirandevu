package com.medirandevu.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Authenticates the request from the identity headers set by api-gateway.
 *
 * <p>The gateway has already verified the JWT and removes any X-User-* header the client
 * sent, so these headers are trusted as-is. This is only safe while the service using it is not
 * reachable directly: in deployment, expose the gateway's port only.
 *
 * <p>Like a JWT filter, it never rejects a request itself: without valid headers the caller
 * stays anonymous and SecurityConfig decides whether that is allowed.
 *
 * <p>Deliberately not a {@code @Component}: each service adds it to its own SecurityConfig with
 * {@code new GatewayHeaderAuthFilter()}. auth-service also depends on this module but verifies
 * the JWT itself and must not trust these headers.
 */
public class GatewayHeaderAuthFilter extends OncePerRequestFilter {

    public static final String USER_ID = "X-User-Id";
    public static final String USER_ROLE = "X-User-Role";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String userId = request.getHeader(USER_ID);
        String role = request.getHeader(USER_ROLE);

        // Controllers parse the principal name as a Long, so ignore anything non-numeric.
        if (userId != null && userId.matches("\\d+") && role != null && !role.isBlank()) {
            // Principal = auth-service user id, so authentication.getName() keeps working.
            // The "ROLE_" prefix is what hasRole('ADMIN') / @PreAuthorize expect.
            var authentication = new UsernamePasswordAuthenticationToken(
                    userId, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        chain.doFilter(request, response);
    }
}
