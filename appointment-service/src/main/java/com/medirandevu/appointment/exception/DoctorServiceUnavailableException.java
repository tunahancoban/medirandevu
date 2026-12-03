package com.medirandevu.appointment.exception;

/** 503 – doctor-service could not be reached or timed out, so the slot could not be checked. */
public class DoctorServiceUnavailableException extends RuntimeException {
    public DoctorServiceUnavailableException(Throwable cause) {
        super("Doktor servisine şu an ulaşılamıyor, lütfen tekrar deneyin", cause);
    }
}
