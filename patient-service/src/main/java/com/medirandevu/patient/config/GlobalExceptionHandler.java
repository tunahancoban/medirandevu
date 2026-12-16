package com.medirandevu.patient.config;

import com.medirandevu.common.error.BaseExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * patient-service has no exceptions of its own: not found, duplicate profile, invalid sort field,
 * validation and framework errors are all handled by {@link BaseExceptionHandler}.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends BaseExceptionHandler {
}
