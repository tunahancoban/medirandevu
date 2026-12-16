package com.medirandevu.doctor_service.config;

import com.medirandevu.common.error.BaseExceptionHandler;
import com.medirandevu.doctor_service.exception.*;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.event.Level;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * doctor-service's own exceptions; shared and framework errors are handled by
 * {@link BaseExceptionHandler}.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends BaseExceptionHandler {

    // 404 – logged-in doctor without a doctor profile: auth-service and doctor-service disagree.
    // Spring picks this over the inherited ResourceNotFoundException handler (closest type match).
    @ExceptionHandler(DoctorProfileMissingException.class)
    public ProblemDetail handleProfileMissing(DoctorProfileMissingException ex, HttpServletRequest req) {
        logRequestError(Level.WARN, req, HttpStatus.NOT_FOUND, ex, "no doctor profile for this account");
        return problem(HttpStatus.NOT_FOUND, "Not found", ex.getMessage());
    }

    // 409 – the doctor exists but is deactivated; own title so clients can tell it from other conflicts
    @ExceptionHandler(DoctorInactiveException.class)
    public ProblemDetail handleDoctorInactive(DoctorInactiveException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.CONFLICT, ex, ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Doctor inactive", ex.getMessage());
    }

    // 422 – the userId is not an auth-service account with role DOCTOR
    @ExceptionHandler(InvalidDoctorAccountException.class)
    public ProblemDetail handleInvalidDoctorAccount(InvalidDoctorAccountException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.UNPROCESSABLE_CONTENT, ex, ex.getMessage());
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "Invalid doctor account", ex.getMessage());
    }

    // 503 – auth-service down or failing; the cause (with the URL) goes only to the log
    @ExceptionHandler(AuthServiceUnavailableException.class)
    public ProblemDetail handleAuthServiceUnavailable(AuthServiceUnavailableException ex, HttpServletRequest req) {
        logRequestError(Level.ERROR, req, HttpStatus.SERVICE_UNAVAILABLE, ex,
                "auth-service unavailable, cause=" + ex.getCause());
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable", ex.getMessage());
    }

    // 400 – time-off range rejected by a business rule (past day, too long, ...)
    @ExceptionHandler(InvalidTimeOffException.class)
    public ProblemDetail handleInvalidTimeOff(InvalidTimeOffException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex, ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Invalid time off", ex.getMessage());
    }

    // 400 – weekly schedule rejected by a business rule (duplicate day, break outside hours, ...)
    @ExceptionHandler(InvalidScheduleException.class)
    public ProblemDetail handleInvalidSchedule(InvalidScheduleException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex, ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Invalid schedule", ex.getMessage());
    }
}
