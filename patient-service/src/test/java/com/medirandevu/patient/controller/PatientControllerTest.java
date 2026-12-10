package com.medirandevu.patient.controller;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.PageRequest;
import java.util.List;
import com.medirandevu.patient.config.GlobalExceptionHandler;
import com.medirandevu.patient.config.SecurityConfig;
import com.medirandevu.patient.dto.CreatePatientProfileRequest;
import com.medirandevu.patient.dto.PageResponse;
import com.medirandevu.patient.dto.PatientResponse;
import com.medirandevu.patient.entity.BloodType;
import com.medirandevu.patient.entity.Gender;
import com.medirandevu.patient.exception.DuplicateResourceException;
import com.medirandevu.patient.exception.ResourceNotFoundException;
import com.medirandevu.patient.security.GatewayHeaderAuthFilter;
import com.medirandevu.patient.services.PatientService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Controller + real security rules (gateway headers, @PreAuthorize) + GlobalExceptionHandler,
 * with the service mocked.
 */
@WebMvcTest(PatientController.class)
@Import({SecurityConfig.class, GatewayHeaderAuthFilter.class, GlobalExceptionHandler.class})
class PatientControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean PatientService patientService;

    private static final LocalDate BIRTH = LocalDate.of(1990, 5, 17);
    private static final PatientResponse PROFILE = new PatientResponse(
            3L, 10L, "Ayşe", "Yılmaz", BIRTH, Gender.FEMALE, "5551234567", BloodType.A_POSITIVE);
    private static final String BODY = """
            {"firstName":"Ayşe","lastName":"Yılmaz","birthDate":"1990-05-17",
             "gender":"FEMALE","phone":"5551234567","bloodType":"A_POSITIVE"}""";

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, long userId, String role) {
        return request.header("X-User-Id", String.valueOf(userId)).header("X-User-Role", role);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    // ---------- POST /api/patients/me ----------

    @Test
    void create_patientGets201AndUserIdComesFromHeader() throws Exception {
        when(patientService.createProfile(eq(10L), any())).thenReturn(PROFILE);

        mockMvc.perform(as(json(post("/api/patients/me"), BODY), 10, "PATIENT"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.userId").value(10));

        verify(patientService).createProfile(10L, new CreatePatientProfileRequest(
                "Ayşe", "Yılmaz", BIRTH, Gender.FEMALE, "5551234567", BloodType.A_POSITIVE));
    }

    @Test
    void create_withoutIdentityIs401() throws Exception {
        mockMvc.perform(json(post("/api/patients/me"), BODY)).andExpect(status().isUnauthorized());
        verifyNoInteractions(patientService);
    }

    @Test
    void create_doctorIs403() throws Exception {
        mockMvc.perform(as(json(post("/api/patients/me"), BODY), 4, "DOCTOR"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));
        verifyNoInteractions(patientService);
    }

    @Test
    void create_existingProfileIs409() throws Exception {
        when(patientService.createProfile(eq(10L), any()))
                .thenThrow(new DuplicateResourceException("Bu hesaba ait bir profil zaten var."));

        mockMvc.perform(as(json(post("/api/patients/me"), BODY), 10, "PATIENT"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Bu hesaba ait bir profil zaten var."));
    }

    @Test
    void create_invalidBodyIs400WithFieldErrors() throws Exception {
        String body = """
                {"firstName":"","lastName":"Yılmaz","birthDate":"1990-05-17",
                 "gender":"FEMALE","phone":"5551234567"}""";

        mockMvc.perform(as(json(post("/api/patients/me"), body), 10, "PATIENT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.firstName").exists())
                .andExpect(jsonPath("$.errors.bloodType").exists());
        verifyNoInteractions(patientService);
    }

    @Test
    void create_unknownEnumIs400() throws Exception {
        mockMvc.perform(as(json(post("/api/patients/me"), BODY.replace("FEMALE", "OTHER")), 10, "PATIENT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request"));
    }

    // ---------- GET / PUT /api/patients/me ----------

    @Test
    void getMe_patientGetsOwnProfile() throws Exception {
        when(patientService.getProfile(10L)).thenReturn(PROFILE);

        mockMvc.perform(as(get("/api/patients/me"), 10, "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Ayşe"));
    }

    @Test
    void getMe_withoutProfileIs404() throws Exception {
        when(patientService.getProfile(10L)).thenThrow(new ResourceNotFoundException("Hasta profili bulunamadı"));

        mockMvc.perform(as(get("/api/patients/me"), 10, "PATIENT"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getMe_nonNumericUserIdIsTreatedAsAnonymous() throws Exception {
        mockMvc.perform(get("/api/patients/me").header("X-User-Id", "abc").header("X-User-Role", "PATIENT"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(patientService);
    }

    @Test
    void getMe_missingRoleIsTreatedAsAnonymous() throws Exception {
        mockMvc.perform(get("/api/patients/me").header("X-User-Id", "10"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void updateMe_patientGets200() throws Exception {
        when(patientService.updateProfile(eq(10L), any())).thenReturn(PROFILE);

        mockMvc.perform(as(json(put("/api/patients/me"), BODY), 10, "PATIENT"))
                .andExpect(status().isOk());
    }

    @Test
    void updateMe_adminIs403() throws Exception {
        mockMvc.perform(as(json(put("/api/patients/me"), BODY), 1, "ADMIN"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(patientService);
    }

    // ---------- GET /api/patients/{id} ----------

    @Test
    void getById_doctorAndAdminAreAllowed() throws Exception {
        when(patientService.getById(3L)).thenReturn(PROFILE);

        mockMvc.perform(as(get("/api/patients/3"), 4, "DOCTOR")).andExpect(status().isOk());
        mockMvc.perform(as(get("/api/patients/3"), 1, "ADMIN")).andExpect(status().isOk());
    }

    @Test
    void getById_patientIs403() throws Exception {
        mockMvc.perform(as(get("/api/patients/3"), 10, "PATIENT")).andExpect(status().isForbidden());
        verifyNoInteractions(patientService);
    }

    @Test
    void getById_withoutIdentityIs401() throws Exception {
        mockMvc.perform(get("/api/patients/3")).andExpect(status().isUnauthorized());
    }

    @Test
    void getById_unknownIs404() throws Exception {
        when(patientService.getById(99L)).thenThrow(new ResourceNotFoundException("Hasta bulunamadı: 99"));

        mockMvc.perform(as(get("/api/patients/99"), 4, "DOCTOR"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Hasta bulunamadı: 99"));
    }

    @Test
    void getById_nonNumericIdIs404() throws Exception {
        // {id} only matches digits, so /api/patients/abc is simply not an address
        mockMvc.perform(as(get("/api/patients/abc"), 4, "DOCTOR"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(patientService);
    }

    // ---------- GET /api/patients/by-user/{userId} ----------

    @Test
    void byUser_doctorAndAdminAreAllowed() throws Exception {
        when(patientService.getByUserId(10L)).thenReturn(PROFILE);

        mockMvc.perform(as(get("/api/patients/by-user/10"), 4, "DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Ayşe"));
        mockMvc.perform(as(get("/api/patients/by-user/10"), 1, "ADMIN")).andExpect(status().isOk());
    }

    @Test
    void byUser_patientIs403() throws Exception {
        mockMvc.perform(as(get("/api/patients/by-user/11"), 10, "PATIENT")).andExpect(status().isForbidden());
        verifyNoInteractions(patientService);
    }

    @Test
    void byUser_withoutProfileIs404() throws Exception {
        when(patientService.getByUserId(99L)).thenThrow(new ResourceNotFoundException("yok"));
        mockMvc.perform(as(get("/api/patients/by-user/99"), 4, "DOCTOR")).andExpect(status().isNotFound());
    }

    // ---------- GET /api/patients (admin search) ----------

    @Test
    void search_adminGetsThePageWithTotals() throws Exception {
        when(patientService.search(eq("yıl"), any())).thenReturn(new PageResponse<>(List.of(PROFILE), 1, 10, 11, 2));

        mockMvc.perform(as(get("/api/patients").param("q", "yıl")
                        .param("page", "1").param("size", "10")
                        .param("sortBy", "lastName").param("ascending", "false"), 1, "ADMIN"))
                .andExpect(status().isOk())
                // the shape the frontend reads: content + page/size/totalElements/totalPages
                .andExpect(jsonPath("$.content[0].id").value(3))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.totalElements").value(11))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.pageable").doesNotExist());

        verify(patientService).search("yıl", PageRequest.of(1, 10,
                Sort.by(Sort.Direction.DESC, "lastName").and(Sort.by(Sort.Direction.DESC, "id"))));
    }

    @Test
    void search_defaultsToFirstPageOf5SortedById() throws Exception {
        when(patientService.search(any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 5, 0, 0));

        mockMvc.perform(as(get("/api/patients"), 1, "ADMIN")).andExpect(status().isOk());

        verify(patientService).search(null, PageRequest.of(0, 5, Sort.by("id")));
    }

    @Test
    void search_keepsPageAndSizeInRange() throws Exception {
        when(patientService.search(any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 5, 0, 0));

        mockMvc.perform(as(get("/api/patients").param("page", "-2").param("size", "100000"), 1, "ADMIN"))
                .andExpect(status().isOk());

        verify(patientService).search(null, PageRequest.of(0, PatientController.MAX_PAGE_SIZE, Sort.by("id")));
    }

    @Test
    void search_sortsByBirthDate() throws Exception {
        when(patientService.search(any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 5, 0, 0));

        mockMvc.perform(as(get("/api/patients").param("sortBy", "birthDate"), 1, "ADMIN")).andExpect(status().isOk());

        verify(patientService).search(null, PageRequest.of(0, 5, Sort.by("birthDate").and(Sort.by("id"))));
    }

    @Test
    void search_fieldsPatientsDoNotHaveAre400NotServerError() throws Exception {
        // title / department belong to doctors; userId and phone are not offered for sorting
        for (String field : List.of("title", "department", "userId", "phone", "password")) {
            mockMvc.perform(as(get("/api/patients").param("sortBy", field), 1, "ADMIN"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.title").value("Invalid parameter"))
                    .andExpect(jsonPath("$.detail").value("Geçersiz sıralama alanı: " + field));
        }
        verifyNoInteractions(patientService);
    }

    @Test
    void search_doctorAndPatientAre403() throws Exception {
        mockMvc.perform(as(get("/api/patients"), 4, "DOCTOR")).andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/patients"), 10, "PATIENT")).andExpect(status().isForbidden());
        verifyNoInteractions(patientService);
    }

    // ---------- PUT /api/patients/{id} (admin edit) ----------

    @Test
    void updateById_adminGets200() throws Exception {
        when(patientService.updateById(eq(3L), any())).thenReturn(PROFILE);

        mockMvc.perform(as(json(put("/api/patients/3"), BODY), 1, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3));
    }

    @Test
    void updateById_doctorAndPatientAre403() throws Exception {
        mockMvc.perform(as(json(put("/api/patients/3"), BODY), 4, "DOCTOR")).andExpect(status().isForbidden());
        mockMvc.perform(as(json(put("/api/patients/3"), BODY), 10, "PATIENT")).andExpect(status().isForbidden());
        verifyNoInteractions(patientService);
    }

    @Test
    void updateById_invalidBodyIs400() throws Exception {
        mockMvc.perform(as(json(put("/api/patients/3"), BODY.replace("\"Ayşe\"", "\"\"")), 1, "ADMIN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.firstName").exists());
        verifyNoInteractions(patientService);
    }

    @Test
    void putMe_stillGoesToOwnProfileNotToUpdateById() throws Exception {
        when(patientService.updateProfile(eq(10L), any())).thenReturn(PROFILE);

        mockMvc.perform(as(json(put("/api/patients/me"), BODY), 10, "PATIENT")).andExpect(status().isOk());

        verify(patientService).updateProfile(eq(10L), any());
        verify(patientService, never()).updateById(any(), any());
    }
}
