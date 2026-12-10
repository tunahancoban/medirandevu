package com.medirandevu.doctor_service.dto;

import java.time.LocalDate;

/** One closed day; the date is its key (DELETE /api/doctors/me/time-off/{date}). */
public record TimeOffResponse(LocalDate date, String reason) {
}
