package com.medirandevu.doctor_service.dto;

import java.time.LocalDateTime;

/**
 * Answer of GET /api/doctors/{id}/slots/validate for appointment-service.
 * {@code doctorUserId} is the doctor's auth-service user id, so appointment-service can store it and
 * later list a doctor's appointments from the X-User-Id of the logged-in doctor.
 */
public record SlotValidationResponse(
        boolean valid,
        LocalDateTime start,
        LocalDateTime end,
        String reason,
        Long doctorUserId) {

    public static SlotValidationResponse ok(LocalDateTime start, LocalDateTime end, Long doctorUserId) {
        return new SlotValidationResponse(true, start, end, null, doctorUserId);
    }

    public static SlotValidationResponse invalid(LocalDateTime start, String reason) {
        return new SlotValidationResponse(false, start, null, reason, null);
    }

}

