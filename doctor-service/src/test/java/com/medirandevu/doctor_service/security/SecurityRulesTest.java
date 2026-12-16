package com.medirandevu.doctor_service.security;

import com.medirandevu.doctor_service.dto.PageResponse;
import com.medirandevu.doctor_service.config.GlobalExceptionHandler;
import com.medirandevu.doctor_service.config.SecurityConfig;
import com.medirandevu.doctor_service.controller.DepartmentController;
import com.medirandevu.doctor_service.controller.DoctorController;
import com.medirandevu.doctor_service.service.interfaces.DepartmentService;
import com.medirandevu.doctor_service.service.interfaces.DoctorService;
import com.medirandevu.doctor_service.service.interfaces.ScheduleService;
import com.medirandevu.doctor_service.service.interfaces.TimeOffService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks URL rules and @PreAuthorize role checks with the gateway's identity headers.
 */
@WebMvcTest(controllers = {DoctorController.class, DepartmentController.class})
@Import({SecurityConfig.class, GatewayHeaderAuthFilter.class, GlobalExceptionHandler.class})
class SecurityRulesTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean DoctorService doctorService;
    @MockitoBean ScheduleService scheduleService;
    @MockitoBean TimeOffService timeOffService;
    @MockitoBean DepartmentService departmentService;

    private static final String DEPARTMENT_JSON = "{\"name\":\"Kardiyoloji\"}";
    private static final String UPDATE_DOCTOR_JSON =
            "{\"departmentId\":3,\"firstName\":\"Ayşe\",\"lastName\":\"Yılmaz\",\"title\":\"Uzm. Dr.\",\"active\":false}";

    @Test
    void publicListingNeedsNoIdentity() throws Exception {
        when(doctorService.getAll(any(), any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 5, 0, 0));

        mockMvc.perform(get("/api/doctors")).andExpect(status().isOk());
    }

    @Test
    void meWithoutIdentityIs401() throws Exception {
        mockMvc.perform(get("/api/doctors/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void meUsesTheUserIdFromTheHeader() throws Exception {
        mockMvc.perform(get("/api/doctors/me")
                        .header("X-User-Id", "7")
                        .header("X-User-Role", "DOCTOR"))
                .andExpect(status().isOk());

        verify(doctorService).getByUserId(7L);
    }

    @Test
    void meWithWrongRoleIs403() throws Exception {
        mockMvc.perform(get("/api/doctors/me")
                        .header("X-User-Id", "7")
                        .header("X-User-Role", "PATIENT"))
                .andExpect(status().isForbidden());
    }

    @Test
    void createDepartmentWithoutIdentityIs401() throws Exception {
        mockMvc.perform(post("/api/departments")
                        .contentType(MediaType.APPLICATION_JSON).content(DEPARTMENT_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createDepartmentAsPatientIs403() throws Exception {
        mockMvc.perform(post("/api/departments")
                        .header("X-User-Id", "5")
                        .header("X-User-Role", "PATIENT")
                        .contentType(MediaType.APPLICATION_JSON).content(DEPARTMENT_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    void createDepartmentAsAdminIsAllowed() throws Exception {
        mockMvc.perform(post("/api/departments")
                        .header("X-User-Id", "1")
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON).content(DEPARTMENT_JSON))
                .andExpect(status().isCreated());
    }

    // ---------- PUT /api/doctors/{id}: admin only ----------

    @Test
    void updateDoctorAsDoctorIs403() throws Exception {
        // A doctor must not be able to edit or deactivate another doctor's profile
        mockMvc.perform(put("/api/doctors/2")
                        .header("X-User-Id", "7")
                        .header("X-User-Role", "DOCTOR")
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE_DOCTOR_JSON))
                .andExpect(status().isForbidden());
        verifyNoInteractions(doctorService);
    }

    @Test
    void updateDoctorWithoutIdentityIs401() throws Exception {
        mockMvc.perform(put("/api/doctors/2")
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE_DOCTOR_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void updateDoctorAsAdminIsAllowed() throws Exception {
        mockMvc.perform(put("/api/doctors/2")
                        .header("X-User-Id", "1")
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE_DOCTOR_JSON))
                .andExpect(status().isOk());
        verify(doctorService).update(any(), any());
    }

    // ---------- GET /api/doctors/all: admin only, unlike the public GET /api/doctors/** ----------

    @Test
    void allDoctorsWithoutIdentityIs401() throws Exception {
        mockMvc.perform(get("/api/doctors/all")).andExpect(status().isUnauthorized());
    }

    @Test
    void allDoctorsAsDoctorIs403() throws Exception {
        mockMvc.perform(get("/api/doctors/all")
                        .header("X-User-Id", "7")
                        .header("X-User-Role", "DOCTOR"))
                .andExpect(status().isForbidden());
    }

    @Test
    void allDoctorsAsAdminIsAllowed() throws Exception {
        when(doctorService.getAllForAdmin(any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 5, 0, 0));

        mockMvc.perform(get("/api/doctors/all")
                        .header("X-User-Id", "1")
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk());
        verify(doctorService).getAllForAdmin(any(), any());
    }

    // ---------- /api/doctors/me/time-off: the logged-in doctor only ----------

    private static final String TIME_OFF_JSON = "{\"from\":\"2099-01-05\"}";

    @Test
    void timeOffWithoutIdentityIs401() throws Exception {
        // Unlike the public GET /api/doctors/**, this GET needs a caller
        mockMvc.perform(get("/api/doctors/me/time-off")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/doctors/me/time-off")
                        .contentType(MediaType.APPLICATION_JSON).content(TIME_OFF_JSON))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/doctors/me/time-off/2099-01-05")).andExpect(status().isUnauthorized());
        verifyNoInteractions(timeOffService);
    }

    @Test
    void timeOffAsPatientOrAdminIs403() throws Exception {
        for (String role : List.of("PATIENT", "ADMIN")) {
            mockMvc.perform(get("/api/doctors/me/time-off")
                            .header("X-User-Id", "5").header("X-User-Role", role))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/doctors/me/time-off")
                            .header("X-User-Id", "5").header("X-User-Role", role)
                            .contentType(MediaType.APPLICATION_JSON).content(TIME_OFF_JSON))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/doctors/me/time-off/2099-01-05")
                            .header("X-User-Id", "5").header("X-User-Role", role))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(timeOffService);
    }

    @Test
    void timeOffAsDoctorUsesTheUserIdFromTheHeader() throws Exception {
        mockMvc.perform(get("/api/doctors/me/time-off")
                        .header("X-User-Id", "7").header("X-User-Role", "DOCTOR"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/doctors/me/time-off")
                        .header("X-User-Id", "7").header("X-User-Role", "DOCTOR")
                        .contentType(MediaType.APPLICATION_JSON).content(TIME_OFF_JSON))
                .andExpect(status().isCreated());
        mockMvc.perform(delete("/api/doctors/me/time-off/2099-01-05")
                        .header("X-User-Id", "7").header("X-User-Role", "DOCTOR"))
                .andExpect(status().isNoContent());

        verify(timeOffService).getMyTimeOff(7L);
        verify(timeOffService).addMyTimeOff(eq(7L), any());
        verify(timeOffService).removeMyTimeOff(7L, java.time.LocalDate.of(2099, 1, 5));
    }
}
