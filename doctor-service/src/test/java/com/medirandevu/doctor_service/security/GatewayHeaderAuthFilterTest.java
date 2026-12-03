package com.medirandevu.doctor_service.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayHeaderAuthFilterTest {

    private final GatewayHeaderAuthFilter filter = new GatewayHeaderAuthFilter();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private Authentication run(MockHttpServletRequest request) throws Exception {
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertThat(chain.getRequest()).isSameAs(request); // request always continues
        return SecurityContextHolder.getContext().getAuthentication();
    }

    @Test
    void validHeadersAuthenticateTheUser() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-User-Id", "7");
        request.addHeader("X-User-Role", "DOCTOR");

        Authentication auth = run(request);

        assertThat(auth).isNotNull();
        assertThat(auth.getName()).isEqualTo("7");
        assertThat(auth.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_DOCTOR");
    }

    @Test
    void missingHeadersLeaveTheCallerAnonymous() throws Exception {
        assertThat(run(new MockHttpServletRequest())).isNull();
    }

    @Test
    void missingRoleLeavesTheCallerAnonymous() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-User-Id", "7");

        assertThat(run(request)).isNull();
    }

    @Test
    void nonNumericUserIdIsIgnored() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-User-Id", "abc");
        request.addHeader("X-User-Role", "ADMIN");

        assertThat(run(request)).isNull();
    }
}
