package com.medirandevu.patient.exception;

/** 404 – the requested patient (or profile of the caller) does not exist. */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) { super(message); }
}
