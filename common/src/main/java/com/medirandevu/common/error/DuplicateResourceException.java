package com.medirandevu.common.error;

/** 409 – the record already exists, e.g. the user already has a patient or doctor profile. */
public class DuplicateResourceException extends RuntimeException {
    public DuplicateResourceException(String message) { super(message); }
}
