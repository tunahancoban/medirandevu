package com.medirandevu.doctor_service.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Days the logged-in doctor closes for booking, e.g. leave or a congress.
 *
 * @param from   first closed day
 * @param to     last closed day, inclusive; null closes only {@code from}
 * @param reason optional note, shown only to the doctor
 */
public record TimeOffRequest(@NotNull LocalDate from,
                             LocalDate to,
                             @Size(max = 200) String reason) {
}
