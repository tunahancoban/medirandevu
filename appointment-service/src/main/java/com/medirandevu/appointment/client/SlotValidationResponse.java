package com.medirandevu.appointment.client;


import java.time.LocalDateTime;

/** doctorUserId: the doctor's auth-service user id; set only when valid is true. */
public record SlotValidationResponse(
        boolean valid,
        LocalDateTime start,
        LocalDateTime end,
        String reason,
        Long doctorUserId) {}