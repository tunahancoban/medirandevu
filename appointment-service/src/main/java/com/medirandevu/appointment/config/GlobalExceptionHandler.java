package com.medirandevu.appointment.config;

import com.medirandevu.appointment.exception.*;
import com.medirandevu.common.error.BaseExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.event.Level;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * appointment-service's own exceptions; shared and framework errors are handled by
 * {@link BaseExceptionHandler}.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends BaseExceptionHandler {

    // 422 – request is well-formed but the time is not a bookable slot (reason from doctor-service)
    @ExceptionHandler(SlotNotAvailableException.class)
    public ProblemDetail handleSlotNotAvailable(SlotNotAvailableException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.UNPROCESSABLE_CONTENT, ex, ex.getMessage());
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "Slot not available", ex.getMessage());
    }

    // 400 – admin search: end before start or range too long
    @ExceptionHandler(InvalidDateRangeException.class)
    public ProblemDetail handleInvalidDateRange(InvalidDateRangeException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex, ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Invalid date range", ex.getMessage());
    }

    // 409 – two bookings raced for the same time; expected under load, so INFO
    @ExceptionHandler(SlotAlreadyBookedException.class)
    public ProblemDetail handleSlotAlreadyBooked(SlotAlreadyBookedException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.CONFLICT, ex, ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Slot already booked", ex.getMessage());
    }

    // 409 – the doctor exists but is deactivated (doctor-service's 409 passed on)
    @ExceptionHandler(DoctorInactiveException.class)
    public ProblemDetail handleDoctorInactive(DoctorInactiveException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.CONFLICT, ex, ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Doctor inactive", ex.getMessage());
    }

    // 409 – already cancelled, or already started
    @ExceptionHandler(AppointmentNotCancellableException.class)
    public ProblemDetail handleNotCancellable(AppointmentNotCancellableException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.CONFLICT, ex, ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Not cancellable", ex.getMessage());
    }

    // 503 – a dependency is down: ERROR so it gets attention, but no stack trace (the cause says enough).
    // The cause (timeout, connection refused) goes to the log only.
    @ExceptionHandler(DoctorServiceUnavailableException.class)
    public ProblemDetail handleDoctorServiceUnavailable(DoctorServiceUnavailableException ex, HttpServletRequest req) {
        logRequestError(Level.ERROR, req, HttpStatus.SERVICE_UNAVAILABLE, ex,
                "doctor-service unavailable, cause=" + ex.getCause());
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable", ex.getMessage());
    }

    // Overrides the shared 409: an overlap constraint is a normal booking race (handled like
    // SlotAlreadyBookedException); any other constraint keeps the shared WARN behaviour.
    // No @ExceptionHandler here: the inherited mapping applies to this override.
    @Override
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest req) {
        SlotAlreadyBookedException booked = SlotAlreadyBookedException.from(ex);
        if (booked != null) {
            return handleSlotAlreadyBooked(booked, req);
        }
        return super.handleDataIntegrity(ex, req);
    }
}
