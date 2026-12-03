package com.medirandevu.appointment.exception;

/** 409 – the appointment is already cancelled or has already started. */
public class AppointmentNotCancellableException extends RuntimeException {
    public AppointmentNotCancellableException(String message) { super(message); }
}
