package com.medirandevu.doctor_service.exception;

/** 400 – the days to close are in the past, reversed or too many at once. */
public class InvalidTimeOffException extends RuntimeException {
    public InvalidTimeOffException(String message) { super(message); }
}
