package com.medirandevu.appointment.dto;

import com.medirandevu.appointment.entity.AppointmentStatus;
import com.medirandevu.appointment.entity.CancelledBy;

import java.time.LocalDateTime;

public record AppointmentResponse(Long id,
                                  Long doctorId,
                                  Long patientId,
                                  LocalDateTime start,
                                  LocalDateTime end,
                                  AppointmentStatus status,
                                  // null while booked (and for appointments cancelled before this was recorded)
                                  CancelledBy cancelledBy) {
}
