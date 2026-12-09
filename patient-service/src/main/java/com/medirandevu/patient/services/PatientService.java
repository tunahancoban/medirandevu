package com.medirandevu.patient.services;

import com.medirandevu.patient.dto.CreatePatientProfileRequest;
import com.medirandevu.patient.dto.PatientResponse;
import com.medirandevu.patient.dto.UpdatePatientProfileRequest;

public interface PatientService {
    PatientResponse createProfile(Long userId, CreatePatientProfileRequest request);
    PatientResponse getProfile(Long userId);
    PatientResponse updateProfile(Long userId, UpdatePatientProfileRequest request);
    PatientResponse getById(Long id);
}
