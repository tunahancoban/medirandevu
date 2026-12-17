package com.medirandevu.auth.dto;

import jakarta.validation.constraints.*;

public record CreateDoctorAccountRequest(
        @Email @NotBlank String email,
        @NotBlank @Size(min = 8) String password,
        @NotNull @Positive Long departmentId,
        @NotBlank @Size(max = 50) String firstName,
        @NotBlank @Size(max = 50) String lastName,
        @NotBlank @Size(max = 50) String title) {}