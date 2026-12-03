package com.medirandevu.doctor_service.security;

import com.medirandevu.doctor_service.config.GlobalExceptionHandler;
import com.medirandevu.doctor_service.config.SecurityConfig;
import com.medirandevu.doctor_service.controller.DepartmentController;
import com.medirandevu.doctor_service.controller.DoctorController;
import com.medirandevu.doctor_service.service.interfaces.DepartmentService;
import com.medirandevu.doctor_service.service.interfaces.DoctorService;
import com.medirandevu.doctor_service.service.interfaces.ScheduleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
    @MockitoBean DepartmentService departmentService;

    private static final String DEPARTMENT_JSON = "{\"name\":\"Kardiyoloji\"}";

    @Test
    void publicListingNeedsNoIdentity() throws Exception {
        when(doctorService.getAll(any())).thenReturn(List.of());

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
}
