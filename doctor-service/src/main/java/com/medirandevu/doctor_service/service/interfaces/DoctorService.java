package com.medirandevu.doctor_service.service.interfaces;

import com.medirandevu.doctor_service.dto.CreateDoctorRequest;
import com.medirandevu.doctor_service.dto.DoctorResponse;
import com.medirandevu.doctor_service.dto.PageResponse;
import com.medirandevu.doctor_service.dto.UpdateDoctorRequest;

import org.springframework.data.domain.Pageable;

public interface DoctorService {
    // Public: active doctors, optionally of one department and/or matching a name
    PageResponse<DoctorResponse> getAll(Long departmentId, String query, Pageable pageable);
    // Admin: every doctor, inactive ones included
    PageResponse<DoctorResponse> getAllForAdmin(String query, Pageable pageable);
    DoctorResponse getById(Long id);
    DoctorResponse getByUserId(Long userId);
    DoctorResponse create(CreateDoctorRequest request);
    DoctorResponse update(Long id, UpdateDoctorRequest request);
}
