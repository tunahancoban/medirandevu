package com.medirandevu.patient.services;

import com.medirandevu.patient.dto.CreatePatientProfileRequest;
import com.medirandevu.patient.dto.PageResponse;
import com.medirandevu.patient.dto.PatientResponse;
import com.medirandevu.patient.dto.UpdatePatientProfileRequest;

import org.springframework.data.domain.Pageable;


public interface PatientService {
    PatientResponse createProfile(Long userId, CreatePatientProfileRequest request);
    PatientResponse getProfile(Long userId);
    PatientResponse updateProfile(Long userId, UpdatePatientProfileRequest request);
    PatientResponse getById(Long id);
    // Lookup by auth-service user id, the id appointments store as patientId
    PatientResponse getByUserId(Long userId);
    // Admin
    // One page of patients matching the name or phone (all patients when query is blank)
    PageResponse<PatientResponse> search(String query, Pageable pageable);
    PatientResponse updateById(Long id, UpdatePatientProfileRequest request);
}
