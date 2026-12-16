package com.medirandevu.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrentUserTest {

    private static UsernamePasswordAuthenticationToken principal(String name) {
        return new UsernamePasswordAuthenticationToken(name, null, List.of());
    }

    @Test
    void idIsThePrincipalNameAsLong() {
        assertThat(CurrentUser.id(principal("7"))).isEqualTo(7L);
    }

    // Cannot happen behind GatewayHeaderAuthFilter / JwtAuthFilter (they accept numeric ids only),
    // but documents that a wrong principal fails loudly instead of returning some other user's id
    @Test
    void nonNumericPrincipalIsRejected() {
        assertThatThrownBy(() -> CurrentUser.id(principal("abc")))
                .isInstanceOf(NumberFormatException.class);
    }

    @Test
    void roleIsReadFromTheRoleAuthority() {
        var auth = new UsernamePasswordAuthenticationToken("7", null,
                List.of(new SimpleGrantedAuthority("SCOPE_x"), new SimpleGrantedAuthority("ROLE_DOCTOR")));

        assertThat(CurrentUser.role(auth)).isEqualTo(Role.DOCTOR);
    }

    @Test
    void unknownOrMissingRoleIsAccessDenied() {
        var unknown = new UsernamePasswordAuthenticationToken("7", null,
                List.of(new SimpleGrantedAuthority("ROLE_NURSE")));

        assertThatThrownBy(() -> CurrentUser.role(unknown)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> CurrentUser.role(principal("7"))).isInstanceOf(AccessDeniedException.class);
    }
}
