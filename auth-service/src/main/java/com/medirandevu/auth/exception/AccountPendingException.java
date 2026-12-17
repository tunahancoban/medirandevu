package com.medirandevu.auth.exception;

/** Login with the right password, but the doctor profile is not confirmed yet (status PENDING_PROFILE). */
public class AccountPendingException extends RuntimeException {
    public AccountPendingException() {
        super("Hesabınız hazırlanıyor. Lütfen birkaç saniye sonra tekrar deneyin.");
    }
}
