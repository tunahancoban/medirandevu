package com.medirandevu.appointment.dto;

import com.medirandevu.appointment.entity.AppointmentStatus;

import java.time.LocalDate;

/**
 * Filters of the admin appointment list. Days are inclusive: from=2026-12-01, to=2026-12-31
 * covers the whole of December. Null filters are not applied.
 *
 * @param patientId the patient's auth user id (as stored on the appointment)
 */
public record AppointmentSearch(LocalDate from,
                                LocalDate to,
                                Long doctorId,
                                Long patientId,
                                AppointmentStatus status) {
}
