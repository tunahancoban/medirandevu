package com.medirandevu.appointment.entity;

/** Who cancelled an appointment; stored as text (see chk_appointment_cancelled_by). */
public enum CancelledBy {
    PATIENT,
    DOCTOR,
    ADMIN
}
