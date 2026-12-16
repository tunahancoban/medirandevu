package com.medirandevu.doctor_service.exception;

/**
 * 503 – auth-service could not be reached or failed, so the account could not be checked.
 * The message is fixed: the cause's message holds internal URLs and must not reach the client.
 */
public class AuthServiceUnavailableException extends RuntimeException {
    public AuthServiceUnavailableException(Throwable cause) {
        super("Kimlik servisine şu an ulaşılamıyor, lütfen tekrar deneyin", cause);
    }
}
