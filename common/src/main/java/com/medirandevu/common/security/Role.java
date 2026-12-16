package com.medirandevu.common.security;

/**
 * The account roles. The name travels between the services as text: in the JWT "role" claim,
 * in the gateway's X-User-Role header and in auth-service's users.role column, so renaming a
 * constant is a breaking change for all of them.
 */
public enum Role {
    PATIENT, DOCTOR, ADMIN;

    /** The Spring Security authority, e.g. ROLE_DOCTOR; what hasRole('DOCTOR') checks. */
    public String authority() {
        return "ROLE_" + name();
    }
}
