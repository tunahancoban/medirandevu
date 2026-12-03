package com.medirandevu.appointment.dto;

import java.time.LocalDateTime;

public record AvailableSlotResponse(LocalDateTime start, LocalDateTime end) {
}
