package com.medirandevu.common.event;

public record DoctorAccountCreatedEvent(
        Long userId, Long departmentId, String firstName, String lastName, String title) {}
