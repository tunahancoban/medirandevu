package com.medirandevu.patient.config;

import com.medirandevu.patient.exception.DuplicateResourceException;
import com.medirandevu.patient.exception.InvalidPageRequestException;
import com.medirandevu.patient.exception.ResourceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.event.Level;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns exceptions thrown from controllers into RFC 9457 {@link ProblemDetail} JSON responses.
 * Errors raised inside the security filter chain (e.g. the 401 entry point) never reach this class.
 *
 * <p>This is the only place exceptions are logged. Levels:
 * <ul>
 *   <li>5xx – ERROR with stack trace</li>
 *   <li>403 and DB constraint conflicts – WARN, no stack trace</li>
 *   <li>other 4xx – INFO, no stack trace (client mistakes, not ours)</li>
 *   <li>404 for unmapped paths – DEBUG (scanner/bot noise)</li>
 * </ul>
 * Request values (rejected field values, body fragments, query values) are never logged:
 * they can hold personal data.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 404 – patient not found
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.NOT_FOUND, ex, ex.getMessage());
        return problem(HttpStatus.NOT_FOUND, "Not found", ex.getMessage());
    }

    // 400 – ?sortBy= names a field the list does not offer
    @ExceptionHandler(InvalidPageRequestException.class)
    public ProblemDetail handleInvalidPageRequest(InvalidPageRequestException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex, ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Invalid parameter", ex.getMessage());
    }

    // 409 – the user already has a patient profile
    @ExceptionHandler(DuplicateResourceException.class)
    public ProblemDetail handleDuplicate(DuplicateResourceException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.CONFLICT, ex, ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Conflict", ex.getMessage());
    }

    // 409 – DB constraint hit, e.g. two concurrent POST /me requests both passing existsByUserId.
    // Only the constraint name is logged: the driver message contains the conflicting values.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest req) {
        logRequestError(Level.WARN, req, HttpStatus.CONFLICT, ex,
                "constraint=" + constraintName(ex));
        return problem(HttpStatus.CONFLICT, "Conflict", "Kayıt mevcut verilerle çakışıyor");
    }

    // 403 – authenticated but missing the required role (@PreAuthorize)
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex, HttpServletRequest req) {
        logRequestError(Level.WARN, req, HttpStatus.FORBIDDEN, ex, "access denied");
        return problem(HttpStatus.FORBIDDEN, "Forbidden", "Bu işlem için yetkiniz yok");
    }

    // 400 – @Valid constraints violated; returns the first message per field under "errors".
    // Logs field names only, never the rejected values.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(e ->
                errors.putIfAbsent(e.getField(), e.getDefaultMessage()));

        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex,
                "invalid fields=" + errors.keySet());

        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "Validation failed",
                "İstek alanlarından bazıları geçersiz");
        pd.setProperty("errors", errors);
        return pd;
    }

    // 400 – malformed JSON, missing body or unknown enum value (e.g. gender, bloodType).
    // ex.getMessage() can quote parts of the body, so only the root cause type is logged.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadable(HttpMessageNotReadableException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex,
                "unreadable body, cause=" + ex.getMostSpecificCause().getClass().getSimpleName());
        return problem(HttpStatus.BAD_REQUEST, "Malformed request", "İstek gövdesi okunamadı");
    }

    // 400 – required query parameter missing
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ProblemDetail handleMissingParam(MissingServletRequestParameterException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex,
                "missing parameter=" + ex.getParameterName());
        return problem(HttpStatus.BAD_REQUEST, "Missing parameter",
                "Zorunlu parametre eksik: " + ex.getParameterName());
    }

    // 400 – path/query value can't be converted, e.g. /api/patients/abc
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.BAD_REQUEST, ex,
                "type mismatch parameter=" + ex.getName());
        return problem(HttpStatus.BAD_REQUEST, "Invalid parameter",
                "Parametre değeri geçersiz: " + ex.getName());
    }

    // 404 – no controller mapped to this path (otherwise the catch-all below would turn it into 500)
    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail handleNoResource(NoResourceFoundException ex, HttpServletRequest req) {
        logRequestError(Level.DEBUG, req, HttpStatus.NOT_FOUND, ex, "no handler for path");
        return problem(HttpStatus.NOT_FOUND, "Not found", "Adres bulunamadı");
    }

    // 405 – path exists but not for this HTTP method
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ProblemDetail handleMethodNotSupported(HttpRequestMethodNotSupportedException ex, HttpServletRequest req) {
        logRequestError(Level.INFO, req, HttpStatus.METHOD_NOT_ALLOWED, ex,
                "supported=" + ex.getSupportedHttpMethods());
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

    /**
     * One line per handled client error, without stack trace, e.g.
     * {@code GET /api/patients/99 -> 404 user=5 ResourceNotFoundException: Hasta bulunamadı: 99}.
     */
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

    private ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        return pd;
    }
}
