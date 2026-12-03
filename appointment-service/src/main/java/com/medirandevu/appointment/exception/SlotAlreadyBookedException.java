package com.medirandevu.appointment.exception;

import org.springframework.dao.DataIntegrityViolationException;

/**
 * 409 – the slot is valid but an active appointment already overlaps it.
 * Raised when an EXCLUDE constraint of V1__create_appointments.sql rejects the insert.
 */
public class SlotAlreadyBookedException extends RuntimeException {

    public static final String DOCTOR_CONSTRAINT = "ex_doctor_no_overlap";
    public static final String PATIENT_CONSTRAINT = "ex_patient_no_overlap";

    public SlotAlreadyBookedException(String message) { super(message); }

    /**
     * Picks the message from the constraint that failed, so the patient knows whether the doctor
     * is taken or they themselves already have an appointment at that time.
     * Returns {@code null} when the violation is not one of the overlap constraints.
     */
    public static SlotAlreadyBookedException from(DataIntegrityViolationException ex) {
        String cause = String.valueOf(ex.getMostSpecificCause().getMessage());
        if (cause.contains(PATIENT_CONSTRAINT)) {
            return new SlotAlreadyBookedException("Bu saatte başka bir randevunuz var");
        }
        if (cause.contains(DOCTOR_CONSTRAINT)) {
            return new SlotAlreadyBookedException("Bu saat dolu");
        }
        return null;
    }
}
