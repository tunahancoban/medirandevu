package com.medirandevu.appointment.controller;

import com.medirandevu.common.error.ResourceNotFoundException;
import com.medirandevu.appointment.entity.CancelledBy;
import com.medirandevu.appointment.dto.AppointmentSearch;
import com.medirandevu.appointment.config.GlobalExceptionHandler;
import com.medirandevu.appointment.config.SecurityConfig;
import com.medirandevu.appointment.dto.AppointmentResponse;
import com.medirandevu.appointment.dto.AvailableSlotResponse;
import com.medirandevu.appointment.dto.CreateAppointmentRequest;
import com.medirandevu.appointment.entity.AppointmentStatus;
import com.medirandevu.appointment.exception.*;
import com.medirandevu.appointment.services.interfaces.AppointmentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Controller + real security rules (gateway headers, @PreAuthorize) + GlobalExceptionHandler,
 * with the service mocked.
 */
@WebMvcTest(AppointmentController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AppointmentControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean AppointmentService appointmentService;

    private static final LocalDateTime START = LocalDateTime.of(2099, 1, 5, 9, 0);
    private static final AppointmentResponse BOOKED =
            new AppointmentResponse(5L, 1L, 10L, START, START.plusMinutes(30), AppointmentStatus.BOOKED, null);
    private static final String BODY = "{\"doctorId\":1,\"start\":\"2099-01-05T09:00\"}";

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, long userId, String role) {
        return request.header("X-User-Id", String.valueOf(userId)).header("X-User-Role", role);
    }

    private static MockHttpServletRequestBuilder postBooking() {
        return post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(BODY);
    }

    // ---------- POST /api/appointments ----------

    @Test
    void book_patientGets201AndPatientIdComesFromHeader() throws Exception {
        when(appointmentService.book(10L, new CreateAppointmentRequest(1L, START))).thenReturn(BOOKED);

        mockMvc.perform(as(postBooking(), 10, "PATIENT"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.status").value("BOOKED"));
    }

    @Test
    void book_withoutIdentityIs401() throws Exception {
        mockMvc.perform(postBooking()).andExpect(status().isUnauthorized());
        verifyNoInteractions(appointmentService);
    }

    @Test
    void book_doctorIs403() throws Exception {
        mockMvc.perform(as(postBooking(), 4, "DOCTOR")).andExpect(status().isForbidden());
        verifyNoInteractions(appointmentService);
    }

    @Test
    void book_pastStartIs400() throws Exception {
        mockMvc.perform(as(post("/api/appointments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"doctorId\":1,\"start\":\"2020-01-01T09:00\"}"), 10, "PATIENT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.start").exists());
        verifyNoInteractions(appointmentService);
    }

    @Test
    void book_invalidSlotIs422WithReason() throws Exception {
        when(appointmentService.book(eq(10L), any())).thenThrow(new SlotNotAvailableException("Doktor aktif değil"));

        mockMvc.perform(as(postBooking(), 10, "PATIENT"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Doktor aktif değil"));
    }

    @Test
    void book_takenSlotIs409() throws Exception {
        when(appointmentService.book(eq(10L), any())).thenThrow(new SlotAlreadyBookedException("Bu saat dolu"));

        mockMvc.perform(as(postBooking(), 10, "PATIENT"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Bu saat dolu"));
    }

    @Test
    void book_doctorServiceDownIs503() throws Exception {
        when(appointmentService.book(eq(10L), any()))
                .thenThrow(new DoctorServiceUnavailableException(new RuntimeException("timeout")));

        mockMvc.perform(as(postBooking(), 10, "PATIENT")).andExpect(status().isServiceUnavailable());
    }

    // GlobalExceptionHandler overrides the shared DataIntegrity handler of BaseExceptionHandler
    // without repeating @ExceptionHandler: these two prove Spring still routes to the override.
    @Test
    void book_overlapConstraintReachingTheHandlerIsSlotAlreadyBooked() throws Exception {
        when(appointmentService.book(eq(10L), any())).thenThrow(new DataIntegrityViolationException("insert",
                new SQLException("conflicting key value violates exclusion constraint \"ex_doctor_no_overlap\"")));

        mockMvc.perform(as(postBooking(), 10, "PATIENT"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Slot already booked"));
    }

    @Test
    void book_otherConstraintKeepsTheSharedConflictAnswer() throws Exception {
        when(appointmentService.book(eq(10L), any())).thenThrow(new DataIntegrityViolationException("insert",
                new SQLException("violates check constraint \"chk_appointment_time\"")));

        mockMvc.perform(as(postBooking(), 10, "PATIENT"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("Kayıt mevcut verilerle çakışıyor"));
    }

    // ---------- GET /api/appointments/me ----------

    @Test
    void me_returnsOwnAppointments() throws Exception {
        when(appointmentService.getMyAppointments(10L)).thenReturn(List.of(BOOKED));

        mockMvc.perform(as(get("/api/appointments/me"), 10, "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5));
    }

    @Test
    void me_withoutIdentityIs401() throws Exception {
        mockMvc.perform(get("/api/appointments/me")).andExpect(status().isUnauthorized());
    }

    // ---------- PATCH /api/appointments/{id}/cancel ----------

    @Test
    void cancel_patientIsPassedAsPatient() throws Exception {
        when(appointmentService.cancel(5L, 10L, CancelledBy.PATIENT)).thenReturn(BOOKED);

        mockMvc.perform(as(patch("/api/appointments/5/cancel"), 10, "PATIENT")).andExpect(status().isOk());

        verify(appointmentService).cancel(5L, 10L, CancelledBy.PATIENT);
    }

    @Test
    void cancel_adminIsPassedAsAdmin() throws Exception {
        when(appointmentService.cancel(5L, 1L, CancelledBy.ADMIN)).thenReturn(BOOKED);

        mockMvc.perform(as(patch("/api/appointments/5/cancel"), 1, "ADMIN")).andExpect(status().isOk());

        verify(appointmentService).cancel(5L, 1L, CancelledBy.ADMIN);
    }

    @Test
    void cancel_doctorIsPassedAsDoctor() throws Exception {
        when(appointmentService.cancel(5L, 4L, CancelledBy.DOCTOR))
                .thenReturn(new AppointmentResponse(5L, 1L, 10L, START, START.plusMinutes(30),
                        AppointmentStatus.CANCELLED, CancelledBy.DOCTOR));

        mockMvc.perform(as(patch("/api/appointments/5/cancel"), 4, "DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledBy").value("DOCTOR"));

        verify(appointmentService).cancel(5L, 4L, CancelledBy.DOCTOR);
    }

    @Test
    void cancel_unknownRoleIs403() throws Exception {
        mockMvc.perform(as(patch("/api/appointments/5/cancel"), 9, "NURSE")).andExpect(status().isForbidden());
        verifyNoInteractions(appointmentService);
    }

    @Test
    void cancel_withoutIdentityIs401() throws Exception {
        mockMvc.perform(patch("/api/appointments/5/cancel")).andExpect(status().isUnauthorized());
        verifyNoInteractions(appointmentService);
    }

    @Test
    void cancel_notCancellableIs409() throws Exception {
        when(appointmentService.cancel(5L, 10L, CancelledBy.PATIENT))
                .thenThrow(new AppointmentNotCancellableException("Randevu zaten iptal edilmiş"));

        mockMvc.perform(as(patch("/api/appointments/5/cancel"), 10, "PATIENT")).andExpect(status().isConflict());
    }

    @Test
    void cancel_missingOrSomeoneElsesIs404() throws Exception {
        when(appointmentService.cancel(5L, 10L, CancelledBy.PATIENT)).thenThrow(new ResourceNotFoundException("Randevu bulunamadı: 5"));

        mockMvc.perform(as(patch("/api/appointments/5/cancel"), 10, "PATIENT")).andExpect(status().isNotFound());
    }

    // ---------- GET /api/appointments/doctor/me ----------

    @Test
    void doctorMe_usesDoctorUserIdFromHeader() throws Exception {
        when(appointmentService.getDoctorAppointments(4L, null)).thenReturn(List.of(BOOKED));

        mockMvc.perform(as(get("/api/appointments/doctor/me"), 4, "DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5));
    }

    @Test
    void doctorMe_passesOptionalDate() throws Exception {
        LocalDate date = LocalDate.of(2099, 1, 5);
        when(appointmentService.getDoctorAppointments(4L, date)).thenReturn(List.of());

        mockMvc.perform(as(get("/api/appointments/doctor/me").param("date", "2099-01-05"), 4, "DOCTOR"))
                .andExpect(status().isOk());
        verify(appointmentService).getDoctorAppointments(4L, date);
    }

    @Test
    void doctorMe_patientIs403() throws Exception {
        mockMvc.perform(as(get("/api/appointments/doctor/me"), 10, "PATIENT")).andExpect(status().isForbidden());
        verifyNoInteractions(appointmentService);
    }

    // ---------- GET /api/appointments/availability ----------

    @Test
    void availability_isPublicAndParsesIsoDate() throws Exception {
        LocalDate date = LocalDate.of(2099, 1, 5);
        when(appointmentService.getAvailability(1L, date))
                .thenReturn(List.of(new AvailableSlotResponse(START, START.plusMinutes(30))));

        mockMvc.perform(get("/api/appointments/availability").param("doctorId", "1").param("date", "2099-01-05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].start").value("2099-01-05T09:00:00"));
    }

    @Test
    void availability_missingDateIs400() throws Exception {
        mockMvc.perform(get("/api/appointments/availability").param("doctorId", "1"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(appointmentService);
    }

    @Test
    void availability_inactiveDoctorIs409WithItsOwnTitle() throws Exception {
        when(appointmentService.getAvailability(1L, LocalDate.of(2099, 1, 5)))
                .thenThrow(new DoctorInactiveException());

        mockMvc.perform(get("/api/appointments/availability").param("doctorId", "1").param("date", "2099-01-05"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Doctor inactive"))
                .andExpect(jsonPath("$.detail").value("Doktor aktif değil, şu an randevu verilemiyor"));
    }

    // ---------- GET /api/appointments (admin search) ----------

    @Test
    void search_adminGetsFilteredList() throws Exception {
        when(appointmentService.search(any())).thenReturn(List.of(BOOKED));

        mockMvc.perform(as(get("/api/appointments")
                        .param("from", "2099-01-01").param("to", "2099-01-31")
                        .param("doctorId", "1").param("patientId", "10").param("status", "BOOKED"), 1, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5));

        verify(appointmentService).search(new AppointmentSearch(
                LocalDate.of(2099, 1, 1), LocalDate.of(2099, 1, 31), 1L, 10L, AppointmentStatus.BOOKED));
    }

    @Test
    void search_withoutFiltersPassesNulls() throws Exception {
        when(appointmentService.search(any())).thenReturn(List.of());

        mockMvc.perform(as(get("/api/appointments"), 1, "ADMIN")).andExpect(status().isOk());

        verify(appointmentService).search(new AppointmentSearch(null, null, null, null, null));
    }

    @Test
    void search_patientAndDoctorAre403() throws Exception {
        mockMvc.perform(as(get("/api/appointments"), 10, "PATIENT")).andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/appointments"), 4, "DOCTOR")).andExpect(status().isForbidden());
        verifyNoInteractions(appointmentService);
    }

    @Test
    void search_withoutIdentityIs401() throws Exception {
        mockMvc.perform(get("/api/appointments")).andExpect(status().isUnauthorized());
    }

    @Test
    void search_invalidRangeIs400() throws Exception {
        when(appointmentService.search(any()))
                .thenThrow(new InvalidDateRangeException("Bitiş tarihi başlangıçtan önce olamaz"));

        mockMvc.perform(as(get("/api/appointments").param("from", "2099-02-01").param("to", "2099-01-01"), 1, "ADMIN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid date range"));
    }

    @Test
    void search_unknownStatusIs400() throws Exception {
        mockMvc.perform(as(get("/api/appointments").param("status", "DELETED"), 1, "ADMIN"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(appointmentService);
    }
}
