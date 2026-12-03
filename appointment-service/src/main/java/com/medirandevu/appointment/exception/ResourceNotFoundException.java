package com.medirandevu.appointment.exception;

/** 404 – appointment or doctor does not exist. */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) { super(message); }
}
