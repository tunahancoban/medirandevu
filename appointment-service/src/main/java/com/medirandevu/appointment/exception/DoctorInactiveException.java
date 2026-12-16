package com.medirandevu.appointment.exception;

/**
 * 409 – doctor-service knows the doctor but it is deactivated, so it has no slots to offer.
 * Passed on with its own title instead of turning doctor-service's 409 into a 500.
 */
public class DoctorInactiveException extends RuntimeException {
    public DoctorInactiveException() {
        super("Doktor aktif değil, şu an randevu verilemiyor");
    }
}
