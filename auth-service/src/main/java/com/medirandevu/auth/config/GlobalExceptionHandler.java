package com.medirandevu.auth.config;

import com.medirandevu.auth.exception.*;
import com.medirandevu.common.error.BaseExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.event.Level;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * auth-service's own exceptions; shared and framework errors are handled by
 * {@link BaseExceptionHandler}.
 *
 * <p>Emails and passwords are never logged: several exception messages here contain the email,
 * so those handlers log a fixed text instead of ex.getMessage(). Failed logins are WARN.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends BaseExceptionHandler {

    // 409 – email is already registered (checked before saving).
    // The message contains the email, so it is not logged.
    @ExceptionHandler(EmailAlreadyExistsException.class)
    public ProblemDetail handleEmailExists(EmailAlreadyExistsException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.CONFLICT, ex, "email already registered");
        return problem(HttpStatus.CONFLICT, "Email already exists", ex.getMessage());
    }

    @ExceptionHandler(AccountPendingException.class)
    public ProblemDetail handleAccountPending(AccountPendingException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.FORBIDDEN, ex, "login while profile pending");
        return problem(HttpStatus.FORBIDDEN, "Account pending", ex.getMessage());
    }


    // 401 – wrong email or password (deliberately not saying which).
    // WARN: failed logins are security events (a burst of them means password guessing).
    // The email is not logged.
    @ExceptionHandler(InvalidCredentialsException.class)
    public ProblemDetail handleInvalidCredentials(InvalidCredentialsException ex, HttpServletRequest req) {
        logRequestError(Level.WARN, req, HttpStatus.UNAUTHORIZED, ex, "login failed");
        return problem(HttpStatus.UNAUTHORIZED, "Invalid credentials", ex.getMessage());
    }

    // 400 – account update sent a wrong current password. Not 401: the caller is logged in,
    // and the frontend logs the user out on an unexpected 401.
    // WARN: someone at an unattended session may be guessing the password.
    @ExceptionHandler(IncorrectPasswordException.class)
    public ProblemDetail handleIncorrectPassword(IncorrectPasswordException ex, HttpServletRequest req) {
        logRequestError(Level.WARN, req, HttpStatus.BAD_REQUEST, ex, "wrong current password");
        return problem(HttpStatus.BAD_REQUEST, "Incorrect password", ex.getMessage());
    }

    // 404 – user not found (message holds only the user id)
    @ExceptionHandler(UserNotFoundException.class)
    public ProblemDetail handleUserNotFound(UserNotFoundException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.NOT_FOUND, ex, ex.getMessage());
        return problem(HttpStatus.NOT_FOUND, "User not found", ex.getMessage());
    }

    // 409 – the admin asked to resend a doctor's profile data, but the account is not waiting
    // for a profile any more, or there is no data to send
    @ExceptionHandler(ProfileRetryNotPossibleException.class)
    public ProblemDetail handleProfileRetryNotPossible(ProfileRetryNotPossibleException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.CONFLICT, ex, ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Profile retry not possible", ex.getMessage());
    }
}
