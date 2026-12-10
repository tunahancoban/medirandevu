package com.medirandevu.appointment.services.classes;

import com.medirandevu.appointment.entity.CancelledBy;
import com.medirandevu.appointment.client.DoctorClient;
import com.medirandevu.appointment.client.SlotValidationResponse;
import com.medirandevu.appointment.dto.CreateAppointmentRequest;
import com.medirandevu.appointment.exception.SlotAlreadyBookedException;
import com.medirandevu.appointment.repository.AppointmentRepository;
import com.medirandevu.appointment.services.interfaces.AppointmentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Books against the real PostgreSQL schema (doctor-service mocked) to check that the EXCLUDE
 * constraints fire and are translated into the right SlotAlreadyBookedException message.
 * Uses ids and a date far from real data and deletes its rows afterwards.
 */
@SpringBootTest
class AppointmentBookingDbTest {

    private static final long DOCTOR = 900_001L;
    private static final long OTHER_DOCTOR = 900_002L;
    private static final long PATIENT = 900_101L;
    private static final long OTHER_PATIENT = 900_102L;
    private static final LocalDateTime AT_9 = LocalDateTime.of(2099, 1, 5, 9, 0);

    @Autowired AppointmentService service;
    @Autowired AppointmentRepository repository;
    @MockitoBean DoctorClient doctorClient;

    private final List<Long> created = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        repository.deleteAllById(created);
    }

    private void slotIsValid(long doctorId, LocalDateTime start, int minutes) {
        when(doctorClient.validateSlot(eq(doctorId), eq(start)))
                .thenReturn(new SlotValidationResponse(true, start, start.plusMinutes(minutes), null, 4L));
    }

    private void book(long patientId, long doctorId, LocalDateTime start) {
        created.add(service.book(patientId, new CreateAppointmentRequest(doctorId, start)).id());
    }

    @Test
    void secondBookingOfTheSameDoctorSlotIsRejected() {
        slotIsValid(DOCTOR, AT_9, 30);
        book(PATIENT, DOCTOR, AT_9);

        assertThatThrownBy(() -> book(OTHER_PATIENT, DOCTOR, AT_9))
                .isInstanceOf(SlotAlreadyBookedException.class)
                .hasMessage("Bu saat dolu");
    }

    @Test
    void patientCannotBeInTwoPlacesAtOnce() {
        slotIsValid(DOCTOR, AT_9, 30);
        slotIsValid(OTHER_DOCTOR, AT_9.plusMinutes(15), 30);
        book(PATIENT, DOCTOR, AT_9);

        assertThatThrownBy(() -> book(PATIENT, OTHER_DOCTOR, AT_9.plusMinutes(15)))
                .isInstanceOf(SlotAlreadyBookedException.class)
                .hasMessage("Bu saatte başka bir randevunuz var");
    }

    @Test
    void doctorSeesBookingThroughStoredDoctorUserId() {
        slotIsValid(DOCTOR, AT_9, 30);
        book(PATIENT, DOCTOR, AT_9);

        assertThat(service.getDoctorAppointments(4L, AT_9.toLocalDate()))
                .extracting(r -> r.id()).contains(created.getFirst());
    }

    @Test
    void cancelledSlotCanBeBookedAgain() {
        slotIsValid(DOCTOR, AT_9, 30);
        book(PATIENT, DOCTOR, AT_9);
        service.cancel(created.getFirst(), PATIENT, CancelledBy.PATIENT);

        book(OTHER_PATIENT, DOCTOR, AT_9);

        assertThat(repository.findAllById(created)).hasSize(2);
        // stored in the new column and allowed by chk_appointment_cancelled_by
        assertThat(repository.findById(created.getFirst()).orElseThrow().getCancelledBy())
                .isEqualTo(CancelledBy.PATIENT);
    }
}
