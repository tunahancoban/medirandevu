package com.medirandevu.appointment.services.classes;

import com.medirandevu.appointment.entity.CancelledBy;
import com.medirandevu.appointment.client.DoctorClient;
import com.medirandevu.appointment.dto.AppointmentResponse;
import com.medirandevu.appointment.dto.AppointmentSearch;
import com.medirandevu.appointment.entity.Appointment;
import com.medirandevu.appointment.entity.AppointmentStatus;
import com.medirandevu.appointment.repository.AppointmentRepository;
import com.medirandevu.appointment.services.interfaces.AppointmentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the admin search against the real PostgreSQL schema to check that every filter
 * (date range, doctor, patient, status) is applied in the query. Uses ids and dates far from
 * real data and deletes its rows afterwards.
 */
@SpringBootTest
class AppointmentSearchDbTest {

    private static final long DOCTOR = 910_001L;
    private static final long OTHER_DOCTOR = 910_002L;
    private static final long PATIENT = 910_101L;
    private static final long OTHER_PATIENT = 910_102L;
    private static final LocalDate DAY = LocalDate.of(2098, 3, 2);

    @Autowired AppointmentService service;
    @Autowired AppointmentRepository repository;
    @MockitoBean DoctorClient doctorClient;

    private final List<Long> created = new ArrayList<>();
    private long early, otherDoctor, otherPatient, cancelled, nextDay;

    @BeforeEach
    void setUp() {
        early = save(DOCTOR, PATIENT, DAY.atTime(9, 0), false);
        otherDoctor = save(OTHER_DOCTOR, PATIENT, DAY.atTime(10, 0), false);
        otherPatient = save(DOCTOR, OTHER_PATIENT, DAY.atTime(11, 0), false);
        cancelled = save(DOCTOR, PATIENT, DAY.atTime(12, 0), true);
        nextDay = save(DOCTOR, PATIENT, DAY.plusDays(1).atTime(9, 0), false);
    }

    @AfterEach
    void cleanUp() {
        repository.deleteAllById(created);
    }

    private long save(long doctorId, long patientId, LocalDateTime start, boolean cancel) {
        Appointment a = Appointment.builder()
                .doctorId(doctorId).doctorUserId(doctorId).patientId(patientId)
                .startTime(start).endTime(start.plusMinutes(30))
                .status(AppointmentStatus.BOOKED).createdAt(LocalDateTime.now())
                .build();
        if (cancel) a.cancel(LocalDateTime.now(), CancelledBy.ADMIN);
        long id = repository.saveAndFlush(a).getId();
        created.add(id);
        return id;
    }

    private List<Long> ids(AppointmentSearch search) {
        return service.search(search).stream().map(AppointmentResponse::id).toList();
    }

    @Test
    void dateRangeIsInclusiveAndOrderedByTime() {
        assertThat(ids(new AppointmentSearch(DAY, DAY, null, null, null)))
                .containsExactly(early, otherDoctor, otherPatient, cancelled);
        assertThat(ids(new AppointmentSearch(DAY, DAY.plusDays(1), null, null, null)))
                .containsExactly(early, otherDoctor, otherPatient, cancelled, nextDay);
    }

    @Test
    void filtersByDoctor() {
        assertThat(ids(new AppointmentSearch(DAY, DAY.plusDays(1), OTHER_DOCTOR, null, null)))
                .containsExactly(otherDoctor);
    }

    @Test
    void filtersByPatient() {
        assertThat(ids(new AppointmentSearch(DAY, DAY.plusDays(1), null, OTHER_PATIENT, null)))
                .containsExactly(otherPatient);
    }

    @Test
    void filtersByStatus() {
        assertThat(ids(new AppointmentSearch(DAY, DAY.plusDays(1), null, null, AppointmentStatus.CANCELLED)))
                .containsExactly(cancelled);
    }

    @Test
    void combinesFilters() {
        assertThat(ids(new AppointmentSearch(DAY, DAY.plusDays(1), DOCTOR, PATIENT, AppointmentStatus.BOOKED)))
                .containsExactly(early, nextDay);
    }
}
