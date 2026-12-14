package com.medirandevu.auth.exception;

/**
 * The current password sent with an account update is wrong.
 *
 * <p>Mapped to 400, not 401: the caller is authenticated, and the frontend treats an unexpected
 * 401 as an expired session and logs the user out.
 */
public class IncorrectPasswordException extends RuntimeException {
    public IncorrectPasswordException() {
        super("Mevcut şifre yanlış");
    }
}
