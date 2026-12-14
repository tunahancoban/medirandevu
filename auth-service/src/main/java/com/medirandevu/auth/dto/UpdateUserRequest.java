package com.medirandevu.auth.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Changes the caller's own email and/or password.
 *
 * <p>{@code currentPassword} is always required, so a stolen cookie alone cannot take over the
 * account by changing its email or password. {@code email} and {@code newPassword} are optional,
 * but at least one of them must be sent.
 */
public record UpdateUserRequest(
        @Email String email,
        @Size(min = 8) String newPassword,
        @NotBlank String currentPassword) {

    @AssertTrue(message = "Değiştirilecek bir alan gönderilmeli (email veya newPassword)")
    public boolean isAnyChangeRequested() {
        return (email != null && !email.isBlank()) || (newPassword != null && !newPassword.isBlank());
    }
}
