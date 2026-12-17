package com.medirandevu.doctor_service.service.classes;

import com.medirandevu.common.event.DoctorAccountCreatedEvent;
import com.medirandevu.common.security.Role;
import com.medirandevu.common.error.DuplicateResourceException;
import com.medirandevu.common.error.ResourceNotFoundException;
import com.medirandevu.common.web.SearchTerms;
import com.medirandevu.doctor_service.dto.DoctorResponse;
import com.medirandevu.doctor_service.dto.PageResponse;
import com.medirandevu.doctor_service.dto.UpdateDoctorRequest;
import com.medirandevu.doctor_service.entity.Department;
import com.medirandevu.doctor_service.entity.Doctor;
import com.medirandevu.doctor_service.exception.*;
import com.medirandevu.doctor_service.repository.DepartmentRepository;
import com.medirandevu.doctor_service.repository.DoctorRepository;
import com.medirandevu.doctor_service.service.interfaces.DoctorService;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.util.Optional;


@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DoctorServiceImpl implements DoctorService {
    private final DoctorRepository doctorRepository;
    private final DepartmentRepository departmentRepository;

    @Override
    public PageResponse<DoctorResponse> getAll(Long departmentId, String query, Pageable pageable) {
        return PageResponse.of(doctorRepository
                .search(departmentId, SearchTerms.normalize(query), true, pageable)
                .map(this::toResponse));
    }

    @Override
    public PageResponse<DoctorResponse> getAllForAdmin(String query, Pageable pageable) {
        return PageResponse.of(doctorRepository
                .search(null, SearchTerms.normalize(query), false, pageable)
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

    /**
     * Called for each DoctorAccountCreated message. A message can arrive more than once
     * (the outbox relay delivers at least once), so an existing profile is not an error.
     * A missing or inactive department throws ResourceNotFoundException; the listener
     * answers it with a DoctorProfileRejectedEvent, so auth-service deletes the account.
     */
    @Override
    @Transactional
    public Long createFromEvent(DoctorAccountCreatedEvent event) {
        // A redelivered message: don't create a second profile, but return the existing id
        // so the listener sends the "created" reply again (it may have been lost the first time).
        Optional<Doctor> existing = doctorRepository.findByUserId(event.userId());
        if (existing.isPresent()) {
            log.info("Doctor profile for user {} already exists, skipping the event", event.userId());
            return existing.get().getId();
        }

        Doctor saved = doctorRepository.save(Doctor.builder()
                .userId(event.userId())
                .department(getDepartment(event.departmentId()))
                .firstName(event.firstName().trim())
                .lastName(event.lastName().trim())
                .title(event.title().trim())
                .build());
        log.info("Created doctor profile {} for user {}", saved.getId(), event.userId());
        return saved.getId();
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

    // Expects the department to be loaded already (see @EntityGraph queries)
    private DoctorResponse toResponse(Doctor d) {
        return new DoctorResponse(
                d.getId(), d.getUserId(),
                d.getFirstName(), d.getLastName(), d.getTitle(),
                d.getDepartment().getId(), d.getDepartment().getName(),
                d.isActive());
    }

    private Department getDepartment(Long departmentId){
        Department department = departmentRepository.findById(departmentId)
                .filter(Department::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Bölüm bulunamadı: " + departmentId));

        return  department;
    }
}
