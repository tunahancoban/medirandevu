package com.medirandevu.common.event;

public record DoctorProfileRejectedEvent(Long userId, String reason) {
}
