package com.medirandevu.doctor_service.config;

import com.medirandevu.doctor_service.exception.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.event.Level;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import org.springframework.security.access.AccessDeniedException;

import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns exceptions thrown from controllers into RFC 9457 {@link ProblemDetail} JSON responses.
 * Errors raised inside the security filter chain (e.g. the 401 entry point) never reach this class.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 404 – logged-in doctor without a doctor profile: auth-service and doctor-service disagree.
    // Spring picks this over the ResourceNotFoundException handler below (closest type match).
    @ExceptionHandler(DoctorProfileMissingException.class)
    public ProblemDetail handleProfileMissing(DoctorProfileMissingException ex, HttpServletRequest req) {
        logRequestError(Level.WARN, req, HttpStatus.NOT_FOUND, ex, "no doctor profile for this account");
        return problem(HttpStatus.NOT_FOUND, "Not found", ex.getMessage());
    }

    // 404
    @ExceptionHandler(ResourceNotFoundException.class )
    public ProblemDetail handleNotFound(ResourceNotFoundException ex , HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.NOT_FOUND, ex, "not found= "+ ex.getMessage());
        return problem(HttpStatus.NOT_FOUND, "Not found", ex.getMessage());
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ProblemDetail handleDuplicate(DuplicateResourceException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.CONFLICT, ex, "conflict= "+ ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Conflict", ex.getMessage());
    }

    // 409 – the doctor exists but is deactivated; own title so clients can tell it from other conflicts
    @ExceptionHandler(DoctorInactiveException.class)
    public ProblemDetail handleDoctorInactive(DoctorInactiveException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.CONFLICT, ex, "doctor inactive= " + ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Doctor inactive", ex.getMessage());
    }

    // 422 – the userId is not an auth-service account with role DOCTOR
    @ExceptionHandler(InvalidDoctorAccountException.class)
    public ProblemDetail handleInvalidDoctorAccount(InvalidDoctorAccountException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.UNPROCESSABLE_CONTENT, ex, "invalid doctor account= " + ex.getMessage());
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "Invalid doctor account", ex.getMessage());
    }

    // 503 – auth-service down or failing; the cause (with the URL) goes only to the log
    @ExceptionHandler(AuthServiceUnavailableException.class)
    public ProblemDetail handleAuthServiceUnavailable(AuthServiceUnavailableException ex, HttpServletRequest req) {
        logRequestError(Level.ERROR, req, HttpStatus.SERVICE_UNAVAILABLE, ex, "auth-service unavailable, cause=" + ex.getCause());
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable", ex.getMessage());
    }

    @ExceptionHandler(InvalidPageRequestException.class)
    public ProblemDetail handleInvalidPageRequest(InvalidPageRequestException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex, "invalid parameter= "+ ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Invalid parameter", ex.getMessage());
    }

    @ExceptionHandler(InvalidTimeOffException.class)
    public ProblemDetail handleInvalidTimeOff(InvalidTimeOffException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex, "invalid time off= "+ ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Invalid time off", ex.getMessage());
    }

    @ExceptionHandler(InvalidScheduleException.class)
    public ProblemDetail handleInvalidSchedule(InvalidScheduleException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex, "invalid schedule= "+ ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Invalid schedule", ex.getMessage());
    }

    // 409 – DB UNIQUE constraint hit, e.g. two concurrent registrations with the same email
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest req) {
        // Only the constraint name: the driver message contains the conflicting values (e.g. the email).
        logRequestError(Level.WARN, req, HttpStatus.CONFLICT, ex, "constraint= " + constraintName(ex));
        return problem(HttpStatus.CONFLICT, "Conflict", "Kayıt mevcut verilerle çakışıyor");
    }


    // 403 – authenticated but missing the required role (@PreAuthorize)
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex, HttpServletRequest req) {
        logRequestError(Level.WARN, req, HttpStatus.FORBIDDEN, ex, "authorization error= "+ ex.getMessage());
        return problem(HttpStatus.FORBIDDEN, "Forbidden", "Bu işlem için yetkiniz yok");
    }


    // 400 – @Valid constraints violated; returns the first message per field under "errors"
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(e ->
                errors.putIfAbsent(e.getField(), e.getDefaultMessage()));

        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex, "validation failed= "+ errors.keySet());

        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "Validation failed",
                "İstek alanlarından bazıları geçersiz");
        pd.setProperty("errors", errors);
        return pd;
    }

    // 400 – malformed JSON or missing body
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadable(HttpMessageNotReadableException ex, HttpServletRequest req) {
        // ex.getMessage() can quote parts of the body, so only the root cause type is logged.
        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex,
                "malformed request= " + ex.getMostSpecificCause().getClass().getSimpleName());
        return problem(HttpStatus.BAD_REQUEST, "Malformed request", "İstek gövdesi okunamadı");
    }

    // 400 – required query parameter missing, e.g. /slots without ?date=
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ProblemDetail handleMissingParam(MissingServletRequestParameterException ex, HttpServletRequest req) {

        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex, "missing parameter= " + ex.getParameterName());
        return problem(HttpStatus.BAD_REQUEST, "Missing parameter",
                "Zorunlu parametre eksik: " + ex.getParameterName());
    }

    // 400 – path/query value can't be converted, e.g. /api/doctors/abc or ?date=abc
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex, "type mismatch parameter= " + ex.getName());
        return problem(HttpStatus.BAD_REQUEST, "Invalid parameter",
                "Parametre değeri geçersiz: " + ex.getName());
    }

    // 404 – no controller mapped to this path (otherwise the catch-all below would turn it into 500)
    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ProblemDetail handleNoResource(Exception ex, HttpServletRequest req) {
        // DEBUG: mostly scanner/bot noise
        logRequestError(Level.DEBUG, req, HttpStatus.NOT_FOUND, ex, "no handler for path");
        return problem(HttpStatus.NOT_FOUND, "Not found", "Adres bulunamadı");
    }

    // 405 – path exists but not for this HTTP method, e.g. DELETE /api/doctors/me/time-off without a date
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ProblemDetail handleMethodNotSupported(HttpRequestMethodNotSupportedException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.METHOD_NOT_ALLOWED, ex,
                "supported= " + ex.getSupportedHttpMethods());
        return problem(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed",
                "Bu adres " + ex.getMethod() + " isteğini desteklemiyor");
    }

    // 500 – anything else; full details go to the log, not to the client
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest req) {
        log.error("{} {} -> 500 user={} unexpected {}",
                req.getMethod(), req.getRequestURI(), userOf(req), ex.getClass().getSimpleName(), ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error",
                "Beklenmeyen bir hata oluştu");
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        return pd;
    }

    private void logRequestError(Level level, HttpServletRequest req, HttpStatus status,
                                 Exception ex, String detail) {
        log.atLevel(level).log("{} {} -> {} user={} {}: {}",
                req.getMethod(), req.getRequestURI(), status.value(), userOf(req),
                ex.getClass().getSimpleName(), detail);
    }

    // Principal name is the auth-service user id set by GatewayHeaderAuthFilter; "-" when anonymous.
    private static String userOf(HttpServletRequest req) {
        Principal principal = req.getUserPrincipal();
        return principal != null ? principal.getName() : "-";
    }

    private static String constraintName(DataIntegrityViolationException ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof ConstraintViolationException cve && cve.getConstraintName() != null) {
                return cve.getConstraintName();
            }
        }
        return "unknown";
    }


}
