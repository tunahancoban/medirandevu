package com.medirandevu.patient.services;

import com.medirandevu.patient.dto.CreatePatientProfileRequest;
import com.medirandevu.patient.dto.PageResponse;
import com.medirandevu.patient.dto.PatientResponse;
import com.medirandevu.patient.dto.UpdatePatientProfileRequest;
import com.medirandevu.patient.entity.Patient;
import com.medirandevu.patient.exception.DuplicateResourceException;
import com.medirandevu.patient.exception.ResourceNotFoundException;
import com.medirandevu.patient.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
// Reads by default; the three writing methods below open a read-write transaction themselves.
// updateProfile/updateById rely on dirty checking: under readOnly their changes would not be flushed.
@Transactional(readOnly = true)
public class PatientServiceImpl implements PatientService{
    private final PatientRepository patientRepository;

    @Override
    @Transactional
    public PatientResponse createProfile(Long userId, CreatePatientProfileRequest request) {
        if(patientRepository.existsByUserId(userId)){
            throw new DuplicateResourceException("Bu hesaba ait bir profil zaten var.");
        }
        Patient saved = patientRepository.save(Patient.builder()
                .userId(userId)
                .firstName(request.firstName().trim())
                .lastName(request.lastName().trim())
                .birthDate(request.birthDate())
                .gender(request.gender())
                .phone(request.phone().trim())
                .bloodType(request.bloodType()).build());
        return toResponse(saved);
    }

    @Override
    public PatientResponse getProfile(Long userId) {
        return toResponse(findByUserIdOrThrow(userId));
    }

    @Override
    @Transactional
    public PatientResponse updateProfile(Long userId, UpdatePatientProfileRequest request) {
        return toResponse(apply(findByUserIdOrThrow(userId), request));
    }

    @Override
    @Transactional
    public PatientResponse updateById(Long id, UpdatePatientProfileRequest request) {
        return toResponse(apply(findByIdOrThrow(id), request));
    }

    @Override
    public PatientResponse getByUserId(Long userId) {
        return patientRepository.findByUserId(userId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Bu kullanıcıya ait hasta profili yok: " + userId));
    }

    @Override
    public PageResponse<PatientResponse> search(String query, Pageable pageable) {
        String term = query == null ? "" : foldTurkishI(query.trim()).toLowerCase(Locale.ROOT);
        Page<Patient> result = term.isEmpty()
                ? patientRepository.findAll(pageable)
                : patientRepository.search(escapeLike(term), pageable);
        return PageResponse.of(result.map(this::toResponse));
    }

    // Same folding as the query in PatientRepository.search: every Turkish i becomes "i"
    private static String foldTurkishI(String s) {
        return s.replace('I', 'i').replace('İ', 'i').replace('ı', 'i');
    }

    // % and _ typed by the admin are searched literally, not used as wildcards
    private static String escapeLike(String term) {
        return term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private Patient apply(Patient patient, UpdatePatientProfileRequest request) {
        patient.setFirstName(request.firstName().trim());
        patient.setLastName(request.lastName().trim());
        patient.setBirthDate(request.birthDate());
        patient.setGender(request.gender());
        patient.setPhone(request.phone().trim());
        patient.setBloodType(request.bloodType());
        return patient;
    }

    @Override
    public PatientResponse getById(Long id) {
        return toResponse(findByIdOrThrow(id));
    }

    private Patient findByIdOrThrow(Long id) {
        return patientRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Hasta bulunamadı: " + id));
    }

    private Patient findByUserIdOrThrow(Long userId) {
        return patientRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Hasta profili bulunamadı. Önce POST /api/patients/me ile profil oluşturun"));
    }

    private PatientResponse toResponse(Patient p) {
        return new PatientResponse(
                p.getId(), p.getUserId(),
                p.getFirstName(), p.getLastName(),
                p.getBirthDate(), p.getGender(),
                p.getPhone(), p.getBloodType());
    }

}
