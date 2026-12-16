package com.medirandevu.common.error;

/** 404 – the requested record (patient, doctor, appointment...) does not exist. */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) { super(message); }
}
