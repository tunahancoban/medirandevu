package com.medirandevu.appointment.entity;

/** Stored as text (see chk_appointment_status); only BOOKED rows block the time slot. */
public enum AppointmentStatus {
    BOOKED,
    CANCELLED
}
