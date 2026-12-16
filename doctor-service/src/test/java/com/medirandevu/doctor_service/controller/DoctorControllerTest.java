package com.medirandevu.doctor_service.controller;

import com.medirandevu.common.web.PageRequests;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.PageRequest;
import com.medirandevu.doctor_service.config.GlobalExceptionHandler;
import com.medirandevu.doctor_service.dto.*;
import com.medirandevu.doctor_service.exception.AuthServiceUnavailableException;
import com.medirandevu.common.error.DuplicateResourceException;
import com.medirandevu.doctor_service.exception.InvalidDoctorAccountException;
import org.springframework.web.client.ResourceAccessException;
import com.medirandevu.doctor_service.exception.InvalidScheduleException;
import com.medirandevu.doctor_service.exception.DoctorProfileMissingException;
import com.medirandevu.common.error.ResourceNotFoundException;
import com.medirandevu.doctor_service.service.interfaces.DoctorService;
import com.medirandevu.doctor_service.service.interfaces.ScheduleService;
import com.medirandevu.doctor_service.service.interfaces.TimeOffService;
import com.medirandevu.doctor_service.exception.InvalidTimeOffException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tests the controller and GlobalExceptionHandler with standalone MockMvc, without a Spring context.
 * Security (@PreAuthorize) is not active at this layer.
 */
@ExtendWith(MockitoExtension.class)
class DoctorControllerTest {

    @Mock DoctorService doctorService;
    @Mock ScheduleService scheduleService;
    @Mock TimeOffService timeOffService;

    private MockMvc mockMvc;

    private static final DoctorResponse DOCTOR =
            new DoctorResponse(1L, 7L, "Ayşe", "Yılmaz", "Uzm. Dr.", 3L, "Kardiyoloji", true);

