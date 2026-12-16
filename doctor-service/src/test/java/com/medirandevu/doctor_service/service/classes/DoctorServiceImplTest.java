package com.medirandevu.doctor_service.service.classes;

import com.medirandevu.common.security.Role;
import com.medirandevu.doctor_service.client.AuthClient;
import com.medirandevu.doctor_service.client.AuthUser;
import com.medirandevu.doctor_service.exception.AuthServiceUnavailableException;
import com.medirandevu.doctor_service.exception.InvalidDoctorAccountException;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Page;
import com.medirandevu.doctor_service.dto.PageResponse;
import com.medirandevu.doctor_service.dto.CreateDoctorRequest;
import com.medirandevu.doctor_service.dto.DoctorResponse;
import com.medirandevu.doctor_service.entity.Department;
import com.medirandevu.doctor_service.entity.Doctor;
import com.medirandevu.common.error.DuplicateResourceException;
import com.medirandevu.common.error.ResourceNotFoundException;
import com.medirandevu.doctor_service.repository.DepartmentRepository;
import com.medirandevu.doctor_service.repository.DoctorRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DoctorServiceImplTest {

    @Mock DoctorRepository doctorRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock AuthClient authClient;
    @InjectMocks DoctorServiceImpl doctorService;

    private final Department cardiology = Department.builder().id(3L).name("Kardiyoloji").build();

    private Doctor doctor(long id, long userId) {
        return Doctor.builder()
                .id(id).userId(userId).department(cardiology)
                .firstName("Ayşe").lastName("Yılmaz").title("Uzm. Dr.")
                .build();
    }

    private final DoctorResponse expected =
            new DoctorResponse(1L, 7L, "Ayşe", "Yılmaz", "Uzm. Dr.", 3L, "Kardiyoloji", true);

    // ---------- getAll ----------

    private static final Pageable FIRST_PAGE = PageRequest.of(0, 5, Sort.by("id"));

    @Test
    void getAll_searchesActiveDoctorsOnlyWithThePreparedTerm() {
        when(doctorRepository.search(3L, "yilmaz", true, FIRST_PAGE))
                .thenReturn(new PageImpl<>(List.of(doctor(1L, 7L)), FIRST_PAGE, 1));

        PageResponse<DoctorResponse> result = doctorService.getAll(3L, " YILMAZ ", FIRST_PAGE);

        assertThat(result.content()).containsExactly(expected);
        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.page()).isZero();
    }

    @Test
    void getAll_withoutSearchPassesEmptyTerm() {
        when(doctorRepository.search(null, "", true, FIRST_PAGE)).thenReturn(Page.empty(FIRST_PAGE));

        assertThat(doctorService.getAll(null, null, FIRST_PAGE).content()).isEmpty();
    }

    @Test
    void getAll_foldsEveryTurkishIAndEscapesWildcards() {
        when(doctorRepository.search(any(), any(), anyBoolean(), any())).thenReturn(Page.empty(FIRST_PAGE));

        doctorService.getAll(null, "IŞIK", FIRST_PAGE);
        doctorService.getAll(null, "ışık", FIRST_PAGE);
        doctorService.getAll(null, "İpek", FIRST_PAGE);
        doctorService.getAll(null, "a%b_c\\", FIRST_PAGE);
        doctorService.getAll(null, "   ", FIRST_PAGE);

        verify(doctorRepository, times(2)).search(null, "işik", true, FIRST_PAGE);
        verify(doctorRepository).search(null, "ipek", true, FIRST_PAGE);
        verify(doctorRepository).search(null, "a\\%b\\_c\\\\", true, FIRST_PAGE);
        verify(doctorRepository).search(null, "", true, FIRST_PAGE);
    }

    @Test
    void getAllForAdmin_includesInactiveDoctors() {
        Doctor inactive = doctor(2L, 8L);
        inactive.setActive(false);
        when(doctorRepository.search(null, "", false, FIRST_PAGE))
                .thenReturn(new PageImpl<>(List.of(doctor(1L, 7L), inactive), FIRST_PAGE, 2));

        assertThat(doctorService.getAllForAdmin(null, FIRST_PAGE).content())
                .extracting(DoctorResponse::id, DoctorResponse::active)
                .containsExactly(tuple(1L, true), tuple(2L, false));
    }

    // ---------- getById / getByUserId ----------

    @Test
    void getById_returnsDoctor() {
        when(doctorRepository.findWithDepartmentById(1L)).thenReturn(Optional.of(doctor(1L, 7L)));

        assertThat(doctorService.getById(1L)).isEqualTo(expected);
    }

    @Test
    void getById_throwsNotFoundWhenMissing() {
        when(doctorRepository.findWithDepartmentById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> doctorService.getById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void getByUserId_returnsDoctor() {
        when(doctorRepository.findWithDepartmentByUserId(7L)).thenReturn(Optional.of(doctor(1L, 7L)));

        assertThat(doctorService.getByUserId(7L)).isEqualTo(expected);
    }

    @Test
    void getByUserId_throwsNotFoundWhenNoProfile() {
        when(doctorRepository.findWithDepartmentByUserId(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> doctorService.getByUserId(7L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- create ----------

    private static final AuthUser DOCTOR_ACCOUNT = new AuthUser(7L, "doc@example.com", Role.DOCTOR);

    @Test
    void create_trimsFieldsAndSavesDoctor() {
        when(authClient.getUser(7L)).thenReturn(DOCTOR_ACCOUNT);
        when(doctorRepository.existsByUserId(7L)).thenReturn(false);
        when(departmentRepository.findById(3L)).thenReturn(Optional.of(cardiology));
        when(doctorRepository.save(any(Doctor.class))).thenAnswer(inv -> {
            Doctor d = inv.getArgument(0);
            d.setId(1L);
            return d;
        });

        DoctorResponse result = doctorService.create(
                new CreateDoctorRequest(7L, 3L, " Ayşe ", " Yılmaz ", " Uzm. Dr. "));

        ArgumentCaptor<Doctor> captor = ArgumentCaptor.forClass(Doctor.class);
        verify(doctorRepository).save(captor.capture());
        Doctor saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(7L);
        assertThat(saved.getDepartment()).isSameAs(cardiology);
        assertThat(saved.getFirstName()).isEqualTo("Ayşe");
        assertThat(saved.getLastName()).isEqualTo("Yılmaz");
        assertThat(saved.getTitle()).isEqualTo("Uzm. Dr.");
        assertThat(saved.isActive()).isTrue();

        assertThat(result).isEqualTo(expected);
    }

    @Test
    void create_throwsDuplicateWhenUserAlreadyHasProfile() {
        when(authClient.getUser(7L)).thenReturn(DOCTOR_ACCOUNT);
        when(doctorRepository.existsByUserId(7L)).thenReturn(true);

        assertThatThrownBy(() -> doctorService.create(
                new CreateDoctorRequest(7L, 3L, "Ayşe", "Yılmaz", "Uzm. Dr.")))
                .isInstanceOf(DuplicateResourceException.class);

        verifyNoInteractions(departmentRepository);
        verify(doctorRepository, never()).save(any());
    }

    @Test
    void create_throwsNotFoundWhenDepartmentMissing() {
        when(authClient.getUser(7L)).thenReturn(DOCTOR_ACCOUNT);
        when(doctorRepository.existsByUserId(7L)).thenReturn(false);
        when(departmentRepository.findById(3L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> doctorService.create(
                new CreateDoctorRequest(7L, 3L, "Ayşe", "Yılmaz", "Uzm. Dr.")))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("3");

        verify(doctorRepository, never()).save(any());
    }

    @Test
    void create_throwsNotFoundWhenDepartmentInactive() {
        when(authClient.getUser(7L)).thenReturn(DOCTOR_ACCOUNT);
        cardiology.setActive(false);
        when(doctorRepository.existsByUserId(7L)).thenReturn(false);
        when(departmentRepository.findById(3L)).thenReturn(Optional.of(cardiology));

        assertThatThrownBy(() -> doctorService.create(
                new CreateDoctorRequest(7L, 3L, "Ayşe", "Yılmaz", "Uzm. Dr.")))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(doctorRepository, never()).save(any());
    }

    @Test
    void create_throwsInvalidAccountWhenUserDoesNotExist() {
        when(authClient.getUser(7L)).thenThrow(HttpClientErrorException.create(
                HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        assertThatThrownBy(() -> doctorService.create(
                new CreateDoctorRequest(7L, 3L, "Ayşe", "Yılmaz", "Uzm. Dr.")))
                .isInstanceOf(InvalidDoctorAccountException.class)
                .hasMessageContaining("7");

        verifyNoInteractions(doctorRepository, departmentRepository);
    }

    @Test
    void create_throwsInvalidAccountWhenUserIsNotADoctor() {
        when(authClient.getUser(7L)).thenReturn(new AuthUser(7L, "hasta@example.com", Role.PATIENT));

        assertThatThrownBy(() -> doctorService.create(
                new CreateDoctorRequest(7L, 3L, "Ayşe", "Yılmaz", "Uzm. Dr.")))
                .isInstanceOf(InvalidDoctorAccountException.class)
                .hasMessage("Bu kullanıcı doktor hesabı değil");

        verifyNoInteractions(doctorRepository, departmentRepository);
    }

    @Test
    void create_throwsUnavailableWhenAuthServiceIsDown() {
        ResourceAccessException down = new ResourceAccessException("Connection refused");
        when(authClient.getUser(7L)).thenThrow(down);

        assertThatThrownBy(() -> doctorService.create(
                new CreateDoctorRequest(7L, 3L, "Ayşe", "Yılmaz", "Uzm. Dr.")))
                .isInstanceOf(AuthServiceUnavailableException.class)
                .hasCause(down)
                .hasMessageNotContaining("Connection refused");   // internal detail stays in the log

        verifyNoInteractions(doctorRepository, departmentRepository);
    }

    @Test
    void create_throwsUnavailableWhenAuthServiceFails() {
        when(authClient.getUser(7L)).thenThrow(HttpServerErrorException.create(
                HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error", null, null, null));

        assertThatThrownBy(() -> doctorService.create(
                new CreateDoctorRequest(7L, 3L, "Ayşe", "Yılmaz", "Uzm. Dr.")))
                .isInstanceOf(AuthServiceUnavailableException.class);

        verify(doctorRepository, never()).save(any());
    }
}
