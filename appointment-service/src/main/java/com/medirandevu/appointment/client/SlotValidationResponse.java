package com.medirandevu.appointment.client;


import java.time.LocalDateTime;

public record SlotValidationResponse(
        boolean valid,
        LocalDateTime start,
        LocalDateTime end,
        String reason) {}