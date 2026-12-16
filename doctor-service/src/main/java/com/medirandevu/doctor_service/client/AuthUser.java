package com.medirandevu.doctor_service.client;

import com.medirandevu.common.security.Role;

// The fields of auth-service's UserResponse that doctor-service needs; Jackson maps "DOCTOR" to Role.DOCTOR
public record AuthUser(Long id, String email, Role role) {}
