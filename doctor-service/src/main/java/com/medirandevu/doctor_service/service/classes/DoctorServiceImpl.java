package com.medirandevu.doctor_service.service.classes;

import com.medirandevu.doctor_service.dto.CreateDoctorRequest;
import com.medirandevu.doctor_service.dto.DoctorResponse;
import com.medirandevu.doctor_service.dto.PageResponse;
import com.medirandevu.doctor_service.dto.UpdateDoctorRequest;
import com.medirandevu.doctor_service.entity.Department;
import com.medirandevu.doctor_service.entity.Doctor;
import com.medirandevu.doctor_service.exception.DoctorProfileMissingException;
import com.medirandevu.doctor_service.exception.DuplicateResourceException;
import com.medirandevu.doctor_service.exception.ResourceNotFoundException;
import com.medirandevu.doctor_service.repository.DepartmentRepository;
import com.medirandevu.doctor_service.repository.DoctorRepository;
import com.medirandevu.doctor_service.service.interfaces.DoctorService;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DoctorServiceImpl implements DoctorService {
    private final DoctorRepository doctorRepository;
    private final DepartmentRepository departmentRepository;

    @Override
    public PageResponse<DoctorResponse> getAll(Long departmentId, String query, Pageable pageable) {
        return PageResponse.of(doctorRepository
                .search(departmentId, searchTerm(query), true, pageable)
                .map(this::toResponse));
    }

    @Override
    public PageResponse<DoctorResponse> getAllForAdmin(String query, Pageable pageable) {
        return PageResponse.of(doctorRepository
                .search(null, searchTerm(query), false, pageable)
                .map(this::toResponse));
    }

    @Override
    public DoctorResponse getById(Long id) {
        return doctorRepository.findWithDepartmentById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Doktor bulunamadı: " + id));
    }

    @Override
    public DoctorResponse getByUserId(Long userId) {
        return doctorRepository.findWithDepartmentByUserId(userId)
                .map(this::toResponse)
                .orElseThrow(() -> new DoctorProfileMissingException());    }

    @Override
    @Transactional
    public DoctorResponse create(CreateDoctorRequest request) {
        if (doctorRepository.existsByUserId(request.userId())) {
            throw new DuplicateResourceException("Bu kullanıcıya ait doktor profili zaten var");
        }


        Doctor saved = doctorRepository.save(Doctor.builder()
                .userId(request.userId())
                .department(getDepartment(request.departmentId()))
                .firstName(request.firstName().trim())
                .lastName(request.lastName().trim())
                .title(request.title().trim())
                .build());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public DoctorResponse update(Long id,UpdateDoctorRequest request){
        Doctor doctor = doctorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Doktor bulunamadı: " + id));

        doctor.setFirstName(request.firstName().trim());
        doctor.setLastName(request.lastName().trim());
        doctor.setTitle(request.title().trim());
        doctor.setDepartment(getDepartment(request.departmentId()));
        doctor.setActive(request.active());

        return toResponse(doctor);
    }

    // The search text as DoctorRepository.search expects it: every Turkish i folded to "i" (the query
    // does the same to the names), lower-case, LIKE wildcards escaped; "" means no search
    private static String searchTerm(String query) {
        if (query == null || query.isBlank()) {
            return "";
        }
        String folded = query.trim().replace('I', 'i').replace('İ', 'i').replace('ı', 'i').toLowerCase(Locale.ROOT);
        return folded.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    // Expects the department to be loaded already (see @EntityGraph queries)
    public DoctorResponse toResponse(Doctor d) {
        return new DoctorResponse(
                d.getId(), d.getUserId(),
                d.getFirstName(), d.getLastName(), d.getTitle(),
                d.getDepartment().getId(), d.getDepartment().getName(),
                d.isActive());
    }

    public Department getDepartment(Long departmentId){
        Department department = departmentRepository.findById(departmentId)
                .filter(Department::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Bölüm bulunamadı: " + departmentId));

        return  department;
    }
}
