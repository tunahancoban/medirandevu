package com.medirandevu.appointment.exception;

/** 400 – the admin search's date range is reversed or too long. */
public class InvalidDateRangeException extends RuntimeException {
    public InvalidDateRangeException(String message) { super(message); }
}
