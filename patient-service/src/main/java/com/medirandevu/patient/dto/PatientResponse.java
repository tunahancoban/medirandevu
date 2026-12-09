package com.medirandevu.patient.dto;

import com.medirandevu.patient.entity.BloodType;
import com.medirandevu.patient.entity.Gender;

import java.time.LocalDate;

public record PatientResponse(Long id,
                              Long userId,
                              String firstName,
                              String lastName,
                              LocalDate birthDate,
                              Gender gender,
                              String phone,
                              BloodType bloodType) {
}
