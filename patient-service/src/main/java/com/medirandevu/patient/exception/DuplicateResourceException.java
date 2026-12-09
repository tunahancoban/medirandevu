package com.medirandevu.patient.exception;

/** 409 – e.g. the user already has a patient profile. */
public class DuplicateResourceException extends RuntimeException {
    public DuplicateResourceException(String message) { super(message); }
}
