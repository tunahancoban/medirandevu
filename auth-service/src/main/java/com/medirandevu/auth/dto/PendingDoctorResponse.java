package com.medirandevu.auth.dto;

/** A doctor account in PENDING_PROFILE and how long it has been waiting. */
public record PendingDoctorResponse(Long id, String email, long waitingSeconds) {
}
