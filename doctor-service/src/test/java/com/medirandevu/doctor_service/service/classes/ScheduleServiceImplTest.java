package com.medirandevu.doctor_service.service.classes;

import com.medirandevu.doctor_service.dto.ScheduleRequest;
import com.medirandevu.doctor_service.dto.ScheduleResponse;
import com.medirandevu.doctor_service.dto.SlotResponse;
import com.medirandevu.doctor_service.dto.SlotValidationResponse;
import com.medirandevu.doctor_service.dto.WeeklyScheduleRequest;
import com.medirandevu.doctor_service.entity.Doctor;
import com.medirandevu.doctor_service.entity.Schedule;
import com.medirandevu.doctor_service.exception.DoctorInactiveException;
import com.medirandevu.doctor_service.exception.InvalidScheduleException;
import com.medirandevu.doctor_service.exception.ResourceNotFoundException;
import com.medirandevu.doctor_service.repository.DoctorRepository;
import com.medirandevu.doctor_service.repository.ScheduleRepository;
import com.medirandevu.doctor_service.repository.TimeOffRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.*;
import java.util.List;
import java.util.Optional;

import static java.time.DayOfWeek.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScheduleServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");
    // Fixed "now": Thursday 2026-11-26 10:10 (Istanbul), so slot results are deterministic
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 26);
    private static final Clock CLOCK = Clock.fixed(TODAY.atTime(10, 10).atZone(ZONE).toInstant(), ZONE);

    @Mock ScheduleRepository scheduleRepository;
    @Mock DoctorRepository doctorRepository;
    @Mock TimeOffRepository timeOffRepository;

    private ScheduleServiceImpl scheduleService;

    private final Doctor doctor = Doctor.builder().id(1L).userId(7L).build();

    @BeforeEach
    void setUp() {
        scheduleService = new ScheduleServiceImpl(scheduleRepository, doctorRepository, timeOffRepository, CLOCK);
    }

    private Schedule schedule(DayOfWeek day, LocalTime start, LocalTime end, int slot) {
        return Schedule.builder().doctor(doctor).dayOfWeek(day)
                .startTime(start).endTime(end).slotMinutes(slot).build();
    }

    // ---------- getSchedule ----------

    @Test
    void getSchedule_returnsDaysSortedByDayOfWeek() {
        when(doctorRepository.existsById(1L)).thenReturn(true);
        when(scheduleRepository.findAllByDoctorId(1L)).thenReturn(List.of(
                schedule(FRIDAY, LocalTime.of(9, 0), LocalTime.of(12, 0), 30),
                schedule(MONDAY, LocalTime.of(13, 0), LocalTime.of(17, 0), 20)));

        assertThat(scheduleService.getSchedule(1L)).containsExactly(
                new ScheduleResponse(MONDAY, LocalTime.of(13, 0), LocalTime.of(17, 0), 20, null, null),
                new ScheduleResponse(FRIDAY, LocalTime.of(9, 0), LocalTime.of(12, 0), 30, null, null));
    }

    @Test
    void getSchedule_throwsNotFoundForUnknownDoctor() {
        when(doctorRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> scheduleService.getSchedule(99L))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(scheduleRepository);
    }

    // ---------- updateMySchedule ----------

    @Test
    @SuppressWarnings("unchecked")
    void updateMySchedule_replacesExistingScheduleAndReturnsSorted() {
        when(doctorRepository.findByUserId(7L)).thenReturn(Optional.of(doctor));
        when(scheduleRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<ScheduleResponse> result = scheduleService.updateMySchedule(7L, new WeeklyScheduleRequest(List.of(
                new ScheduleRequest(WEDNESDAY, LocalTime.of(9, 0), LocalTime.of(12, 0), 15, null, null),
                new ScheduleRequest(MONDAY, LocalTime.of(10, 0), LocalTime.of(11, 0), 60, null, null))));

        InOrder inOrder = inOrder(scheduleRepository);
        inOrder.verify(scheduleRepository).deleteAllByDoctorId(1L);
        ArgumentCaptor<List<Schedule>> captor = ArgumentCaptor.forClass(List.class);
        inOrder.verify(scheduleRepository).saveAll(captor.capture());

        assertThat(captor.getValue()).hasSize(2)
                .allSatisfy(s -> assertThat(s.getDoctor()).isSameAs(doctor));

        assertThat(result).containsExactly(
                new ScheduleResponse(MONDAY, LocalTime.of(10, 0), LocalTime.of(11, 0), 60, null, null),
                new ScheduleResponse(WEDNESDAY, LocalTime.of(9, 0), LocalTime.of(12, 0), 15, null, null));
    }

    @Test
    void updateMySchedule_rejectsInactiveDoctorWithoutTouchingSchedule() {
        Doctor inactive = Doctor.builder().id(1L).userId(7L).active(false).build();
        when(doctorRepository.findByUserId(7L)).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> scheduleService.updateMySchedule(7L, new WeeklyScheduleRequest(List.of(
                new ScheduleRequest(MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0), 15, null, null)))))
                .isInstanceOf(DoctorInactiveException.class)
                .hasMessageContaining("aktif değil");
        verifyNoInteractions(scheduleRepository);
    }

    @Test
    void updateMySchedule_emptyListClearsSchedule() {
        when(doctorRepository.findByUserId(7L)).thenReturn(Optional.of(doctor));
        when(scheduleRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(scheduleService.updateMySchedule(7L, new WeeklyScheduleRequest(List.of()))).isEmpty();
        verify(scheduleRepository).deleteAllByDoctorId(1L);
    }

    @Test
    void updateMySchedule_throwsNotFoundWhenNoDoctorProfile() {
        when(doctorRepository.findByUserId(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> scheduleService.updateMySchedule(7L, new WeeklyScheduleRequest(List.of())))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(scheduleRepository);
    }

    @Test
    void updateMySchedule_rejectsDuplicateDay() {
        assertInvalid(List.of(
                new ScheduleRequest(MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0), 30, null, null),
                new ScheduleRequest(MONDAY, LocalTime.of(13, 0), LocalTime.of(17, 0), 30, null, null)),
                "birden fazla");
    }

    @Test
    void updateMySchedule_rejectsEndNotAfterStart() {
        assertInvalid(List.of(new ScheduleRequest(MONDAY, LocalTime.of(12, 0), LocalTime.of(12, 0), 30, null, null)),
                "bitiş saati");
        assertInvalid(List.of(new ScheduleRequest(MONDAY, LocalTime.of(12, 0), LocalTime.of(9, 0), 30, null, null)),
                "bitiş saati");
    }

    @Test
    void updateMySchedule_rejectsWorkingTimeShorterThanOneSlot() {
        assertInvalid(List.of(new ScheduleRequest(MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 20), 30, null, null)),
                "en az bir slot");
    }

    @Test
    void updateMySchedule_acceptsWorkingTimeEqualToOneSlot() {
        when(doctorRepository.findByUserId(7L)).thenReturn(Optional.of(doctor));
        when(scheduleRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(scheduleService.updateMySchedule(7L, new WeeklyScheduleRequest(List.of(
                new ScheduleRequest(MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 30), 30, null, null))))).hasSize(1);
    }

    // ---------- lunch break ----------

    private static ScheduleRequest withBreak(LocalTime breakStart, LocalTime breakEnd) {
        return new ScheduleRequest(MONDAY, LocalTime.of(9, 0), LocalTime.of(17, 0), 30, breakStart, breakEnd);
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateMySchedule_savesAndReturnsBreak() {
        when(doctorRepository.findByUserId(7L)).thenReturn(Optional.of(doctor));
        when(scheduleRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<ScheduleResponse> result = scheduleService.updateMySchedule(7L, new WeeklyScheduleRequest(List.of(
                withBreak(LocalTime.of(12, 0), LocalTime.of(13, 0)))));

        ArgumentCaptor<List<Schedule>> captor = ArgumentCaptor.forClass(List.class);
        verify(scheduleRepository).saveAll(captor.capture());
        assertThat(captor.getValue().getFirst().getBreakStart()).isEqualTo(LocalTime.of(12, 0));
        assertThat(captor.getValue().getFirst().getBreakEnd()).isEqualTo(LocalTime.of(13, 0));
        assertThat(result).containsExactly(new ScheduleResponse(MONDAY, LocalTime.of(9, 0), LocalTime.of(17, 0), 30,
                LocalTime.of(12, 0), LocalTime.of(13, 0)));
    }

    @Test
    void updateMySchedule_rejectsBreakWithOnlyOneEnd() {
        assertInvalid(List.of(withBreak(LocalTime.of(12, 0), null)), "birlikte");
        assertInvalid(List.of(withBreak(null, LocalTime.of(13, 0))), "birlikte");
    }

    @Test
    void updateMySchedule_rejectsBreakOutsideWorkingHours() {
        assertInvalid(List.of(withBreak(LocalTime.of(9, 0), LocalTime.of(10, 0))), "içinde");   // starts with the day
        assertInvalid(List.of(withBreak(LocalTime.of(8, 0), LocalTime.of(10, 0))), "içinde");
        assertInvalid(List.of(withBreak(LocalTime.of(16, 0), LocalTime.of(17, 0))), "içinde");  // ends with the day
        assertInvalid(List.of(withBreak(LocalTime.of(16, 0), LocalTime.of(18, 0))), "içinde");
    }

    @Test
    void updateMySchedule_rejectsBreakEndNotAfterStart() {
        assertInvalid(List.of(withBreak(LocalTime.of(12, 0), LocalTime.of(12, 0))), "mola bitişi");
        assertInvalid(List.of(withBreak(LocalTime.of(13, 0), LocalTime.of(12, 0))), "mola bitişi");
    }

    @Test
    void updateMySchedule_rejectsBreakLeavingNoRoomForASlot() {
        // 09:00-09:20 and 09:40-10:00 are both shorter than a 30-minute slot
        assertInvalid(List.of(new ScheduleRequest(MONDAY, LocalTime.of(9, 0), LocalTime.of(10, 0), 30,
                LocalTime.of(9, 20), LocalTime.of(9, 40))), "moladan önce veya sonra");
    }

    private void assertInvalid(List<ScheduleRequest> days, String messagePart) {
        when(doctorRepository.findByUserId(7L)).thenReturn(Optional.of(doctor));

        assertThatThrownBy(() -> scheduleService.updateMySchedule(7L, new WeeklyScheduleRequest(days)))
                .isInstanceOf(InvalidScheduleException.class)
                .hasMessageContaining(messagePart);
        verify(scheduleRepository, never()).deleteAllByDoctorId(anyLong());
        verify(scheduleRepository, never()).saveAll(anyList());
    }

    // ---------- getSlots ----------

    @Test
    void getSlots_throwsNotFoundForUnknownDoctor() {
        when(doctorRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> scheduleService.getSlots(99L, TODAY))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getSlots_throwsNotFoundForInactiveDoctor() {
        when(doctorRepository.existsById(1L)).thenReturn(true);
        when(doctorRepository.existsByIdAndActiveTrue(1L)).thenReturn(false);

        assertThatThrownBy(() -> scheduleService.getSlots(1L, TODAY))
                .isInstanceOf(DoctorInactiveException.class);
    }

    @Test
    void getSlots_returnsEmptyForPastDate() {
        when(doctorRepository.existsById(1L)).thenReturn(true);
        when(doctorRepository.existsByIdAndActiveTrue(1L)).thenReturn(true);

        assertThat(scheduleService.getSlots(1L, TODAY.minusDays(1))).isEmpty();
        verifyNoInteractions(scheduleRepository);
    }

    @Test
    void getSlots_returnsEmptyWhenDoctorDoesNotWorkThatDay() {
        when(doctorRepository.existsById(1L)).thenReturn(true);
        when(doctorRepository.existsByIdAndActiveTrue(1L)).thenReturn(true);
        when(scheduleRepository.findByDoctorIdAndDayOfWeek(1L, FRIDAY)).thenReturn(Optional.empty());

        assertThat(scheduleService.getSlots(1L, TODAY.plusDays(1))).isEmpty();
    }

    @Test
    void getSlots_futureDate_returnsAllFullSlotsAndDropsPartialTail() {
        LocalDate friday = TODAY.plusDays(1);
        when(doctorRepository.existsById(1L)).thenReturn(true);
        when(doctorRepository.existsByIdAndActiveTrue(1L)).thenReturn(true);
        when(scheduleRepository.findByDoctorIdAndDayOfWeek(1L, FRIDAY)).thenReturn(Optional.of(
                schedule(FRIDAY, LocalTime.of(9, 0), LocalTime.of(10, 10), 30)));

        assertThat(scheduleService.getSlots(1L, friday)).containsExactly(
                new SlotResponse(friday.atTime(9, 0), friday.atTime(9, 30)),
                new SlotResponse(friday.atTime(9, 30), friday.atTime(10, 0)));
    }

    @Test
    void getSlots_skipsLunchBreakAndRestartsExactlyWhenItEnds() {
        LocalDate friday = TODAY.plusDays(1);
        Schedule withBreak = schedule(FRIDAY, LocalTime.of(9, 0), LocalTime.of(15, 0), 40);
        withBreak.setBreakStart(LocalTime.of(10, 30));
        withBreak.setBreakEnd(LocalTime.of(13, 15));
        when(doctorRepository.existsById(1L)).thenReturn(true);
        when(doctorRepository.existsByIdAndActiveTrue(1L)).thenReturn(true);
        when(scheduleRepository.findByDoctorIdAndDayOfWeek(1L, FRIDAY)).thenReturn(Optional.of(withBreak));

        // Morning: 09:00-10:30 holds two 40-min slots (the 10:20 leftover is dropped);
        // afternoon starts at 13:15, not on the morning's 40-minute grid
        assertThat(scheduleService.getSlots(1L, friday)).containsExactly(
                new SlotResponse(friday.atTime(9, 0), friday.atTime(9, 40)),
                new SlotResponse(friday.atTime(9, 40), friday.atTime(10, 20)),
                new SlotResponse(friday.atTime(13, 15), friday.atTime(13, 55)),
                new SlotResponse(friday.atTime(13, 55), friday.atTime(14, 35)));
    }

    @Test
    void getSlots_today_skipsSlotsStartingAtOrBeforeNow() {
        when(doctorRepository.existsById(1L)).thenReturn(true);
        when(doctorRepository.existsByIdAndActiveTrue(1L)).thenReturn(true);
        when(scheduleRepository.findByDoctorIdAndDayOfWeek(1L, THURSDAY)).thenReturn(Optional.of(
                schedule(THURSDAY, LocalTime.of(9, 0), LocalTime.of(11, 0), 10)));

        // now = 10:10 → the 10:10 slot counts as started too (cursor.isAfter(now))
        assertThat(scheduleService.getSlots(1L, TODAY)).containsExactly(
                new SlotResponse(TODAY.atTime(10, 20), TODAY.atTime(10, 30)),
                new SlotResponse(TODAY.atTime(10, 30), TODAY.atTime(10, 40)),
                new SlotResponse(TODAY.atTime(10, 40), TODAY.atTime(10, 50)),
                new SlotResponse(TODAY.atTime(10, 50), TODAY.atTime(11, 0)));
    }

    @Test
    void getSlots_today_returnsEmptyWhenWorkingHoursAlreadyOver() {
        when(doctorRepository.existsById(1L)).thenReturn(true);
        when(doctorRepository.existsByIdAndActiveTrue(1L)).thenReturn(true);
        when(scheduleRepository.findByDoctorIdAndDayOfWeek(1L, THURSDAY)).thenReturn(Optional.of(
                schedule(THURSDAY, LocalTime.of(8, 0), LocalTime.of(10, 0), 30)));

        assertThat(scheduleService.getSlots(1L, TODAY)).isEmpty();
    }

    // ---------- validateSlot ----------

    // Friday after the fixed "now": 09:00-12:00 with 30-min slots and a 10:00-10:30 break
    private static final LocalDate FRI = TODAY.plusDays(1);

    private void activeDoctorWorkingFriday() {
        Schedule friday = schedule(FRIDAY, LocalTime.of(9, 0), LocalTime.of(12, 0), 30);
        friday.setBreakStart(LocalTime.of(10, 0));
        friday.setBreakEnd(LocalTime.of(10, 30));
        when(doctorRepository.findById(1L)).thenReturn(Optional.of(doctor));   // active, userId 7
        lenient().when(scheduleRepository.findByDoctorIdAndDayOfWeek(1L, FRIDAY)).thenReturn(Optional.of(friday));
    }

    @Test
    void validateSlot_acceptsSlotStartAndReturnsItsEnd() {
        activeDoctorWorkingFriday();

        assertThat(scheduleService.validateSlot(1L, FRI.atTime(9, 30)))
                .isEqualTo(SlotValidationResponse.ok(FRI.atTime(9, 30), FRI.atTime(10, 0), 7L));
    }

    @Test
    void validateSlot_acceptsFirstSlotAfterBreak() {
        activeDoctorWorkingFriday();

        assertThat(scheduleService.validateSlot(1L, FRI.atTime(10, 30)).valid()).isTrue();
    }

    @Test
    void validateSlot_rejectsTimeOffTheSlotGrid() {
        activeDoctorWorkingFriday();

        SlotValidationResponse result = scheduleService.validateSlot(1L, FRI.atTime(9, 10));
        assertThat(result.valid()).isFalse();
        assertThat(result.end()).isNull();
        assertThat(result.doctorUserId()).isNull();
        assertThat(result.reason()).isNotBlank();
    }

    @Test
    void validateSlot_rejectsStartInsideBreak() {
        activeDoctorWorkingFriday();

        assertThat(scheduleService.validateSlot(1L, FRI.atTime(10, 0)).valid()).isFalse();
    }

    @Test
    void validateSlot_rejectsSlotThatAlreadyStarted() {
        activeDoctorWorkingFriday();
        Schedule thursday = schedule(THURSDAY, LocalTime.of(9, 0), LocalTime.of(12, 0), 30);
        when(scheduleRepository.findByDoctorIdAndDayOfWeek(1L, THURSDAY)).thenReturn(Optional.of(thursday));

        // "now" is 10:10 today: 10:00 already started, 10:30 is still bookable
        assertThat(scheduleService.validateSlot(1L, TODAY.atTime(10, 0)).valid()).isFalse();
        assertThat(scheduleService.validateSlot(1L, TODAY.atTime(10, 30)).valid()).isTrue();
    }

    @Test
    void validateSlot_rejectsPastDay() {
        activeDoctorWorkingFriday();

        assertThat(scheduleService.validateSlot(1L, TODAY.minusDays(6).atTime(9, 0)).valid()).isFalse();
    }

    @Test
    void validateSlot_rejectsDayWithoutSchedule() {
        activeDoctorWorkingFriday();
        when(scheduleRepository.findByDoctorIdAndDayOfWeek(1L, SATURDAY)).thenReturn(Optional.empty());

        assertThat(scheduleService.validateSlot(1L, FRI.plusDays(1).atTime(9, 0)).valid()).isFalse();
    }

    @Test
    void validateSlot_inactiveDoctorIsInvalidNotNotFound() {
        when(doctorRepository.findById(1L))
                .thenReturn(Optional.of(Doctor.builder().id(1L).userId(7L).active(false).build()));

        SlotValidationResponse result = scheduleService.validateSlot(1L, FRI.atTime(9, 0));
        assertThat(result.valid()).isFalse();
        assertThat(result.reason()).contains("aktif değil");
        verifyNoInteractions(scheduleRepository);
    }

    @Test
    void validateSlot_unknownDoctorIsNotFound() {
        when(doctorRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> scheduleService.validateSlot(99L, FRI.atTime(9, 0)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- closed days (time off) ----------

    @Test
    void getSlots_returnsEmptyOnAClosedDayWithoutReadingTheSchedule() {
        when(doctorRepository.existsById(1L)).thenReturn(true);
        when(doctorRepository.existsByIdAndActiveTrue(1L)).thenReturn(true);
        when(timeOffRepository.existsByDoctorIdAndOffDate(1L, FRI)).thenReturn(true);

        assertThat(scheduleService.getSlots(1L, FRI)).isEmpty();
        verifyNoInteractions(scheduleRepository);
    }

    @Test
    void getSlots_otherDaysAreNotAffectedByAClosedDay() {
        when(doctorRepository.existsById(1L)).thenReturn(true);
        when(doctorRepository.existsByIdAndActiveTrue(1L)).thenReturn(true);
        when(timeOffRepository.existsByDoctorIdAndOffDate(1L, FRI)).thenReturn(false);
        when(scheduleRepository.findByDoctorIdAndDayOfWeek(1L, FRIDAY)).thenReturn(Optional.of(
                schedule(FRIDAY, LocalTime.of(9, 0), LocalTime.of(10, 0), 30)));

        assertThat(scheduleService.getSlots(1L, FRI)).hasSize(2);
    }

    @Test
    void validateSlot_rejectsAClosedDayWithItsReason() {
        activeDoctorWorkingFriday();
        when(timeOffRepository.existsByDoctorIdAndOffDate(1L, FRI)).thenReturn(true);

        // 09:30 is a valid slot on the weekly schedule, but the doctor closed the day
        SlotValidationResponse result = scheduleService.validateSlot(1L, FRI.atTime(9, 30));
        assertThat(result.valid()).isFalse();
        assertThat(result.reason()).isEqualTo("Doktor bu tarihte çalışmıyor");
        assertThat(result.doctorUserId()).isNull();
    }

    @Test
    void validateSlot_inactiveDoctorDoesNotLookAtClosedDays() {
        when(doctorRepository.findById(1L))
                .thenReturn(Optional.of(Doctor.builder().id(1L).userId(7L).active(false).build()));

        assertThat(scheduleService.validateSlot(1L, FRI.atTime(9, 0)).reason()).contains("aktif değil");
        verifyNoInteractions(timeOffRepository);
    }
}
