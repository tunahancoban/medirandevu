package com.medirandevu.doctor_service.service.classes;

import com.medirandevu.doctor_service.dto.TimeOffRequest;
import com.medirandevu.doctor_service.dto.TimeOffResponse;
import com.medirandevu.doctor_service.entity.Doctor;
import com.medirandevu.doctor_service.entity.TimeOff;
import com.medirandevu.doctor_service.exception.DoctorInactiveException;
import com.medirandevu.doctor_service.exception.InvalidTimeOffException;
import com.medirandevu.doctor_service.exception.ResourceNotFoundException;
import com.medirandevu.doctor_service.repository.DoctorRepository;
import com.medirandevu.doctor_service.repository.TimeOffRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TimeOffServiceImplTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 26);
    private static final Clock CLOCK = Clock.fixed(TODAY.atTime(10, 10).atZone(ZONE).toInstant(), ZONE);

    @Mock TimeOffRepository timeOffRepository;
    @Mock DoctorRepository doctorRepository;

    private TimeOffServiceImpl service;
    private final Doctor doctor = Doctor.builder().id(1L).userId(7L).build();

    @BeforeEach
    void setUp() {
        service = new TimeOffServiceImpl(timeOffRepository, doctorRepository, CLOCK);
    }

    private TimeOff closed(LocalDate day, String reason) {
        return TimeOff.builder().doctor(doctor).offDate(day).reason(reason).build();
    }

    private void doctorExists() {
        when(doctorRepository.findByUserId(7L)).thenReturn(Optional.of(doctor));
    }

    @SuppressWarnings("unchecked")
    private List<TimeOff> savedDays() {
        ArgumentCaptor<List<TimeOff>> captor = ArgumentCaptor.forClass(List.class);
        verify(timeOffRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    // ---------- addMyTimeOff ----------

    @Test
    void add_closesEveryDayOfTheRangeForTheCallersDoctorProfile() {
        doctorExists();
        when(timeOffRepository.findAllByDoctorIdAndOffDateBetween(1L, TODAY.plusDays(1), TODAY.plusDays(3)))
                .thenReturn(List.of());
        when(timeOffRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<TimeOffResponse> result = service.addMyTimeOff(7L,
                new TimeOffRequest(TODAY.plusDays(1), TODAY.plusDays(3), "  Kongre "));

        assertThat(result).containsExactly(
                new TimeOffResponse(TODAY.plusDays(1), "Kongre"),
                new TimeOffResponse(TODAY.plusDays(2), "Kongre"),
                new TimeOffResponse(TODAY.plusDays(3), "Kongre"));
        assertThat(savedDays()).allSatisfy(t -> assertThat(t.getDoctor()).isSameAs(doctor));
    }

    @Test
    void add_withoutEndClosesOnlyThatDay() {
        doctorExists();
        when(timeOffRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.addMyTimeOff(7L, new TimeOffRequest(TODAY.plusDays(5), null, null)))
                .containsExactly(new TimeOffResponse(TODAY.plusDays(5), null));
    }

    @Test
    void add_skipsDaysThatAreAlreadyClosed() {
        doctorExists();
        when(timeOffRepository.findAllByDoctorIdAndOffDateBetween(1L, TODAY.plusDays(1), TODAY.plusDays(3)))
                .thenReturn(List.of(closed(TODAY.plusDays(2), "eski")));
        when(timeOffRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        service.addMyTimeOff(7L, new TimeOffRequest(TODAY.plusDays(1), TODAY.plusDays(3), null));

        assertThat(savedDays()).extracting(TimeOff::getOffDate)
                .containsExactly(TODAY.plusDays(1), TODAY.plusDays(3));
    }

    @Test
    void add_blankReasonIsStoredAsNull() {
        doctorExists();
        when(timeOffRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        service.addMyTimeOff(7L, new TimeOffRequest(TODAY.plusDays(1), null, "   "));

        assertThat(savedDays().getFirst().getReason()).isNull();
    }

    @Test
    void add_todayIsAllowed() {
        doctorExists();
        when(timeOffRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.addMyTimeOff(7L, new TimeOffRequest(TODAY, null, null))).hasSize(1);
    }

    @Test
    void add_exactlyMaxDaysIsAllowed() {
        doctorExists();
        when(timeOffRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        LocalDate last = TODAY.plusDays(TimeOffServiceImpl.MAX_DAYS - 1);
        assertThat(service.addMyTimeOff(7L, new TimeOffRequest(TODAY, last, null)))
                .hasSize(TimeOffServiceImpl.MAX_DAYS);
    }

    @Test
    void add_rejectsPastStart() {
        assertInvalid(new TimeOffRequest(TODAY.minusDays(1), TODAY.plusDays(1), null), "Geçmiş");
    }

    @Test
    void add_rejectsReversedRange() {
        assertInvalid(new TimeOffRequest(TODAY.plusDays(3), TODAY.plusDays(1), null), "Bitiş");
    }

    @Test
    void add_rejectsMoreThanMaxDays() {
        assertInvalid(new TimeOffRequest(TODAY, TODAY.plusDays(TimeOffServiceImpl.MAX_DAYS), null),
                String.valueOf(TimeOffServiceImpl.MAX_DAYS));
    }

    private void assertInvalid(TimeOffRequest request, String messagePart) {
        doctorExists();

        assertThatThrownBy(() -> service.addMyTimeOff(7L, request))
                .isInstanceOf(InvalidTimeOffException.class)
                .hasMessageContaining(messagePart);
        verifyNoInteractions(timeOffRepository);
    }

    @Test
    void add_inactiveDoctorIsRejected() {
        when(doctorRepository.findByUserId(7L))
                .thenReturn(Optional.of(Doctor.builder().id(1L).userId(7L).active(false).build()));

        assertThatThrownBy(() -> service.addMyTimeOff(7L, new TimeOffRequest(TODAY.plusDays(1), null, null)))
                .isInstanceOf(DoctorInactiveException.class)
                .hasMessageContaining("aktif değil");
        verifyNoInteractions(timeOffRepository);
    }

    @Test
    void add_withoutDoctorProfileIsNotFound() {
        when(doctorRepository.findByUserId(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.addMyTimeOff(7L, new TimeOffRequest(TODAY.plusDays(1), null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(timeOffRepository);
    }

    // ---------- getMyTimeOff ----------

    @Test
    void get_listsTheCallersDaysFromToday() {
        doctorExists();
        when(timeOffRepository.findAllByDoctorIdAndOffDateGreaterThanEqualOrderByOffDateAsc(1L, TODAY))
                .thenReturn(List.of(closed(TODAY, null), closed(TODAY.plusDays(4), "İzin")));

        assertThat(service.getMyTimeOff(7L)).containsExactly(
                new TimeOffResponse(TODAY, null),
                new TimeOffResponse(TODAY.plusDays(4), "İzin"));
    }

    @Test
    void get_withoutDoctorProfileIsNotFound() {
        when(doctorRepository.findByUserId(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getMyTimeOff(7L)).isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- removeMyTimeOff ----------

    @Test
    void remove_deletesOnlyFromTheCallersDoctorProfile() {
        doctorExists();

        service.removeMyTimeOff(7L, TODAY.plusDays(2));

        verify(timeOffRepository).deleteByDoctorIdAndOffDate(1L, TODAY.plusDays(2));
    }

    @Test
    void remove_dayThatIsNotClosedIsNotAnError() {
        doctorExists();
        when(timeOffRepository.deleteByDoctorIdAndOffDate(1L, TODAY.plusDays(2))).thenReturn(0L);

        service.removeMyTimeOff(7L, TODAY.plusDays(2));   // no exception
    }

    @Test
    void remove_withoutDoctorProfileIsNotFound() {
        when(doctorRepository.findByUserId(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.removeMyTimeOff(7L, TODAY))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(timeOffRepository);
    }
}
