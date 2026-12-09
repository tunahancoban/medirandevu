package com.medirandevu.patient.services;

import com.medirandevu.patient.dto.CreatePatientProfileRequest;
import com.medirandevu.patient.dto.PatientResponse;
import com.medirandevu.patient.dto.UpdatePatientProfileRequest;
import com.medirandevu.patient.entity.Patient;
import com.medirandevu.patient.exception.DuplicateResourceException;
import com.medirandevu.patient.exception.ResourceNotFoundException;
import com.medirandevu.patient.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class PatientServiceImpl implements PatientService{
    private final PatientRepository patientRepository;
    @Override
    @Transactional
    public PatientResponse createProfile(Long userId, CreatePatientProfileRequest request) {
        if(patientRepository.existsByUserId(userId)){
            throw new DuplicateResourceException("BU hesaba ait bir profil zaten var.");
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
    public PatientResponse updateProfile(Long userId, UpdatePatientProfileRequest request) {
        Patient patient = findByUserIdOrThrow(userId);
        patient.setFirstName(request.firstName().trim());
        patient.setLastName(request.lastName().trim());
        patient.setBirthDate(request.birthDate());
        patient.setGender(request.gender());
        patient.setPhone(request.phone().trim());
        patient.setBloodType(request.bloodType());

        return toResponse(patient);

    }

    @Override
    public PatientResponse getById(Long id) {
        return patientRepository.findById(id)
                .map(this::toResponse)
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
