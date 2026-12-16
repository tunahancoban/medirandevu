package com.medirandevu.appointment.services.classes;

import com.medirandevu.common.error.ResourceNotFoundException;
import com.medirandevu.appointment.entity.CancelledBy;
import com.medirandevu.appointment.dto.AppointmentSearch;
import com.medirandevu.appointment.client.DoctorClient;
import com.medirandevu.appointment.client.SlotValidationResponse;
import com.medirandevu.appointment.dto.AppointmentResponse;
import com.medirandevu.appointment.dto.AvailableSlotResponse;
import com.medirandevu.appointment.dto.CreateAppointmentRequest;
import com.medirandevu.appointment.entity.Appointment;
import com.medirandevu.appointment.entity.AppointmentStatus;
import com.medirandevu.appointment.exception.*;
import com.medirandevu.appointment.repository.AppointmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.sql.SQLException;
import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");
    // Fixed "now": Thursday 2026-12-03 10:10 Istanbul
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 10, 10);
    private static final Clock CLOCK = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);
    private static final LocalDateTime START = MONDAY.atTime(9, 0);
    private static final LocalDateTime END = MONDAY.atTime(9, 30);

    @Mock AppointmentRepository appointmentRepository;
    @Mock DoctorClient doctorClient;

    private AppointmentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AppointmentServiceImpl(appointmentRepository, doctorClient, CLOCK);
    }

    private static Appointment appointment(Long id, Long patientId, LocalDateTime start, LocalDateTime end) {
        return Appointment.builder().id(id).patientId(patientId).doctorId(1L).doctorUserId(4L)
                .startTime(start).endTime(end).createdAt(NOW).build();
    }

    // ---------- book ----------

    @Test
    void book_savesWithTimesFromDoctorServiceAndReturnsIt() {
        when(doctorClient.validateSlot(1L, START)).thenReturn(new SlotValidationResponse(true, START, END, null, 4L));
        when(appointmentRepository.saveAndFlush(any())).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            a.setId(42L);
            return a;
        });

        AppointmentResponse result = service.book(10L, new CreateAppointmentRequest(1L, START));

        ArgumentCaptor<Appointment> captor = ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).saveAndFlush(captor.capture());
        Appointment saved = captor.getValue();
        assertThat(saved.getPatientId()).isEqualTo(10L);
        assertThat(saved.getDoctorUserId()).isEqualTo(4L);     // from doctor-service, for /doctor/me
        assertThat(saved.getEndTime()).isEqualTo(END);          // end comes from doctor-service
        assertThat(saved.getStatus()).isEqualTo(AppointmentStatus.BOOKED);
        assertThat(saved.getCreatedAt()).isEqualTo(NOW);         // from the injected clock

        assertThat(result).isEqualTo(new AppointmentResponse(42L, 1L, 10L, START, END, AppointmentStatus.BOOKED, null));
    }

    @Test
    void book_invalidSlotIs422WithDoctorServiceReason() {
        when(doctorClient.validateSlot(1L, START))
                .thenReturn(new SlotValidationResponse(false, START, null, "Doktor aktif değil", null));

        assertThatThrownBy(() -> service.book(10L, new CreateAppointmentRequest(1L, START)))
                .isInstanceOf(SlotNotAvailableException.class)
                .hasMessage("Doktor aktif değil");
        verifyNoInteractions(appointmentRepository);
    }

    @Test
    void book_unknownDoctorIsNotFound() {
        when(doctorClient.validateSlot(1L, START))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        assertThatThrownBy(() -> service.book(10L, new CreateAppointmentRequest(1L, START)))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(appointmentRepository);
    }

    @Test
    void book_doctorServiceDownIs503() {
        when(doctorClient.validateSlot(1L, START)).thenThrow(new ResourceAccessException("Connection refused"));

        assertThatThrownBy(() -> service.book(10L, new CreateAppointmentRequest(1L, START)))
                .isInstanceOf(DoctorServiceUnavailableException.class);
    }

    @Test
    void book_doctorServiceErrorIs503() {
        when(doctorClient.validateSlot(1L, START))
                .thenThrow(HttpServerErrorException.create(HttpStatus.INTERNAL_SERVER_ERROR, "Error", null, null, null));

        assertThatThrownBy(() -> service.book(10L, new CreateAppointmentRequest(1L, START)))
                .isInstanceOf(DoctorServiceUnavailableException.class);
    }

    @Test
    void book_overlapConstraintBecomesSlotAlreadyBooked() {
        when(doctorClient.validateSlot(1L, START)).thenReturn(new SlotValidationResponse(true, START, END, null, 4L));
        when(appointmentRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("insert",
                new SQLException("conflicting key value violates exclusion constraint \"ex_doctor_no_overlap\"")));

        assertThatThrownBy(() -> service.book(10L, new CreateAppointmentRequest(1L, START)))
                .isInstanceOf(SlotAlreadyBookedException.class)
                .hasMessage("Bu saat dolu");
    }

    @Test
    void book_otherIntegrityErrorIsRethrownAsIs() {
        when(doctorClient.validateSlot(1L, START)).thenReturn(new SlotValidationResponse(true, START, END, null, 4L));
        DataIntegrityViolationException other = new DataIntegrityViolationException("insert",
                new SQLException("violates check constraint \"chk_appointment_time\""));
        when(appointmentRepository.saveAndFlush(any())).thenThrow(other);

        assertThatThrownBy(() -> service.book(10L, new CreateAppointmentRequest(1L, START))).isSameAs(other);
    }

    @Test
    void book_missingDoctorUserIdIsRejectedBeforeSaving() {
        when(doctorClient.validateSlot(1L, START)).thenReturn(new SlotValidationResponse(true, START, END, null, null));

        assertThatThrownBy(() -> service.book(10L, new CreateAppointmentRequest(1L, START)))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(appointmentRepository);
    }

    // ---------- getMyAppointments ----------

    @Test
    void getMyAppointments_mapsRepositoryResult() {
        when(appointmentRepository.findAllByPatientIdOrderByStartTimeDesc(10L))
                .thenReturn(List.of(appointment(5L, 10L, START, END)));

        assertThat(service.getMyAppointments(10L)).containsExactly(
                new AppointmentResponse(5L, 1L, 10L, START, END, AppointmentStatus.BOOKED, null));
    }

    // ---------- cancel ----------

    @Test
    void cancel_ownFutureAppointment() {
        Appointment a = appointment(5L, 10L, START, END);
        when(appointmentRepository.findById(5L)).thenReturn(Optional.of(a));

        AppointmentResponse result = service.cancel(5L, 10L, CancelledBy.PATIENT);

        assertThat(result.status()).isEqualTo(AppointmentStatus.CANCELLED);
        assertThat(a.getCancelledAt()).isEqualTo(NOW);
    }

    @Test
    void cancel_recordsWhoCancelled() {
        Appointment a = appointment(5L, 10L, START, END);
        when(appointmentRepository.findById(5L)).thenReturn(Optional.of(a));

        assertThat(service.cancel(5L, 10L, CancelledBy.PATIENT).cancelledBy()).isEqualTo(CancelledBy.PATIENT);
        assertThat(a.getCancelledBy()).isEqualTo(CancelledBy.PATIENT);
    }

    @Test
    void cancel_doctorCanCancelAnAppointmentWithThem() {
        // appointment(...) books with doctorUserId 4
        Appointment a = appointment(5L, 10L, START, END);
        when(appointmentRepository.findById(5L)).thenReturn(Optional.of(a));

        AppointmentResponse result = service.cancel(5L, 4L, CancelledBy.DOCTOR);

        assertThat(result.status()).isEqualTo(AppointmentStatus.CANCELLED);
        assertThat(result.cancelledBy()).isEqualTo(CancelledBy.DOCTOR);
        assertThat(a.getCancelledAt()).isEqualTo(NOW);
    }

    @Test
    void cancel_doctorCannotCancelAnotherDoctorsAppointment() {
        Appointment a = appointment(5L, 10L, START, END);
        when(appointmentRepository.findById(5L)).thenReturn(Optional.of(a));

        assertThatThrownBy(() -> service.cancel(5L, 5L, CancelledBy.DOCTOR))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(a.getStatus()).isEqualTo(AppointmentStatus.BOOKED);
    }

    @Test
    void cancel_doctorIsNotMatchedByPatientId() {
        // Role decides which id is compared: as DOCTOR, user 10 (the patient here) is not the doctor
        when(appointmentRepository.findById(5L)).thenReturn(Optional.of(appointment(5L, 10L, START, END)));

        assertThatThrownBy(() -> service.cancel(5L, 10L, CancelledBy.DOCTOR))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void cancel_patientIsNotMatchedByDoctorUserId() {
        when(appointmentRepository.findById(5L)).thenReturn(Optional.of(appointment(5L, 10L, START, END)));

        assertThatThrownBy(() -> service.cancel(5L, 4L, CancelledBy.PATIENT))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void cancel_doctorCannotCancelAStartedAppointment() {
        Appointment a = appointment(5L, 10L, NOW.toLocalDate().atTime(10, 0), NOW.toLocalDate().atTime(10, 30));
        when(appointmentRepository.findById(5L)).thenReturn(Optional.of(a));

        assertThatThrownBy(() -> service.cancel(5L, 4L, CancelledBy.DOCTOR))
                .isInstanceOf(AppointmentNotCancellableException.class);
    }

    @Test
    void cancel_someoneElsesAppointmentLooksMissing() {
        when(appointmentRepository.findById(5L)).thenReturn(Optional.of(appointment(5L, 10L, START, END)));

        assertThatThrownBy(() -> service.cancel(5L, 99L, CancelledBy.PATIENT))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void cancel_adminCanCancelAnyAppointment() {
        when(appointmentRepository.findById(5L)).thenReturn(Optional.of(appointment(5L, 10L, START, END)));

        assertThat(service.cancel(5L, 1L, CancelledBy.ADMIN).status()).isEqualTo(AppointmentStatus.CANCELLED);
    }

    @Test
    void cancel_unknownAppointmentIsNotFound() {
        when(appointmentRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancel(5L, 10L, CancelledBy.PATIENT))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void cancel_alreadyCancelledIsRejected() {
        Appointment a = appointment(5L, 10L, START, END);
        a.cancel(NOW.minusDays(1), CancelledBy.PATIENT);
        when(appointmentRepository.findById(5L)).thenReturn(Optional.of(a));

        assertThatThrownBy(() -> service.cancel(5L, 10L, CancelledBy.PATIENT))
                .isInstanceOf(AppointmentNotCancellableException.class)
                .hasMessageContaining("zaten");
    }

    @Test
    void cancel_startedAppointmentIsRejected() {
        // started at 10:00, "now" is 10:10
        Appointment a = appointment(5L, 10L, NOW.toLocalDate().atTime(10, 0), NOW.toLocalDate().atTime(10, 30));
        when(appointmentRepository.findById(5L)).thenReturn(Optional.of(a));

        assertThatThrownBy(() -> service.cancel(5L, 10L, CancelledBy.PATIENT))
                .isInstanceOf(AppointmentNotCancellableException.class);
        assertThat(a.getStatus()).isEqualTo(AppointmentStatus.BOOKED);
    }

    // ---------- getAvailability ----------

    private static AvailableSlotResponse slot(int h, int m, int minutes) {
        LocalDateTime s = MONDAY.atTime(h, m);
        return new AvailableSlotResponse(s, s.plusMinutes(minutes));
    }

    @Test
    void getAvailability_removesBookedAndOverlappingSlots() {
        when(doctorClient.getSlots(1L, MONDAY)).thenReturn(List.of(
                slot(9, 0, 20), slot(9, 20, 20), slot(9, 40, 20), slot(10, 0, 20)));
        // One booking on the same grid (09:00) and one from an older 30-min grid (09:30-10:00)
        when(appointmentRepository.findAllByDoctorIdAndStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan(
                1L, AppointmentStatus.BOOKED, MONDAY.atStartOfDay(), MONDAY.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(
                        appointment(1L, 10L, MONDAY.atTime(9, 0), MONDAY.atTime(9, 20)),
                        appointment(2L, 11L, MONDAY.atTime(9, 30), MONDAY.atTime(10, 0))));

        // 09:20-09:40 and 09:40-10:00 overlap 09:30-10:00; 10:00 only touches it, so it stays
        assertThat(service.getAvailability(1L, MONDAY)).containsExactly(slot(10, 0, 20));
    }

    @Test
    void getAvailability_noSlotsSkipsTheDatabase() {
        when(doctorClient.getSlots(1L, MONDAY)).thenReturn(List.of());

        assertThat(service.getAvailability(1L, MONDAY)).isEmpty();
        verifyNoInteractions(appointmentRepository);
    }

    @Test
    void getAvailability_unknownDoctorIsNotFound() {
        when(doctorClient.getSlots(1L, MONDAY))
                .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        assertThatThrownBy(() -> service.getAvailability(1L, MONDAY))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getAvailability_inactiveDoctorIsDoctorInactive() {
        when(doctorClient.getSlots(1L, MONDAY))
                .thenThrow(HttpClientErrorException.create(HttpStatus.CONFLICT, "Conflict", null, null, null));

        assertThatThrownBy(() -> service.getAvailability(1L, MONDAY))
                .isInstanceOf(DoctorInactiveException.class);
        verifyNoInteractions(appointmentRepository);
    }

    // ---------- getDoctorAppointments ----------

    @Test
    void getDoctorAppointments_withoutDateReturnsUpcomingBookedFromNow() {
        when(appointmentRepository.findAllByDoctorUserIdAndStatusAndStartTimeGreaterThanEqualOrderByStartTimeAsc(
                4L, AppointmentStatus.BOOKED, NOW)).thenReturn(List.of(appointment(5L, 10L, START, END)));

        assertThat(service.getDoctorAppointments(4L, null)).extracting(AppointmentResponse::id).containsExactly(5L);
    }

    @Test
    void getDoctorAppointments_withDateReturnsThatWholeDay() {
        when(appointmentRepository.findAllByDoctorUserIdAndStartTimeGreaterThanEqualAndStartTimeLessThanOrderByStartTimeAsc(
                4L, MONDAY.atStartOfDay(), MONDAY.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(appointment(5L, 10L, START, END)));

        assertThat(service.getDoctorAppointments(4L, MONDAY)).hasSize(1);
    }

    // ---------- search (admin) ----------

    @Test
    void search_rejectsReversedRange() {
        assertThatThrownBy(() -> service.search(new AppointmentSearch(MONDAY, MONDAY.minusDays(1), null, null, null)))
                .isInstanceOf(InvalidDateRangeException.class);
        verifyNoInteractions(appointmentRepository);
    }

    @Test
    void search_rejectsTooLongRange() {
        assertThatThrownBy(() -> service.search(new AppointmentSearch(
                MONDAY, MONDAY.plusDays(AppointmentServiceImpl.MAX_SEARCH_DAYS + 1), null, null, null)))
                .isInstanceOf(InvalidDateRangeException.class)
                .hasMessageContaining(String.valueOf(AppointmentServiceImpl.MAX_SEARCH_DAYS));
    }

    @Test
    @SuppressWarnings("unchecked")
    void search_withoutDatesQueriesFromToday() {
        when(appointmentRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class),
                any(org.springframework.data.domain.Sort.class))).thenReturn(List.of(appointment(5L, 10L, START, END)));

        assertThat(service.search(new AppointmentSearch(null, null, null, null, null)))
                .extracting(AppointmentResponse::id).containsExactly(5L);
    }
}
