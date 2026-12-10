package com.medirandevu.patient.services;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import static org.mockito.ArgumentMatchers.eq;
import com.medirandevu.patient.dto.CreatePatientProfileRequest;
import com.medirandevu.patient.dto.PageResponse;
import com.medirandevu.patient.dto.PatientResponse;
import com.medirandevu.patient.dto.UpdatePatientProfileRequest;
import com.medirandevu.patient.entity.BloodType;
import com.medirandevu.patient.entity.Gender;
import com.medirandevu.patient.entity.Patient;
import com.medirandevu.patient.exception.DuplicateResourceException;
import com.medirandevu.patient.exception.ResourceNotFoundException;
import com.medirandevu.patient.repository.PatientRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PatientServiceImplTest {

    private static final LocalDate BIRTH = LocalDate.of(1990, 5, 17);

    @Mock PatientRepository patientRepository;
    @InjectMocks PatientServiceImpl service;

    private static Patient patient(Long id, Long userId) {
        return Patient.builder().id(id).userId(userId)
                .firstName("Ayşe").lastName("Yılmaz").birthDate(BIRTH)
                .gender(Gender.FEMALE).phone("5551234567").bloodType(BloodType.A_POSITIVE)
                .build();
    }

    // ---------- createProfile ----------

    @Test
    void createProfile_savesWithUserIdFromCallerAndTrimmedFields() {
        when(patientRepository.existsByUserId(10L)).thenReturn(false);
        when(patientRepository.save(any(Patient.class))).thenAnswer(inv -> {
            Patient p = inv.getArgument(0);
            p.setId(3L);
            return p;
        });

        PatientResponse response = service.createProfile(10L, new CreatePatientProfileRequest(
                "  Ayşe ", " Yılmaz  ", BIRTH, Gender.FEMALE, " 5551234567 ", BloodType.A_POSITIVE));

        ArgumentCaptor<Patient> saved = ArgumentCaptor.forClass(Patient.class);
        verify(patientRepository).save(saved.capture());
        assertThat(saved.getValue().getUserId()).isEqualTo(10L);
        assertThat(saved.getValue().getFirstName()).isEqualTo("Ayşe");
        assertThat(saved.getValue().getLastName()).isEqualTo("Yılmaz");
        assertThat(saved.getValue().getPhone()).isEqualTo("5551234567");

        assertThat(response).isEqualTo(new PatientResponse(
                3L, 10L, "Ayşe", "Yılmaz", BIRTH, Gender.FEMALE, "5551234567", BloodType.A_POSITIVE));
    }

    @Test
    void createProfile_allowsMissingBloodTypeAtServiceLevel() {
        // The DTO requires bloodType, but the column is nullable; the service just copies it.
        when(patientRepository.existsByUserId(10L)).thenReturn(false);
        when(patientRepository.save(any(Patient.class))).thenAnswer(inv -> inv.getArgument(0));

        PatientResponse response = service.createProfile(10L, new CreatePatientProfileRequest(
                "Ayşe", "Yılmaz", BIRTH, Gender.FEMALE, "5551234567", null));

        assertThat(response.bloodType()).isNull();
    }

    @Test
    void createProfile_existingProfileThrowsAndSavesNothing() {
        when(patientRepository.existsByUserId(10L)).thenReturn(true);

        assertThatThrownBy(() -> service.createProfile(10L, new CreatePatientProfileRequest(
                "Ayşe", "Yılmaz", BIRTH, Gender.FEMALE, "5551234567", BloodType.A_POSITIVE)))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("profil zaten var");

        verify(patientRepository, never()).save(any());
    }

    // ---------- getProfile ----------

    @Test
    void getProfile_returnsProfileOfUser() {
        when(patientRepository.findByUserId(10L)).thenReturn(Optional.of(patient(3L, 10L)));

        PatientResponse response = service.getProfile(10L);

        assertThat(response.id()).isEqualTo(3L);
        assertThat(response.userId()).isEqualTo(10L);
        assertThat(response.firstName()).isEqualTo("Ayşe");
    }

    @Test
    void getProfile_withoutProfileThrowsNotFound() {
        when(patientRepository.findByUserId(10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getProfile(10L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("POST /api/patients/me");
    }

    // ---------- updateProfile ----------

    @Test
    void updateProfile_changesFieldsOfManagedEntityWithoutCallingSave() {
        Patient existing = patient(3L, 10L);
        when(patientRepository.findByUserId(10L)).thenReturn(Optional.of(existing));
        LocalDate newBirth = LocalDate.of(1991, 1, 2);

        PatientResponse response = service.updateProfile(10L, new UpdatePatientProfileRequest(
                " Fatma ", " Demir ", newBirth, Gender.FEMALE, " 5559876543 ", BloodType.O_NEGATIVE));

        // JPA dirty checking persists the changes at commit, so no explicit save
        verify(patientRepository, never()).save(any());
        assertThat(existing.getFirstName()).isEqualTo("Fatma");
        assertThat(existing.getLastName()).isEqualTo("Demir");
        assertThat(existing.getBirthDate()).isEqualTo(newBirth);
        assertThat(existing.getPhone()).isEqualTo("5559876543");
        assertThat(existing.getBloodType()).isEqualTo(BloodType.O_NEGATIVE);
        assertThat(existing.getUserId()).isEqualTo(10L);

        assertThat(response).isEqualTo(new PatientResponse(
                3L, 10L, "Fatma", "Demir", newBirth, Gender.FEMALE, "5559876543", BloodType.O_NEGATIVE));
    }

    @Test
    void updateProfile_withoutProfileThrowsNotFound() {
        when(patientRepository.findByUserId(10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateProfile(10L, new UpdatePatientProfileRequest(
                "Ayşe", "Yılmaz", BIRTH, Gender.FEMALE, "5551234567", BloodType.A_POSITIVE)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- getById ----------

    @Test
    void getById_returnsPatient() {
        when(patientRepository.findById(3L)).thenReturn(Optional.of(patient(3L, 10L)));

        assertThat(service.getById(3L).userId()).isEqualTo(10L);
    }

    @Test
    void getById_unknownThrowsNotFoundWithId() {
        when(patientRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Hasta bulunamadı: 99");
    }

    // ---------- getByUserId / updateById / search ----------

    @Test
    void getByUserId_returnsProfile() {
        when(patientRepository.findByUserId(10L)).thenReturn(Optional.of(patient(3L, 10L)));
        assertThat(service.getByUserId(10L).id()).isEqualTo(3L);
    }

    @Test
    void getByUserId_missingThrowsNotFound() {
        when(patientRepository.findByUserId(10L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getByUserId(10L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateById_changesTheGivenPatientButNotItsUser() {
        Patient existing = patient(3L, 10L);
        when(patientRepository.findById(3L)).thenReturn(Optional.of(existing));

        service.updateById(3L, new UpdatePatientProfileRequest(
                " Fatma ", "Demir", BIRTH, Gender.FEMALE, "5559876543", BloodType.B_POSITIVE));

        assertThat(existing.getFirstName()).isEqualTo("Fatma");
        assertThat(existing.getBloodType()).isEqualTo(BloodType.B_POSITIVE);
        assertThat(existing.getUserId()).isEqualTo(10L);
    }

    @Test
    void updateById_unknownThrowsNotFound() {
        when(patientRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateById(99L, new UpdatePatientProfileRequest(
                "Ayşe", "Yılmaz", BIRTH, Gender.FEMALE, "5551234567", BloodType.A_POSITIVE)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private static final Pageable PAGE = PageRequest.of(1, 10, Sort.by("lastName").and(Sort.by("id")));

    @Test
    void search_blankQueryReadsThePageOfEveryone() {
        when(patientRepository.findAll(PAGE))
                .thenReturn(new PageImpl<>(List.of(patient(3L, 10L), patient(4L, 11L)), PAGE, 12));

        PageResponse<PatientResponse> result = service.search("  ", PAGE);

        assertThat(result.content()).extracting(PatientResponse::id).containsExactly(3L, 4L);
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(10);
        assertThat(result.totalElements()).isEqualTo(12);
        assertThat(result.totalPages()).isEqualTo(2);
        verify(patientRepository, never()).search(any(), any());
    }

    @Test
    void search_nullQueryReadsThePageOfEveryone() {
        when(patientRepository.findAll(PAGE)).thenReturn(Page.empty(PAGE));

        assertThat(service.search(null, PAGE).content()).isEmpty();
    }

    @Test
    void search_passesThePageToTheSearchQuery() {
        when(patientRepository.search("yil", PAGE)).thenReturn(new PageImpl<>(List.of(patient(3L, 10L)), PAGE, 11));

        PageResponse<PatientResponse> result = service.search("Yıl", PAGE);

        assertThat(result.content()).extracting(PatientResponse::userId).containsExactly(10L);
        assertThat(result.totalElements()).isEqualTo(11);
    }

    @Test
    void search_foldsEveryTurkishIToPlainI() {
        when(patientRepository.search(any(), any())).thenReturn(Page.empty(PAGE));

        service.search("IŞIK", PAGE);
        service.search("ışık", PAGE);
        service.search("İpek", PAGE);

        verify(patientRepository, times(2)).search("işik", PAGE);
        verify(patientRepository).search("ipek", PAGE);
    }

    @Test
    void search_lowersTheTermAndEscapesLikeWildcards() {
        when(patientRepository.search(any(), any())).thenReturn(Page.empty(PAGE));

        service.search(" YIL%_ ", PAGE);

        verify(patientRepository).search("yil\\%\\_", PAGE);
    }
}