    // Mimics the JWT filter: principal name = auth-service user id
    private static final UsernamePasswordAuthenticationToken DOCTOR_AUTH =
            new UsernamePasswordAuthenticationToken("7", null, List.of());

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(new DoctorController(doctorService, scheduleService, timeOffService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    // ---------- list / get ----------

    private static PageResponse<DoctorResponse> page(DoctorResponse... doctors) {
        return new PageResponse<>(List.of(doctors), 0, 5, doctors.length, 1);
    }

    @Test
    void getDoctors_withoutParameters_usesFirstPageOf5SortedById() throws Exception {
        when(doctorService.getAll(isNull(), isNull(), any())).thenReturn(page(DOCTOR));

        mockMvc.perform(get("/api/doctors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].departmentName").value("Kardiyoloji"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));

        verify(doctorService).getAll(null, null, PageRequest.of(0, 5, Sort.by("id")));
    }

    @Test
    void getDoctors_passesFiltersPageAndSort() throws Exception {
        when(doctorService.getAll(eq(3L), eq("yıl"), any())).thenReturn(page(DOCTOR));

        mockMvc.perform(get("/api/doctors")
                        .param("departmentId", "3").param("q", "yıl")
                        .param("page", "2").param("size", "12")
                        .param("sortBy", "lastName").param("ascending", "false"))
                .andExpect(status().isOk());

        verify(doctorService).getAll(3L, "yıl", PageRequest.of(2, 12,
                Sort.by(Sort.Direction.DESC, "lastName").and(Sort.by(Sort.Direction.DESC, "id"))));
    }

    @Test
    void getDoctors_tooLargePageSizeIsCapped() throws Exception {
        when(doctorService.getAll(any(), any(), any())).thenReturn(page());

        mockMvc.perform(get("/api/doctors").param("size", "100000").param("page", "-4"))
                .andExpect(status().isOk());

        verify(doctorService).getAll(null, null, PageRequest.of(0, PageRequests.MAX_PAGE_SIZE, Sort.by("id")));
    }

    @Test
    void getDoctors_unknownSortFieldIs400() throws Exception {
        mockMvc.perform(get("/api/doctors").param("sortBy", "userId"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid parameter"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("userId")));
        verifyNoInteractions(doctorService);
    }

    @Test
    void getDoctors_onlyOfferedSortFieldsAreAccepted() throws Exception {
        // (an empty sortBy falls back to the default "id", like a missing one)
        for (String field : List.of("password", "active", "department.id", "userId")) {
            mockMvc.perform(get("/api/doctors").param("sortBy", field)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(doctorService);
    }

    @Test
    void getAllDoctors_passesSearchAndPage() throws Exception {
        when(doctorService.getAllForAdmin(eq("ayşe"), any())).thenReturn(page(DOCTOR));

        mockMvc.perform(get("/api/doctors/all").param("q", "ayşe").param("sortBy", "department"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].active").value(true));

        verify(doctorService).getAllForAdmin("ayşe", PageRequest.of(0, 5,
                Sort.by("department.name").and(Sort.by("id"))));
    }

    @Test
    void getDoctorById_returnsDoctor() throws Exception {
        when(doctorService.getById(1L)).thenReturn(DOCTOR);

        mockMvc.perform(get("/api/doctors/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Ayşe"))
                .andExpect(jsonPath("$.userId").value(7));
    }

    @Test
    void getDoctorById_returns404WhenMissing() throws Exception {
        when(doctorService.getById(99L)).thenThrow(new ResourceNotFoundException("Doktor bulunamadı: 99"));

        mockMvc.perform(get("/api/doctors/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not found"))
                .andExpect(jsonPath("$.detail").value("Doktor bulunamadı: 99"));
    }

    // ---------- schedule / slots ----------

    @Test
    void getSchedule_returnsWeeklySchedule() throws Exception {
        when(scheduleService.getSchedule(1L)).thenReturn(List.of(
                new ScheduleResponse(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0), 30, null, null)));

        mockMvc.perform(get("/api/doctors/1/schedule"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].dayOfWeek").value("MONDAY"))
                .andExpect(jsonPath("$[0].startTime").value("09:00:00"))
                .andExpect(jsonPath("$[0].slotMinutes").value(30));
    }

    @Test
    void getSlots_parsesIsoDate() throws Exception {
        LocalDate date = LocalDate.of(2026, 11, 27);
        when(scheduleService.getSlots(1L, date)).thenReturn(List.of(
                new SlotResponse(date.atTime(9, 0), date.atTime(9, 30))));

        mockMvc.perform(get("/api/doctors/1/slots").param("date", "2026-11-27"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].start").value("2026-11-27T09:00:00"))
                .andExpect(jsonPath("$[0].end").value("2026-11-27T09:30:00"));
    }

    @Test
    void validateSlot_parsesIsoDateTime() throws Exception {
        LocalDateTime start = LocalDateTime.of(2026, 12, 7, 9, 0);
        when(scheduleService.validateSlot(1L, start))
                .thenReturn(SlotValidationResponse.ok(start, start.plusMinutes(30), 4L));

        mockMvc.perform(get("/api/doctors/1/slots/validate").param("start", "2026-12-07T09:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.start").value("2026-12-07T09:00:00"))
                .andExpect(jsonPath("$.end").value("2026-12-07T09:30:00"))
                .andExpect(jsonPath("$.doctorUserId").value(4));
    }

    @Test
    void validateSlot_returns400WhenStartIsDateOnly() throws Exception {
        mockMvc.perform(get("/api/doctors/1/slots/validate").param("start", "2026-12-07"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(scheduleService);
    }

    @Test
    void validateSlot_returns404ForUnknownDoctor() throws Exception {
        when(scheduleService.validateSlot(eq(99L), any()))
                .thenThrow(new ResourceNotFoundException("Doktor bulunamadı: 99"));

        mockMvc.perform(get("/api/doctors/99/slots/validate").param("start", "2026-12-07T09:00"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getSlots_returns400WhenDateMissing() throws Exception {
        mockMvc.perform(get("/api/doctors/1/slots"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Missing parameter"))
                .andExpect(jsonPath("$.detail").value("Zorunlu parametre eksik: date"));

        verifyNoInteractions(scheduleService);
    }

    @Test
    void getSlots_returns400WhenDateMalformed() throws Exception {
        mockMvc.perform(get("/api/doctors/1/slots").param("date", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid parameter"))
                .andExpect(jsonPath("$.detail").value("Parametre değeri geçersiz: date"));

        verifyNoInteractions(scheduleService);
    }

    @Test
    void getDoctorById_returns400WhenIdNotNumeric() throws Exception {
        mockMvc.perform(get("/api/doctors/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Parametre değeri geçersiz: id"));

        verifyNoInteractions(doctorService);
    }

    // ---------- create ----------

    @Test
    void createDoctor_returns201() throws Exception {
        when(doctorService.create(new CreateDoctorRequest(7L, 3L, "Ayşe", "Yılmaz", "Uzm. Dr.")))
                .thenReturn(DOCTOR);

        mockMvc.perform(post("/api/doctors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":7,"departmentId":3,"firstName":"Ayşe",
                                 "lastName":"Yılmaz","title":"Uzm. Dr."}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void createDoctor_returns400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/doctors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":-1,\"firstName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.userId").exists())
                .andExpect(jsonPath("$.errors.departmentId").exists())
                .andExpect(jsonPath("$.errors.firstName").exists())
                .andExpect(jsonPath("$.errors.lastName").exists())
                .andExpect(jsonPath("$.errors.title").exists());

        verifyNoInteractions(doctorService);
    }

    @Test
    void createDoctor_returns409WhenProfileExists() throws Exception {
        when(doctorService.create(any()))
                .thenThrow(new DuplicateResourceException("Bu kullanıcıya ait doktor profili zaten var"));

        mockMvc.perform(post("/api/doctors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":7,"departmentId":3,"firstName":"Ayşe",
                                 "lastName":"Yılmaz","title":"Uzm. Dr."}
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void createDoctor_returns422WhenUserIsNotADoctorAccount() throws Exception {
        when(doctorService.create(any()))
                .thenThrow(new InvalidDoctorAccountException("Bu kullanıcı doktor hesabı değil"));

        mockMvc.perform(post("/api/doctors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":7,"departmentId":3,"firstName":"Ayşe",
                                 "lastName":"Yılmaz","title":"Uzm. Dr."}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Invalid doctor account"))
                .andExpect(jsonPath("$.detail").value("Bu kullanıcı doktor hesabı değil"));
    }

    @Test
    void createDoctor_returns503WithoutInternalDetailsWhenAuthServiceIsDown() throws Exception {
        when(doctorService.create(any())).thenThrow(new AuthServiceUnavailableException(
                new ResourceAccessException("I/O error on GET request for http://localhost:8081/internal/users/7")));

        mockMvc.perform(post("/api/doctors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":7,"departmentId":3,"firstName":"Ayşe",
                                 "lastName":"Yılmaz","title":"Uzm. Dr."}
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Service unavailable"))
                .andExpect(jsonPath("$.detail").value("Kimlik servisine şu an ulaşılamıyor, lütfen tekrar deneyin"));
    }

    // ---------- /me ----------

    @Test
    void getMe_usesAuthenticationNameAsUserId() throws Exception {
        when(doctorService.getByUserId(7L)).thenReturn(DOCTOR);

        mockMvc.perform(get("/api/doctors/me").principal(DOCTOR_AUTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(7));
    }

    @Test
    void updateMySchedule_passesUserIdAndBody() throws Exception {
        WeeklyScheduleRequest expected = new WeeklyScheduleRequest(List.of(
                new ScheduleRequest(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0), 30, null, null)));
        when(scheduleService.updateMySchedule(7L, expected)).thenReturn(List.of(
                new ScheduleResponse(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0), 30, null, null)));

        mockMvc.perform(put("/api/doctors/me/schedule")
                        .principal(DOCTOR_AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"days":[{"dayOfWeek":"MONDAY","startTime":"09:00",
                                          "endTime":"12:00","slotMinutes":30}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].dayOfWeek").value("MONDAY"));
    }

    @Test
    void updateMySchedule_returns400WhenSlotMinutesOutOfRange() throws Exception {
        mockMvc.perform(put("/api/doctors/me/schedule")
                        .principal(DOCTOR_AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"days":[{"dayOfWeek":"MONDAY","startTime":"09:00",
                                          "endTime":"12:00","slotMinutes":3}]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['days[0].slotMinutes']").exists());

        verifyNoInteractions(scheduleService);
    }

    @Test
    void updateMySchedule_returns400WhenDaysMissing() throws Exception {
        mockMvc.perform(put("/api/doctors/me/schedule")
                        .principal(DOCTOR_AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.days").exists());
    }

    @Test
    void updateMySchedule_returns400OnInvalidSchedule() throws Exception {
        when(scheduleService.updateMySchedule(eq(7L), any()))
                .thenThrow(new InvalidScheduleException("MONDAY günü birden fazla kez gönderildi"));

        mockMvc.perform(put("/api/doctors/me/schedule")
                        .principal(DOCTOR_AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"days\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid schedule"))
                .andExpect(jsonPath("$.detail").value("MONDAY günü birden fazla kez gönderildi"));
    }

    @Test
    void unknownPathIs404NotServerError() throws Exception {
        mockMvc.perform(get("/api/doctors/1/unknown")).andExpect(status().isNotFound());
    }

    // ---------- /me/time-off ----------

    private static final LocalDate OFF = LocalDate.of(2099, 1, 5);

    @Test
    void getMyTimeOff_usesTheCallersUserId() throws Exception {
        when(timeOffService.getMyTimeOff(7L)).thenReturn(List.of(
                new TimeOffResponse(OFF, "Kongre"), new TimeOffResponse(OFF.plusDays(1), null)));

        mockMvc.perform(get("/api/doctors/me/time-off").principal(DOCTOR_AUTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].date").value("2099-01-05"))
                .andExpect(jsonPath("$[0].reason").value("Kongre"))
                .andExpect(jsonPath("$[1].date").value("2099-01-06"));
    }

    @Test
    void addMyTimeOff_returns201WithTheNewlyClosedDays() throws Exception {
        when(timeOffService.addMyTimeOff(eq(7L), any())).thenReturn(List.of(new TimeOffResponse(OFF, "İzin")));

        mockMvc.perform(post("/api/doctors/me/time-off")
                        .principal(DOCTOR_AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"from\":\"2099-01-05\",\"to\":\"2099-01-07\",\"reason\":\"İzin\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].date").value("2099-01-05"));

        verify(timeOffService).addMyTimeOff(7L, new TimeOffRequest(OFF, OFF.plusDays(2), "İzin"));
    }

    @Test
    void addMyTimeOff_withoutFromIs400() throws Exception {
        mockMvc.perform(post("/api/doctors/me/time-off")
                        .principal(DOCTOR_AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"to\":\"2099-01-07\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.from").exists());
        verifyNoInteractions(timeOffService);
    }

    @Test
    void addMyTimeOff_tooLongReasonIs400() throws Exception {
        mockMvc.perform(post("/api/doctors/me/time-off")
                        .principal(DOCTOR_AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"from\":\"2099-01-05\",\"reason\":\"" + "x".repeat(201) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").exists());
        verifyNoInteractions(timeOffService);
    }

    @Test
    void addMyTimeOff_invalidDateIs400() throws Exception {
        mockMvc.perform(post("/api/doctors/me/time-off")
                        .principal(DOCTOR_AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"from\":\"2099-13-40\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(timeOffService);
    }

    @Test
    void addMyTimeOff_ruleViolationFromServiceIs400WithItsMessage() throws Exception {
        when(timeOffService.addMyTimeOff(eq(7L), any()))
                .thenThrow(new InvalidTimeOffException("Geçmiş bir tarih kapatılamaz"));

        mockMvc.perform(post("/api/doctors/me/time-off")
                        .principal(DOCTOR_AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"from\":\"2000-01-01\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid time off"))
                .andExpect(jsonPath("$.detail").value("Geçmiş bir tarih kapatılamaz"));
    }

    @Test
    void addMyTimeOff_withoutDoctorProfileIs404() throws Exception {
        when(timeOffService.addMyTimeOff(eq(7L), any()))
                .thenThrow(new DoctorProfileMissingException());

        mockMvc.perform(post("/api/doctors/me/time-off")
                        .principal(DOCTOR_AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"from\":\"2099-01-05\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void delMyTimeOff_opensTheDayFromThePathAndReturns204() throws Exception {
        mockMvc.perform(delete("/api/doctors/me/time-off/2099-01-05").principal(DOCTOR_AUTH))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(timeOffService).removeMyTimeOff(7L, OFF);
    }

    @Test
    void delMyTimeOff_invalidDateIs400() throws Exception {
        mockMvc.perform(delete("/api/doctors/me/time-off/abc").principal(DOCTOR_AUTH))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(timeOffService);
    }

    @Test
    void delMyTimeOff_withoutDateIsNotTheDeleteEndpoint() throws Exception {
        // The old DELETE /me/time-off (no date) must not exist any more
        mockMvc.perform(delete("/api/doctors/me/time-off").principal(DOCTOR_AUTH))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.title").value("Method not allowed"));
        verifyNoInteractions(timeOffService);
    }
}
