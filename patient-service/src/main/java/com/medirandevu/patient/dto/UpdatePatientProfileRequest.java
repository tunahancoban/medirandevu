package com.medirandevu.patient.dto;

import com.medirandevu.patient.entity.BloodType;
import com.medirandevu.patient.entity.Gender;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdatePatientProfileRequest(@NotBlank @Size(max = 50) String firstName,
                                          @NotBlank @Size(max = 50) String lastName,
                                          @NotNull LocalDate birthDate,
                                          @NotNull Gender gender,
                                          @NotBlank @Size(max = 20) String phone,
                                          @NotNull BloodType bloodType) {
}
