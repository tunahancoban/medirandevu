package com.medirandevu.doctor_service.dto;

import java.time.LocalDateTime;

public record SlotValidationResponse(
        boolean valid,
        LocalDateTime start,
        LocalDateTime end,
        String reason) {

    public static SlotValidationResponse ok(LocalDateTime start, LocalDateTime end) {
        return new SlotValidationResponse(true, start, end, null);
    }

    public static SlotValidationResponse invalid(LocalDateTime start, String reason) {
        return new SlotValidationResponse(false, start, null, reason);
    }

}

